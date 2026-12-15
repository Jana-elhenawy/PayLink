package com.paylink.notification.repository;

import com.paylink.notification.model.Notification;
import com.paylink.notification.model.NotificationChannel;
import com.paylink.notification.model.NotificationStatus;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence repository for {@link Notification} records. */
public interface NotificationRepository extends JpaRepository<Notification, Integer> {

  List<Notification> findByPaymentReferenceOrderByIdAsc(String paymentReference);

  boolean existsByPaymentReferenceAndChannelAndTemplateCode(
      String paymentReference, NotificationChannel channel, String templateCode);

  List<Notification> findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
      NotificationStatus status, Instant cutoff);
}
