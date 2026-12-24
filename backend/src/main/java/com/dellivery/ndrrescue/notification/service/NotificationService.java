package com.dellivery.ndrrescue.notification.service;

import com.dellivery.ndrrescue.customerchat.dto.CustomerChatLinkInfoResponse;
import com.dellivery.ndrrescue.customerchat.entity.CustomerChatLinkEntity;
import com.dellivery.ndrrescue.customerchat.repository.CustomerChatLinkRepository;
import com.dellivery.ndrrescue.notification.entity.NotificationOutboxEntity;
import com.dellivery.ndrrescue.notification.entity.NotificationStatus;
import com.dellivery.ndrrescue.notification.repository.NotificationOutboxRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final Logger logger = LoggerFactory.getLogger(NotificationService.class);
    private static final int MAX_ATTEMPTS = 8;
    private static final int BATCH_SIZE = 20;

    private final NotificationOutboxRepository outboxRepository;
    private final CustomerChatLinkRepository linkRepository;
    private final NotificationPayloadCipher payloadCipher;
    private final NotificationChannel notificationChannel;

    public NotificationService(
            NotificationOutboxRepository outboxRepository,
            CustomerChatLinkRepository linkRepository,
            NotificationPayloadCipher payloadCipher,
            NotificationChannel notificationChannel
    ) {
        this.outboxRepository = outboxRepository;
        this.linkRepository = linkRepository;
        this.payloadCipher = payloadCipher;
        this.notificationChannel = notificationChannel;
    }

    @Transactional
    public void enqueueCustomerChatLink(CustomerChatLinkEntity link, String chatUrl) {
        if (outboxRepository.findByCustomerChatLink_Id(link.getId()).isPresent()) {
            return;
        }
        NotificationOutboxEntity outbox = new NotificationOutboxEntity();
        outbox.setCustomerChatLink(link);
        outbox.setEncryptedPayload(payloadCipher.encrypt(chatUrl));
        outbox.setStatus(NotificationStatus.PENDING);
        outbox.setNextAttemptAt(Instant.now());
        outboxRepository.save(outbox);
    }

    @Transactional
    public void dispatchPending() {
        Instant now = Instant.now();
        var pending = outboxRepository
                .findByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                        NotificationStatus.PENDING,
                        now,
                        PageRequest.of(0, BATCH_SIZE)
                );
        for (NotificationOutboxEntity outbox : pending) {
            dispatch(outbox, now);
        }
    }

    @Transactional(readOnly = true)
    public CustomerChatLinkInfoResponse getCustomerChatInfo(Long conversationId) {
        var linkOptional = linkRepository.findByConversation_Id(conversationId);
        if (linkOptional.isEmpty()) {
            return new CustomerChatLinkInfoResponse(
                    null,
                    "NOT_CREATED",
                    "NOT_CREATED",
                    null
            );
        }

        CustomerChatLinkEntity link = linkOptional.get();
        String linkStatus = link.isRevoked()
                ? "REVOKED"
                : link.getExpiresAt().isAfter(Instant.now())
                        ? "ACTIVE"
                        : "EXPIRED";
        NotificationOutboxEntity outbox = outboxRepository
                .findByCustomerChatLink_Id(link.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Customer chat link has no notification outbox entry"
                ));
        String chatUrl = "ACTIVE".equals(linkStatus)
                ? payloadCipher.decrypt(outbox.getEncryptedPayload())
                : null;
        return new CustomerChatLinkInfoResponse(
                chatUrl,
                linkStatus,
                outbox.getStatus().name(),
                link.getExpiresAt()
        );
    }

    private void dispatch(NotificationOutboxEntity outbox, Instant now) {
        int attempt = outbox.getAttempts() + 1;
        try {
            String chatUrl = payloadCipher.decrypt(outbox.getEncryptedPayload());
            notificationChannel.deliverCustomerChatLink(outbox.getId(), chatUrl);
            outbox.setStatus(NotificationStatus.DEMO_READY);
            outbox.setAttempts(attempt);
            outbox.setLastError(null);
            outbox.setNextAttemptAt(null);
            outbox.setDeliveredAt(now);
        } catch (RuntimeException exception) {
            outbox.setAttempts(attempt);
            outbox.setLastError(exception.getClass().getSimpleName());
            if (attempt >= MAX_ATTEMPTS) {
                outbox.setStatus(NotificationStatus.FAILED);
                outbox.setNextAttemptAt(null);
            } else {
                outbox.setNextAttemptAt(now.plusSeconds(Math.min(3600L, 5L << attempt)));
            }
            logger.warn(
                    "Customer chat notification attempt failed; outboxId={}, attempt={}, errorType={}",
                    outbox.getId(),
                    attempt,
                    exception.getClass().getSimpleName()
            );
        }
    }
}
