package com.paylink;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Verifies modular-monolith event boundaries: {@code com.paylink.notification} and {@code
 * com.paylink.audit} may depend on payment/reconciliation events, never on their internal services,
 * repositories, controllers, or JPA entities.
 */
class NotificationAuditArchitectureTest {

  private static final List<Path> MODULE_ROOTS =
      List.of(
          Path.of("src/main/java/com/paylink/notification"),
          Path.of("src/main/java/com/paylink/audit"));

  @Test
  void notificationAndAuditDoNotImportPaymentOrReconciliationInternals() throws IOException {
    List<String> violations = new ArrayList<>();
    for (Path root : MODULE_ROOTS) {
      assertTrue(Files.isDirectory(root), "Expected module directory: " + root);
      try (Stream<Path> files = Files.walk(root)) {
        for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
          List<String> lines = Files.readAllLines(file);
          for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (!trimmed.startsWith("import ")) {
              continue;
            }
            if ((trimmed.startsWith("import com.paylink.payment.")
                    && !trimmed.startsWith("import com.paylink.payment.event."))
                || (trimmed.startsWith("import com.paylink.reconciliation.")
                    && !trimmed.startsWith("import com.paylink.reconciliation.event."))) {
              violations.add(file + ":" + (i + 1) + " -> " + trimmed);
            }
          }
        }
      }
    }
    assertTrue(
        violations.isEmpty(),
        "Notification/Audit must only consume events, not module internals:\n"
            + String.join("\n", violations));
  }
}
