package com.paylink.notification.template;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.notification.exception.InvalidNotificationRequestException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class NotificationTemplatesTest {

  private final NotificationTemplates templates = new NotificationTemplates();

  @Test
  void renderPaymentCompletedIncludesAllFieldsAndNoCredentials() {
    Instant time = Instant.parse("2026-12-15T14:30:00Z");
    String body =
        templates.renderPaymentCompleted(
            "PAY-1001",
            "ElectroCo",
            new BigDecimal("350.00"),
            new BigDecimal("2.50"),
            new BigDecimal("352.50"),
            time);

    assertTrue(body.contains("PAY-1001"));
    assertTrue(body.contains("ElectroCo"));
    assertTrue(body.contains("350.00"));
    assertTrue(body.contains("2.50"));
    assertTrue(body.contains("352.50"));
    assertTrue(body.contains("2026-12-15 14:30:00 UTC"));
    assertFalse(body.toLowerCase().contains("password"));
    assertFalse(body.toLowerCase().contains("token"));
  }

  @Test
  void renderPaymentFailedIncludesReasonAndHeldMoneyReturned() {
    String body = templates.renderPaymentFailed("PAY-1002", "Biller refused: INVALID_ACCOUNT");

    assertTrue(body.contains("PAY-1002"));
    assertTrue(body.contains("Biller refused: INVALID_ACCOUNT"));
    assertTrue(body.toLowerCase().contains("held money returned"));
    assertFalse(body.toLowerCase().contains("password"));
    assertFalse(body.toLowerCase().contains("token"));
  }

  @Test
  void renderPaymentRefundedIncludesAmountReferenceReasonAndNoCredentials() {
    String body =
        templates.renderPaymentRefunded(
            "PAY-1003", new BigDecimal("152.50"), "Customer refund approved");

    assertTrue(body.contains("PAY-1003"));
    assertTrue(body.contains("152.50"));
    assertTrue(body.contains("Customer refund approved"));
    assertTrue(body.contains("Refund"));
    assertFalse(body.toLowerCase().contains("password"));
    assertFalse(body.toLowerCase().contains("token"));
  }

  @Test
  void rejectsMissingOrBlankFields() {
    assertThrows(
        InvalidNotificationRequestException.class,
        () ->
            templates.renderPaymentCompleted(
                " ", "ElectroCo", BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, Instant.now()));
    assertThrows(
        InvalidNotificationRequestException.class,
        () -> templates.renderPaymentFailed("PAY-1", " "));
  }
}
