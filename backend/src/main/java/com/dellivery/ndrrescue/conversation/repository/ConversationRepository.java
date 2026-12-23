package com.dellivery.ndrrescue.conversation.repository;

import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConversationRepository extends JpaRepository<ConversationEntity, Long> {

    Optional<ConversationEntity> findByNdrEvent_TmsNdrId(String ndrId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select conversation from ConversationEntity conversation where conversation.id = :id")
    Optional<ConversationEntity> findByIdForUpdate(@Param("id") Long id);
}
