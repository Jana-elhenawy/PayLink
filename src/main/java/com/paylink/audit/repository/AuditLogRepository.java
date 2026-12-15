package com.paylink.audit.repository;

import com.paylink.audit.model.AuditLog;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Append-only repository for {@link AuditLog}.
 *
 * <p>Intentionally extends {@link Repository} instead of {@code JpaRepository} or {@code
 * JpaSpecificationExecutor} so no update or delete operations are exposed at the persistence
 * boundary (AC-25.3).
 */
public interface AuditLogRepository extends Repository<AuditLog, Integer> {

  AuditLog save(AuditLog auditLog);

  Optional<AuditLog> findById(Integer id);

  Page<AuditLog> findAll(Pageable pageable);

  @Query(
      """
      SELECT a FROM AuditLog a
      WHERE (:entityType IS NULL OR a.entityType = :entityType)
        AND (:entityId IS NULL OR a.entityId = :entityId)
        AND (:action IS NULL OR a.action = :action)
        AND (:from IS NULL OR a.occurredAt >= :from)
        AND (:to IS NULL OR a.occurredAt <= :to)
      """)
  Page<AuditLog> search(
      @Param("entityType") String entityType,
      @Param("entityId") String entityId,
      @Param("action") String action,
      @Param("from") Instant from,
      @Param("to") Instant to,
      Pageable pageable);
}
