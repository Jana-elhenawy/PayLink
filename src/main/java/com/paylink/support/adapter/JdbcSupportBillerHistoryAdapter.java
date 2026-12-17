package com.paylink.support.adapter;

import com.paylink.support.dto.SupportBillerResponseDto;
import com.paylink.support.dto.SupportCallbackDto;
import com.paylink.support.dto.SupportRetryAttemptDto;
import com.paylink.support.port.SupportBillerHistoryPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * JDBC-backed {@link SupportBillerHistoryPort} reading callback events from {@code
 * dbo.callback_event} and deriving biller-response and recovery-retry summaries from {@code
 * dbo.payments}.
 *
 * <p>Never throws 404 when a payment is absent; existence is enforced by {@link
 * com.paylink.support.port.SupportPaymentLookupPort}.
 */
@Component
@ConditionalOnBean(NamedParameterJdbcTemplate.class)
public class JdbcSupportBillerHistoryAdapter implements SupportBillerHistoryPort {

  private final NamedParameterJdbcTemplate jdbcTemplate;

  public JdbcSupportBillerHistoryAdapter(NamedParameterJdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public BillerHistorySnapshot findByPaymentReference(String paymentReference) {
    if (paymentReference == null || paymentReference.isBlank()) {
      return BillerHistorySnapshot.empty();
    }
    String normalizedRef = paymentReference.trim();

    List<SupportCallbackDto> callbacks = loadCallbacks(normalizedRef);
    PaymentBillerRow paymentRow = loadPaymentBillerRow(normalizedRef);
    if (paymentRow == null) {
      return new BillerHistorySnapshot(List.of(), callbacks, List.of());
    }

    List<SupportBillerResponseDto> billerResponses = deriveBillerResponses(paymentRow);
    List<SupportRetryAttemptDto> retryAttempts = deriveRetryAttempts(paymentRow);

    return new BillerHistorySnapshot(billerResponses, callbacks, retryAttempts);
  }

  private List<SupportCallbackDto> loadCallbacks(String paymentReference) {
    String sql =
        """
        SELECT event_id, outcome, processing_status, conflict_flag, received_at
        FROM dbo.callback_event
        WHERE payment_reference = :reference
        ORDER BY received_at ASC
        """;

    return jdbcTemplate.query(
        sql,
        new MapSqlParameterSource("reference", paymentReference),
        (rs, rowNum) -> {
          boolean conflict = rs.getBoolean("conflict_flag");
          String processingStatus = rs.getString("processing_status");
          boolean duplicateIgnored = conflict || "DUPLICATE".equalsIgnoreCase(processingStatus);
          return new SupportCallbackDto(
              rs.getString("event_id"),
              rs.getString("outcome"),
              duplicateIgnored,
              toUtcInstant(rs.getObject("received_at", LocalDateTime.class)));
        });
  }

  private PaymentBillerRow loadPaymentBillerRow(String paymentReference) {
    String sql =
        """
        SELECT biller_code, biller_transaction_reference, biller_error_code, reason_code,
               reason_message, status, retry_count, last_retry_at, next_retry_at, updated_at
        FROM dbo.payments
        WHERE reference = :reference
        """;

    List<PaymentBillerRow> rows =
        jdbcTemplate.query(
            sql,
            new MapSqlParameterSource("reference", paymentReference),
            (rs, rowNum) -> mapPaymentBillerRow(rs));
    return rows.isEmpty() ? null : rows.getFirst();
  }

  private static List<SupportBillerResponseDto> deriveBillerResponses(PaymentBillerRow row) {
    boolean hasBillerOutcome =
        row.billerTransactionReference() != null
            || row.billerErrorCode() != null
            || row.reasonCode() != null
            || !"INITIATED".equalsIgnoreCase(row.status());
    if (!hasBillerOutcome) {
      return List.of();
    }
    String responseCode =
        row.billerErrorCode() != null ? row.billerErrorCode() : row.reasonCode();
    return List.of(
        new SupportBillerResponseDto(
            row.billerCode(), responseCode, row.status(), row.reasonMessage(), row.updatedAt()));
  }

  private static List<SupportRetryAttemptDto> deriveRetryAttempts(PaymentBillerRow row) {
    if (row.retryCount() <= 0) {
      return List.of();
    }
    Instant attemptedAt = row.lastRetryAt() != null ? row.lastRetryAt() : row.updatedAt();
    StringBuilder detail = new StringBuilder();
    if (row.lastRetryAt() != null) {
      detail.append("lastRetryAt=").append(row.lastRetryAt());
    }
    if (row.nextRetryAt() != null) {
      if (!detail.isEmpty()) {
        detail.append(", ");
      }
      detail.append("nextRetryAt=").append(row.nextRetryAt());
    }
    if (row.reasonMessage() != null && !row.reasonMessage().isBlank()) {
      if (!detail.isEmpty()) {
        detail.append(" - ");
      }
      detail.append(row.reasonMessage());
    }
    return List.of(
        new SupportRetryAttemptDto(
            row.retryCount(), row.status(), detail.toString(), attemptedAt));
  }

  private static PaymentBillerRow mapPaymentBillerRow(ResultSet rs) throws SQLException {
    return new PaymentBillerRow(
        rs.getString("biller_code"),
        rs.getString("biller_transaction_reference"),
        rs.getString("biller_error_code"),
        rs.getString("reason_code"),
        rs.getString("reason_message"),
        rs.getString("status"),
        rs.getInt("retry_count"),
        toUtcInstant(rs.getObject("last_retry_at", LocalDateTime.class)),
        toUtcInstant(rs.getObject("next_retry_at", LocalDateTime.class)),
        toUtcInstant(rs.getObject("updated_at", LocalDateTime.class)));
  }

  private static Instant toUtcInstant(LocalDateTime dateTime) {
    return dateTime != null ? dateTime.toInstant(ZoneOffset.UTC) : null;
  }

  private record PaymentBillerRow(
      String billerCode,
      String billerTransactionReference,
      String billerErrorCode,
      String reasonCode,
      String reasonMessage,
      String status,
      int retryCount,
      Instant lastRetryAt,
      Instant nextRetryAt,
      Instant updatedAt) {}
}
