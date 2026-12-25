package com.dellivery.ndrrescue.ai.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dellivery.ndrrescue.ai.dto.ConversationContext;
import com.dellivery.ndrrescue.ai.dto.ConversationDecision;
import com.dellivery.ndrrescue.ai.enums.CustomerIntent;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import java.util.List;
import org.junit.jupiter.api.Test;

class MockLlmClientTest {

    private final MockLlmClient client = new MockLlmClient();

    @Test
    void classifiesRequestedEnglishIntents() {
        assertIntent("Please deliver tomorrow", CustomerIntent.REQUEST_NEW_SLOT);
        assertIntent("Yes, deliver tomorrow", CustomerIntent.REQUEST_NEW_SLOT);
        assertIntent("My address is incorrect", CustomerIntent.ADDRESS_CORRECTION);
        assertIntent("I want to pay online", CustomerIntent.SWITCH_TO_PREPAID);
        assertIntent("Return my order", CustomerIntent.REQUEST_RTO);
        assertIntent("No, I don't want it", CustomerIntent.REFUSAL);
        assertIntent("STOP", CustomerIntent.OPT_OUT);
        assertIntent("Where is my parcel?", CustomerIntent.ASK_QUESTION);
    }

    @Test
    void detectsHindiTamilAndUsesPreferenceForRomanizedMessages() {
        assertDecision(
                "कृपया कल डिलीवरी करें",
                CustomerIntent.REQUEST_NEW_SLOT,
                "hi"
        );
        ConversationDecision romanizedHindi = client.generateDecision(
                context("hi", ConversationState.AWAITING_CUSTOMER),
                "Kal deliver kar do"
        );
        assertEquals(CustomerIntent.REQUEST_NEW_SLOT, romanizedHindi.intent());
        assertEquals("hi", romanizedHindi.language());
        assertDecision(
                "நாளை டெலிவரி செய்யுங்கள்",
                CustomerIntent.REQUEST_NEW_SLOT,
                "ta"
        );
    }

    @Test
    void proposedActionsAlwaysRequireConfirmation() {
        ConversationDecision decision = client.generateDecision(
                context("en", ConversationState.AWAITING_CUSTOMER),
                "I want to pay online"
        );

        assertEquals(ProposedAction.SWITCH_PAYMENT_MODE, decision.proposedAction());
        assertTrue(decision.requiresConfirmation());
        assertFalse(decision.conversationComplete());
        assertNotNull(decision.reply());
    }

    @Test
    void explicitConfirmationUsesPendingActionWithoutClaimingSuccess() {
        ConversationContext awaitingConfirmation = new ConversationContext(
                "CUSTOMER_NOT_REACHABLE",
                null,
                1,
                "COD",
                "en",
                ConversationState.AWAITING_CONFIRMATION.name(),
                ProposedAction.REATTEMPT,
                "{\"action\":\"REATTEMPT\",\"request\":\"Please deliver tomorrow\"}",
                List.of()
        );

        ConversationDecision decision = client.generateDecision(
                awaitingConfirmation,
                "Yes, please"
        );

        assertEquals(CustomerIntent.CONFIRM_REATTEMPT, decision.intent());
        assertEquals(ProposedAction.REATTEMPT, decision.proposedAction());
        assertFalse(decision.requiresConfirmation());
        assertFalse(decision.conversationComplete());
        assertTrue(decision.reply().contains("no shipment change has been made"));
    }

    private void assertIntent(String message, CustomerIntent expectedIntent) {
        ConversationDecision decision = client.generateDecision(
                context("en", ConversationState.AWAITING_CUSTOMER),
                message
        );
        assertEquals(expectedIntent, decision.intent(), message);
    }

    private void assertDecision(
            String message,
            CustomerIntent expectedIntent,
            String expectedLanguage
    ) {
        ConversationDecision decision = client.generateDecision(
                context(
                        expectedLanguage,
                        ConversationState.AWAITING_CUSTOMER
                ),
                message
        );
        assertEquals(expectedIntent, decision.intent());
        assertEquals(expectedLanguage, decision.language());
    }

    private ConversationContext context(String language, ConversationState state) {
        return new ConversationContext(
                "CUSTOMER_NOT_REACHABLE",
                null,
                1,
                "COD",
                language,
                state.name(),
                null,
                null,
                List.of()
        );
    }
}
