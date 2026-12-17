package com.paylink.admin.adapter;

import com.paylink.admin.port.VelocityBlockClearPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * JDBC-backed {@link VelocityBlockClearPort} clearing active fraud velocity blocks from {@code
 * dbo.velocity_blocks} when an admin unblocks a customer account.
 */
@Component
@ConditionalOnBean(NamedParameterJdbcTemplate.class)
public class JdbcVelocityBlockClearAdapter implements VelocityBlockClearPort {

  private final NamedParameterJdbcTemplate jdbcTemplate;

  public JdbcVelocityBlockClearAdapter(NamedParameterJdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public void clearActiveVelocityBlock(Integer userId) {
    if (userId == null) {
      return;
    }
    String sql =
        """
        DELETE FROM dbo.velocity_blocks
        WHERE user_id = :userId
          AND blocked_until > SYSUTCDATETIME()
        """;
    jdbcTemplate.update(sql, new MapSqlParameterSource("userId", userId));
  }
}
