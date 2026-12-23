package com.dellivery.ndrrescue.conversation.entity;

import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "conversations",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_conversations_ndr_event",
                        columnNames = "ndr_event_id"
                )
        }
)
public class ConversationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ndr_event_id", nullable = false)
    private NdrEventEntity ndrEvent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConversationState state;

    @Enumerated(EnumType.STRING)
    @Column(name = "state_before_human_handoff", length = 32)
    private ConversationState stateBeforeHumanHandoff;

    @Column(length = 20)
    private String language;

    @Enumerated(EnumType.STRING)
    @Column(name = "pending_action", length = 40)
    private ProposedAction pendingAction;

    @Column(name = "pending_action_details", columnDefinition = "text")
    private String pendingActionDetails;

    @Column(nullable = false)
    private boolean reminderSent;

    @Column(nullable = false)
    private boolean humanTakeover;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    public void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public NdrEventEntity getNdrEvent() {
        return ndrEvent;
    }

    public void setNdrEvent(NdrEventEntity ndrEvent) {
        this.ndrEvent = ndrEvent;
    }

    public ConversationState getState() {
        return state;
    }

    public void setState(ConversationState state) {
        this.state = state;
    }

    public ConversationState getStateBeforeHumanHandoff() {
        return stateBeforeHumanHandoff;
    }

    public void setStateBeforeHumanHandoff(ConversationState stateBeforeHumanHandoff) {
        this.stateBeforeHumanHandoff = stateBeforeHumanHandoff;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public ProposedAction getPendingAction() {
        return pendingAction;
    }

    public void setPendingAction(ProposedAction pendingAction) {
        this.pendingAction = pendingAction;
    }

    public String getPendingActionDetails() {
        return pendingActionDetails;
    }

    public void setPendingActionDetails(String pendingActionDetails) {
        this.pendingActionDetails = pendingActionDetails;
    }

    public boolean isReminderSent() {
        return reminderSent;
    }

    public void setReminderSent(boolean reminderSent) {
        this.reminderSent = reminderSent;
    }

    public boolean isHumanTakeover() {
        return humanTakeover;
    }

    public void setHumanTakeover(boolean humanTakeover) {
        this.humanTakeover = humanTakeover;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
