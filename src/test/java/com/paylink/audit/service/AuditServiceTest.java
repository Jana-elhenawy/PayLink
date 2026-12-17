package com.paylink.audit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.audit.dto.AuditLogResponse;
import com.paylink.audit.dto.RecordAuditCommand;
import com.paylink.audit.exception.InvalidAuditRecordException;
import com.paylink.audit.model.ActorType;
import com.paylink.audit.model.AuditLog;
import com.paylink.audit.repository.AuditLogRepository;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

  @Mock private AuditLogRepository auditLogRepository;

  @InjectMocks private AuditService auditService;

  @Test
  void recordStoresWhoWhenWhyAndFinancialOperationId() {
    UUID opId = UUID.randomUUID();
    when(auditLogRepository.save(any(AuditLog.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    RecordAuditCommand command =
        RecordAuditCommand.forSystem(
            "PAYMENT_SERVICE",
            "PAYMENT_CAPTURED",
            "PAYMENT",
            "PAY-2026-0001",
            "Biller confirmed payment",
            opId,
            "HELD",
            "CAPTURED");

    AuditLogResponse response = auditService.record(command);

    ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
    verify(auditLogRepository).save(captor.capture());
    AuditLog saved = captor.getValue();

    assertEquals(ActorType.SYSTEM, saved.getActorType());
    assertEquals("PAYMENT_SERVICE", saved.getActorName());
    assertEquals("PAYMENT_CAPTURED", saved.getAction());
    assertEquals("PAYMENT", saved.getEntityType());
    assertEquals("PAY-2026-0001", saved.getEntityId());
    assertEquals("Biller confirmed payment", saved.getReason());
    assertEquals(opId, saved.getFinancialOperationId());
    assertNotNull(saved.getOccurredAt());
    assertEquals(saved.getOccurredAt(), response.occurredAt());
  }

  @Test
  void adminActionRequiresReason() {
    RecordAuditCommand missingReason =
        RecordAuditCommand.forUser(
            12, "admin#12", "ACCOUNT_BLOCKED", "USER_ACCOUNT", "99", "   ", "ACTIVE", "BLOCKED");

    InvalidAuditRecordException ex =
        assertThrows(InvalidAuditRecordException.class, () -> auditService.record(missingReason));
    assertEquals("INVALID_AUDIT_RECORD", ex.getCode());
    verifyNoInteractions(auditLogRepository);
  }

  @Test
  void userActionRequiresActorId() {
    RecordAuditCommand missingActorId =
        new RecordAuditCommand(
            ActorType.USER,
            null,
            "admin",
            "CONFIG_UPDATED",
            "SYSTEM_CONFIG",
            "FEE",
            "Updated fee",
            "2.00",
            "2.50",
            null);

    assertThrows(InvalidAuditRecordException.class, () -> auditService.record(missingActorId));
    verifyNoInteractions(auditLogRepository);
  }

  @Test
  void systemActionRejectsNonNullActorId() {
    RecordAuditCommand invalidSystem =
        new RecordAuditCommand(
            ActorType.SYSTEM,
            99,
            "RECONCILIATION_JOB",
            "DISCREPANCY_DETECTED",
            "PAYMENT",
            "PAY-1",
            "Nightly mismatch",
            null,
            "STATUS_MISMATCH",
            null);

    InvalidAuditRecordException ex =
        assertThrows(InvalidAuditRecordException.class, () -> auditService.record(invalidSystem));
    assertEquals("INVALID_AUDIT_RECORD", ex.getCode());
    verifyNoInteractions(auditLogRepository);
  }

  @Test
  void searchNormalizesBlankFiltersToNull() {
    Pageable pageable = PageRequest.of(0, 20);
    when(auditLogRepository.search(any(), any(), any(), any(), any(), any(Pageable.class)))
        .thenReturn(Page.empty(pageable));

    auditService.search("   ", "", "  CONFIG_UPDATED  ", null, null, pageable);

    verify(auditLogRepository).search(null, null, "CONFIG_UPDATED", null, null, pageable);
  }

  @Test
  void recordRejectsNullCommandAndMissingRequiredFields() {
    assertThrows(InvalidAuditRecordException.class, () -> auditService.record(null));
    assertThrows(
        InvalidAuditRecordException.class,
        () ->
            auditService.record(
                new RecordAuditCommand(
                    null, null, "SYS", "ACT", "ENT", "1", "Reason", null, null, null)));
    assertThrows(
        InvalidAuditRecordException.class,
        () ->
            auditService.record(
                RecordAuditCommand.forSystem("SYS", "", "ENT", "1", "Reason", null, null, null)));
  }

  @Test
  void recordMethodRequiresMandatoryTransactionPropagation() throws NoSuchMethodException {
    Method method = AuditService.class.getDeclaredMethod("record", RecordAuditCommand.class);
    Transactional tx = method.getAnnotation(Transactional.class);
    assertNotNull(tx);
    assertEquals(Propagation.MANDATORY, tx.propagation());
  }

  @Test
  void searchReturnsMappedPagedResults() {
    AuditLog log =
        AuditLog.userAction(
            1, "admin#1", "ACCOUNT_BLOCKED", "USER_ACCOUNT", "55", "Fraud", "false", "true");
    Pageable pageable = PageRequest.of(0, 10);
    when(auditLogRepository.search(any(), any(), any(), any(), any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(log), pageable, 1));

    Page<AuditLogResponse> page =
        auditService.search(
            "USER_ACCOUNT",
            "55",
            "ACCOUNT_BLOCKED",
            Instant.now().minusSeconds(3600),
            Instant.now(),
            pageable);

    assertEquals(1, page.getTotalElements());
    assertEquals("ACCOUNT_BLOCKED", page.getContent().get(0).action());
  }
}
