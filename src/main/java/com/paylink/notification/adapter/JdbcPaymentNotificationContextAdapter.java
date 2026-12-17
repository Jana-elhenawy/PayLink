package com.paylink.notification.adapter;

import com.paylink.notification.port.PaymentNotificationContextPort;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * JDBC-backed {@link PaymentNotificationContextPort} reading customer and fee breakdown directly
 * from {@code dbo.payments} without coupling to payment-module JPA entities.
 */
@Component
@ConditionalOnBean(NamedParameterJdbcTemplate.class)
public class JdbcPaymentNotificationContextAdapter implements PaymentNotificationContextPort {

  private final NamedParameterJdbcTemplate jdbcTemplate;

  public JdbcPaymentNotificationContextAdapter(NamedParameterJdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public Optional<PaymentNotificationContext> findByPaymentId(Integer paymentId) {
    if (paymentId == null) {
      return Optional.empty();
    }
    String sql =
        """
        SELECT user_id, bill_amount, fee_amount
        FROM dbo.payments
        WHERE id = :paymentId
        """;

    List<PaymentNotificationContext> rows =
        jdbcTemplate.query(
            sql,
            new MapSqlParameterSource("paymentId", paymentId),
            (rs, rowNum) ->
                new PaymentNotificationContext(
                    rs.getInt("user_id"),
                    rs.getBigDecimal("bill_amount"),
                    rs.getBigDecimal("fee_amount")));
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
  }
}
