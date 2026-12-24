package com.dellivery.ndrrescue.conversation.repository;

import com.dellivery.ndrrescue.conversation.entity.MessageEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<MessageEntity, Long> {

    List<MessageEntity> findByConversation_IdOrderByCreatedAtAsc(Long conversationId);

    List<MessageEntity> findByConversation_IdOrderByCreatedAtAscIdAsc(Long conversationId);

    List<MessageEntity> findByConversation_IdOrderByCreatedAtDescIdDesc(
            Long conversationId,
            Pageable pageable
    );
}
