package com.paylink.support.adapter;

import com.paylink.support.dto.SupportPaymentSummaryDto;
import com.paylink.support.dto.SupportStateTransitionDto;
import com.paylink.support.exception.InvalidSupportQueryException;
import com.paylink.support.port.SupportPaymentLookupPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * JDBC-backed {@link SupportPaymentLookupPort} reading directly from {@code dbo.payments} and
 * {@code dbo.payment_state_transitions} without coupling to payment-module JPA entities.
 *
 * <p>Search date bounds: {@code from} is inclusive ({@code created_at >= from}) and {@code to} is
 * inclusive ({@code created_at <= to}). {@code terminalId} is {@code null} because {@code
 * dbo.payments} has no {@code terminal_id} column.
 */
public class JdbcSupportPaymentLookupAdapter implements SupportPaymentLookupPort {

  private static final Map<String, String> SORT_COLUMN_WHITELIST =
      Map.ofEntries(
          Map.entry("createdAt", "created_at"),
          Map.entry("updatedAt", "updated_at"),
          Map.entry("status", "status"),
          Map.entry("state", "status"),
          Map.entry("amount", "bill_amount"),
          Map.entry("billAmount", "bill_amount"),
          Map.entry("total", "total_amount"),
          Map.entry("totalAmount", "total_amount"),
          Map.entry("userId", "user_id"),
          Map.entry("customerId", "user_id"),
          Map.entry("id", "id"),
          Map.entry("paymentId", "id"));

  private final NamedParameterJdbcTemplate jdbcTemplate;

  public JdbcSupportPaymentLookupAdapter(NamedParameterJdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public Optional<SupportPaymentDetails> findByReference(String paymentReference) {
    if (paymentReference == null || paymentReference.isBlank()) {
      return Optional.empty();
    }
    String normalizedRef = paymentReference.trim();

    String paymentSql =
        """
        SELECT id, reference, user_id, biller_code, service_code, account_identifier,
               bill_amount, fee_amount, total_amount, status, reason_message,
               agent_id, created_at, updated_at
        FROM dbo.payments
        WHERE reference = :reference
        """;

    List<SupportPaymentDetails> rows =
        jdbcTemplate.query(
            paymentSql,
            new MapSqlParameterSource("reference", normalizedRef),
            (rs, rowNum) -> mapDetails(rs));

    if (rows.isEmpty()) {
      return Optional.empty();
    }

    SupportPaymentDetails base = rows.getFirst();
    List<SupportStateTransitionDto> transitions = loadTransitions(base.paymentId());

    return Optional.of(
        new SupportPaymentDetails(
            base.paymentId(),
            base.paymentReference(),
            base.customerId(),
            base.billerCode(),
            base.serviceCode(),
            base.accountIdentifier(),
            base.amount(),
            base.fee(),
            base.total(),
            base.state(),
            base.rejectionReason(),
            base.agentId(),
            base.terminalId(),
            base.createdAt(),
            base.updatedAt(),
            transitions));
  }

  @Override
  public Page<SupportPaymentSummaryDto> search(
      String status, Integer userId, Instant from, Instant to, Pageable pageable) {

    Pageable effectivePageable = Objects.requireNonNullElseGet(pageable, Pageable::unpaged);

    StringBuilder whereClause = new StringBuilder(" WHERE 1 = 1");
    MapSqlParameterSource params = new MapSqlParameterSource();

    if (status != null && !status.isBlank()) {
      whereClause.append(" AND status = :status");
      params.addValue("status", status.trim());
    }
    if (userId != null) {
      whereClause.append(" AND user_id = :userId");
      params.addValue("userId", userId);
    }
    if (from != null) {
      whereClause.append(" AND created_at >= :from");
      params.addValue("from", LocalDateTime.ofInstant(from, ZoneOffset.UTC), Types.TIMESTAMP);
    }
    if (to != null) {
      whereClause.append(" AND created_at <= :to");
      params.addValue("to", LocalDateTime.ofInstant(to, ZoneOffset.UTC), Types.TIMESTAMP);
    }

    String orderByClause = buildOrderByClause(effectivePageable);

    String countSql = "SELECT COUNT(*) FROM dbo.payments" + whereClause;
    Long totalCount = jdbcTemplate.queryForObject(countSql, params, Long.class);
    long total = totalCount != null ? totalCount : 0L;

    if (total == 0L) {
      return new PageImpl<>(List.of(), effectivePageable, 0L);
    }

    StringBuilder selectSql =
        new StringBuilder(
                """
                SELECT id, reference, user_id, biller_code, bill_amount, fee_amount,
                       total_amount, status, agent_id, created_at, updated_at
                FROM dbo.payments
                """)
            .append(whereClause)
            .append(orderByClause);

    if (effectivePageable.isPaged()) {
      selectSql.append(" OFFSET :offset ROWS FETCH NEXT :pageSize ROWS ONLY");
      params.addValue("offset", effectivePageable.getOffset());
      params.addValue("pageSize", effectivePageable.getPageSize());
    }

    List<SupportPaymentSummaryDto> content =
        jdbcTemplate.query(selectSql.toString(), params, (rs, rowNum) -> mapSummary(rs));

    return new PageImpl<>(content, effectivePageable, total);
  }

  private List<SupportStateTransitionDto> loadTransitions(Integer paymentId) {
    String sql =
        """
        SELECT from_state, to_state, trigger_event, transitioned_at
        FROM dbo.payment_state_transitions
        WHERE payment_id = :paymentId
        ORDER BY transitioned_at ASC, id ASC
        """;

    return jdbcTemplate.query(
        sql,
        new MapSqlParameterSource("paymentId", paymentId),
        (rs, rowNum) ->
            new SupportStateTransitionDto(
                rs.getString("from_state"),
                rs.getString("to_state"),
                rs.getString("trigger_event"),
                toUtcInstant(rs.getObject("transitioned_at", LocalDateTime.class))));
  }

  private static String buildOrderByClause(Pageable pageable) {
    Objects.requireNonNull(pageable, "pageable must not be null");
    if (pageable.getSort().isUnsorted()) {
      return " ORDER BY created_at DESC, id DESC";
    }

    List<String> clauses = new ArrayList<>();
    boolean includesId = false;
    for (Sort.Order order : pageable.getSort()) {
      String column = SORT_COLUMN_WHITELIST.get(order.getProperty());
      if (column == null) {
        throw new InvalidSupportQueryException("Unsupported sort property: " + order.getProperty());
      }
      if ("id".equals(column)) {
        includesId = true;
      }
      String direction = order.isAscending() ? "ASC" : "DESC";
      clauses.add(column + " " + direction);
    }

    if (!includesId) {
      clauses.add("id DESC");
    }
    return " ORDER BY " + String.join(", ", clauses);
  }

  private static SupportPaymentDetails mapDetails(ResultSet rs) throws SQLException {
    return new SupportPaymentDetails(
        rs.getInt("id"),
        rs.getString("reference"),
        rs.getInt("user_id"),
        rs.getString("biller_code"),
        rs.getString("service_code"),
        rs.getString("account_identifier"),
        rs.getBigDecimal("bill_amount"),
        rs.getBigDecimal("fee_amount"),
        rs.getBigDecimal("total_amount"),
        rs.getString("status"),
        rs.getString("reason_message"),
        rs.getObject("agent_id", Integer.class),
        null,
        toUtcInstant(rs.getObject("created_at", LocalDateTime.class)),
        toUtcInstant(rs.getObject("updated_at", LocalDateTime.class)),
        List.of());
  }

  private static SupportPaymentSummaryDto mapSummary(ResultSet rs) throws SQLException {
    return new SupportPaymentSummaryDto(
        rs.getInt("id"),
        rs.getString("reference"),
        rs.getInt("user_id"),
        rs.getString("biller_code"),
        rs.getBigDecimal("bill_amount"),
        rs.getBigDecimal("fee_amount"),
        rs.getBigDecimal("total_amount"),
        rs.getString("status"),
        rs.getObject("agent_id", Integer.class),
        null,
        toUtcInstant(rs.getObject("created_at", LocalDateTime.class)),
        toUtcInstant(rs.getObject("updated_at", LocalDateTime.class)));
  }

  private static Instant toUtcInstant(LocalDateTime dateTime) {
    return dateTime != null ? dateTime.toInstant(ZoneOffset.UTC) : null;
  }
}
