package com.dellivery.ndrrescue.customerchat.repository;

import com.dellivery.ndrrescue.customerchat.entity.CustomerChatLinkEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerChatLinkRepository
        extends JpaRepository<CustomerChatLinkEntity, UUID> {

    Optional<CustomerChatLinkEntity> findByConversation_Id(Long conversationId);

    Optional<CustomerChatLinkEntity> findByTokenHash(String tokenHash);
}
