package com.dellivery.ndrrescue.action.repository;

import com.dellivery.ndrrescue.action.entity.ActionExecutionEntity;
import com.dellivery.ndrrescue.action.enums.ActionStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActionExecutionRepository
        extends JpaRepository<ActionExecutionEntity, Long> {

    Optional<ActionExecutionEntity> findByIdempotencyKey(String idempotencyKey);

    List<ActionExecutionEntity> findByConversation_IdOrderByCreatedAtDesc(
            Long conversationId
    );

    List<ActionExecutionEntity> findByConversation_IdOrderByCreatedAtAscIdAsc(
            Long conversationId
    );

    List<ActionExecutionEntity> findByStatusOrderByCreatedAtAsc(ActionStatus status);
}
