package com.queueflow.notification;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {
    boolean existsByQueueEntryIdAndType(Long queueEntryId, NotificationType type);
}
