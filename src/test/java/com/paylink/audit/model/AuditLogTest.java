package com.paylink.audit.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.audit.exception.AuditImmutableException;
import com.paylink.audit.repository.AuditLogRepository;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class AuditLogTest {

  @Test
  void userActionFactorySetsAllFieldsAndTimestamp() {
    AuditLog log =
        AuditLog.userAction(
            5,
            "admin#5",
            "CONFIG_UPDATED",
            "SYSTEM_CONFIG",
            "BASIC_DAILY_LIMIT",
            "Approved quarterly limit adjustment",
            "5000.00",
            "6000.00");

    assertEquals(ActorType.USER, log.getActorType());
    assertEquals(5, log.getActorId());
    assertEquals("admin#5", log.getActorName());
    assertEquals("CONFIG_UPDATED", log.getAction());
    assertEquals("SYSTEM_CONFIG", log.getEntityType());
    assertEquals("BASIC_DAILY_LIMIT", log.getEntityId());
    assertEquals("Approved quarterly limit adjustment", log.getReason());
    assertEquals("5000.00", log.getBeforeValue());
    assertEquals("6000.00", log.getAfterValue());
    assertNull(log.getFinancialOperationId());
    assertNotNull(log.getOccurredAt());
  }

  @Test
  void systemAndFinancialFactoriesSetExpectedFields() {
    UUID opId = UUID.randomUUID();
    AuditLog system =
        AuditLog.systemAction(
            "RECONCILIATION_JOB",
            "DISCREPANCY_DETECTED",
            "PAYMENT",
            "PAY-100",
            "Nightly mismatch",
            null,
            "STATUS_MISMATCH");
    assertEquals(ActorType.SYSTEM, system.getActorType());
    assertNull(system.getActorId());

    AuditLog financial =
        AuditLog.financialOperation(
            ActorType.SYSTEM,
            null,
            "PAYMENT_SERVICE",
            "PAYMENT_CAPTURED",
            "PAYMENT",
            "PAY-101",
            "Payment completed",
            opId,
            "HELD",
            "CAPTURED");
    assertEquals(opId, financial.getFinancialOperationId());
  }

  @Test
  void lifecycleCallbacksRefuseUpdateAndDelete() {
    AuditLog log = AuditLog.systemAction("TEST", "ACTION", "ENTITY", "1", "Reason", null, "value");

    assertThrows(AuditImmutableException.class, log::preventUpdate);
    assertThrows(AuditImmutableException.class, log::preventDelete);
  }

  @Test
  void repositoryExposesNoUpdateOrDeleteMethods() {
    Set<String> methodNames =
        Arrays.stream(AuditLogRepository.class.getMethods())
            .map(Method::getName)
            .collect(Collectors.toSet());

    assertEquals(Set.of("save", "findById", "findAll", "search"), methodNames);
  }
}
