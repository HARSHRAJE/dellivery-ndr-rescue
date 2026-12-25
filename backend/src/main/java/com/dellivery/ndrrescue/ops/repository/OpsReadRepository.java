package com.dellivery.ndrrescue.ops.repository;

import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface OpsReadRepository extends Repository<NdrEventEntity, Long> {

    @Query(
            value = """
                    select ndr.tmsNdrId as ndrId,
                           shipment.awb as awb,
                           shipment.customerName as customerName,
                           ndr.reasonCode as reason,
                           shipment.paymentMode as paymentMode,
                           ndr.status as status,
                           shipment.city as city,
                           conversation.state as conversationState,
                           conversation.id as conversationId
                    from NdrEventEntity ndr
                    join ndr.shipment shipment
                    left join ConversationEntity conversation
                           on conversation.ndrEvent.id = ndr.id
                    where (:status is null or upper(ndr.status) = :status)
                      and (:reason is null or upper(ndr.reasonCode) = :reason)
                      and (:paymentMode is null
                           or upper(shipment.paymentMode) = :paymentMode)
                      and (:city is null or lower(shipment.city) = :city)
                      and (:awb is null
                           or lower(shipment.awb) like :awb)
                      and (:conversationState is null
                           or conversation.state = :conversationState)
                    order by ndr.id desc
                    """,
            countQuery = """
                    select count(ndr)
                    from NdrEventEntity ndr
                    join ndr.shipment shipment
                    left join ConversationEntity conversation
                           on conversation.ndrEvent.id = ndr.id
                    where (:status is null or upper(ndr.status) = :status)
                      and (:reason is null or upper(ndr.reasonCode) = :reason)
                      and (:paymentMode is null
                           or upper(shipment.paymentMode) = :paymentMode)
                      and (:city is null or lower(shipment.city) = :city)
                      and (:awb is null
                           or lower(shipment.awb) like :awb)
                      and (:conversationState is null
                           or conversation.state = :conversationState)
                    """
    )
    Page<NdrListProjection> findNdrs(
            @Param("status") String status,
            @Param("reason") String reason,
            @Param("paymentMode") String paymentMode,
            @Param("city") String city,
            @Param("awb") String awb,
            @Param("conversationState") ConversationState conversationState,
            Pageable pageable
    );

    @Query(
            value = """
                    select ndr.tmsNdrId as ndrId,
                           ndr.reasonCode as reason,
                           ndr.attemptNo as attemptNo,
                           ndr.status as status,
                           conversation.state as conversationState
                    from NdrEventEntity ndr
                    left join ConversationEntity conversation
                           on conversation.ndrEvent.id = ndr.id
                    order by ndr.id desc
                    """,
            countQuery = "select count(ndr) from NdrEventEntity ndr"
    )
    Page<EvaluatorNdrProjection> findEvaluatorNdrs(Pageable pageable);

    @Query(
            value = """
                    select conversation.id as conversationId,
                           shipment.awb as awb,
                           shipment.customerName as customerName,
                           ndr.reasonCode as reason,
                           conversation.language as language,
                           conversation.state as state,
                           conversation.humanTakeover as humanTakeover,
                           lastMessage.content as lastMessage,
                           conversation.createdAt as createdAt,
                           coalesce(lastMessage.createdAt, conversation.updatedAt) as updatedAt
                    from ConversationEntity conversation
                    join conversation.ndrEvent ndr
                    join ndr.shipment shipment
                    left join MessageEntity lastMessage
                           on lastMessage.id = (
                               select max(message.id)
                               from MessageEntity message
                               where message.conversation.id = conversation.id
                           )
                    where (:state is null or conversation.state = :state)
                      and (:language is null
                           or lower(conversation.language) = :language)
                      and (:humanTakeover is null
                           or conversation.humanTakeover = :humanTakeover)
                      and (:reason is null or upper(ndr.reasonCode) = :reason)
                      and (:awb is null
                           or lower(shipment.awb) like :awb)
                      and conversation.createdAt >= :createdFrom
                      and conversation.createdAt < :createdTo
                    order by conversation.createdAt desc, conversation.id desc
                    """,
            countQuery = """
                    select count(conversation)
                    from ConversationEntity conversation
                    join conversation.ndrEvent ndr
                    join ndr.shipment shipment
                    where (:state is null or conversation.state = :state)
                      and (:language is null
                           or lower(conversation.language) = :language)
                      and (:humanTakeover is null
                           or conversation.humanTakeover = :humanTakeover)
                      and (:reason is null or upper(ndr.reasonCode) = :reason)
                      and (:awb is null
                           or lower(shipment.awb) like :awb)
                      and conversation.createdAt >= :createdFrom
                      and conversation.createdAt < :createdTo
                    """
    )
    Page<ConversationSummaryProjection> findConversations(
            @Param("state") ConversationState state,
            @Param("language") String language,
            @Param("humanTakeover") Boolean humanTakeover,
            @Param("reason") String reason,
            @Param("awb") String awb,
            @Param("createdFrom") LocalDateTime createdFrom,
            @Param("createdTo") LocalDateTime createdTo,
            Pageable pageable
    );

    @Query(value = """
            select
              (select count(*) from ndr_events) as "totalNdrs",
              (select count(*) from ndr_events where upper(status) = 'OPEN') as "openNdrs",
              (select count(*) from conversations) as "totalConversations",
              (select count(distinct awb) from action_executions
                 where status = 'SUCCESS'
                   and action_type in ('REATTEMPT', 'ADDRESS_CORRECTION', 'PAYMENT_SWITCH'))
                as "rescuedShipments",
              (select count(distinct awb) from action_executions
                 where status = 'SUCCESS' and action_type = 'RTO') as "rtoCount",
              (select count(*) from conversations
                 where state in (
                   'INITIATED', 'AWAITING_CUSTOMER', 'COLLECTING_INFORMATION',
                   'AWAITING_CONFIRMATION', 'EXECUTING_ACTION', 'ACTION_UNKNOWN'
                 )) as "pendingConversations",
              (select count(*) from conversations where human_takeover = true)
                as "humanTakeovers",
              (select count(distinct shipment_id) from ndr_events)
                as "eligibleNdrShipments"
            """, nativeQuery = true)
    DashboardAggregate getDashboardAggregate();

    interface NdrListProjection {
        String getNdrId();

        String getAwb();

        String getCustomerName();

        String getReason();

        String getPaymentMode();

        String getStatus();

        String getCity();

        ConversationState getConversationState();

        Long getConversationId();
    }

    interface EvaluatorNdrProjection {
        String getNdrId();

        String getReason();

        Integer getAttemptNo();

        String getStatus();

        ConversationState getConversationState();
    }

    interface ConversationSummaryProjection {
        Long getConversationId();

        String getAwb();

        String getCustomerName();

        String getReason();

        String getLanguage();

        ConversationState getState();

        boolean getHumanTakeover();

        String getLastMessage();

        LocalDateTime getCreatedAt();

        LocalDateTime getUpdatedAt();
    }

    interface DashboardAggregate {
        long getTotalNdrs();

        long getOpenNdrs();

        long getTotalConversations();

        long getRescuedShipments();

        long getRtoCount();

        long getPendingConversations();

        long getHumanTakeovers();

        long getEligibleNdrShipments();
    }
}
