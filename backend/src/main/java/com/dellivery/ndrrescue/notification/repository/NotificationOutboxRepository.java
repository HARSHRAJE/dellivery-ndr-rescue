package com.dellivery.ndrrescue.notification.repository;

import com.dellivery.ndrrescue.notification.entity.NotificationOutboxEntity;
import com.dellivery.ndrrescue.notification.entity.NotificationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationOutboxRepository
        extends JpaRepository<NotificationOutboxEntity, UUID> {

    Optional<NotificationOutboxEntity> findByCustomerChatLink_Id(UUID customerChatLinkId);

    List<NotificationOutboxEntity>
            findByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                    NotificationStatus status,
                    Instant now,
                    Pageable pageable
            );
}
