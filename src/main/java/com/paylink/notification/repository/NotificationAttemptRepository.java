package com.paylink.notification.repository;

import com.paylink.notification.model.NotificationAttempt;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence repository for {@link NotificationAttempt} history rows. */
public interface NotificationAttemptRepository extends JpaRepository<NotificationAttempt, Integer> {

  List<NotificationAttempt> findByNotificationIdOrderByAttemptNumberAsc(Integer notificationId);
}
