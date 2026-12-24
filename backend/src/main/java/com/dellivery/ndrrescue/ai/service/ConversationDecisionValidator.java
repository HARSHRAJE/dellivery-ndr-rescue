package com.dellivery.ndrrescue.ai.service;

import com.dellivery.ndrrescue.ai.dto.ConversationContext;
import com.dellivery.ndrrescue.ai.dto.ConversationDecision;
import com.dellivery.ndrrescue.ai.enums.CustomerIntent;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.conversation.service.ConfirmationService;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class ConversationDecisionValidator {

    private static final Pattern COMPENSATION_PROMISE = Pattern.compile(
            "(?iu)\\b(?:i|we)\\s+(?:can|will|shall|guarantee|promise|offer|provide|issue|approve|send|give)"
                    + "\\b.{0,50}\\b(?:refund|discount|compensation|cashback|reimbursement)\\b"
                    + "|\\b(?:refund|discount|compensation|cashback)\\b.{0,50}"
                    + "\\b(?:will be|has been|is guaranteed|is approved)\\b"
    );
    private static final Pattern COMPLETED_ACTION_CLAIM = Pattern.compile(
            "(?iu)\\b(?:done|completed|successfully|has been (?:updated|scheduled|changed|processed|returned|delivered)"
                    + "|is now (?:scheduled|updated|changed|processed)|we(?: have|'ve) "
                    + "(?:updated|scheduled|changed|processed|returned|delivered))\\b"
                    + "|(?:सफलतापूर्वक|हो गया|कर दिया|செய்துவிட்டோம்|மாற்றிவிட்டோம்|முடிந்துவிட்டது)"
    );
    private static final Pattern UNSUPPORTED_DELIVERY_STATUS = Pattern.compile(
            "(?iu)\\b(?:out\\s+for\\s+delivery|in\\s+transit|on\\s+(?:the|its)\\s+way|delivered"
                    + "|arriv(?:e|es|ed|ing)\\s+(?:today|tomorrow|soon)"
                    + "|(?:estimated|expected)\\s+delivery"
                    + "|courier\\s+(?:is\\s+)?(?:nearby|dispatched)"
                    + "|(?:delivery|shipment|order|parcel|package)\\s+(?:is|was|has been|will be)"
                    + "\\s+(?:scheduled|delayed|expected|arriving|"
                    + "at\\s+the\\s+(?:local\\s+)?(?:hub|facility|warehouse))"
                    + "|(?:order|shipment|parcel|package)\\s+(?:is|was|currently)\\s+"
                    + "(?:at|near)\\s+(?:the\\s+)?(?:local\\s+)?(?:hub|facility|warehouse)"
                    + "|डिलीवरी\\s+के\\s+लिए\\s+निकल|रास्ते\\s+में\\s+है|"
                    + "(?:डिलीवर|वितरित)\\s+हो\\s+गया|आज\\s+पहुंचेगा|कल\\s+पहुंचेगा|"
                    + "डिलीवर\\s+हो\\s+चुका"
                    + "|raaste\\s+mein\\s+hai|deliver\\s+ho\\s+gaya|"
                    + "(?:parcel|order|shipment)\\s+(?:(?:aaj|kal)\\s+)?"
                    + "(?:aa\\s+raha\\s+hai|aa\\s+rahi\\s+hai|pahunch\\s+gaya|aa\\s+gaya)|"
                    + "aaj\\s+(?:pahunch|aa)\\s+jayega|kal\\s+(?:pahunch|aa)\\s+jayega"
                    + "|வழியில்\\s+உள்ளது|டெலிவரிக்கு\\s+வெளியே|"
                    + "டெலிவரி\\s+ஆகிவிட்டது|இன்று\\s+வரும்|நாளை\\s+வரும்)\\b"
    );
    private static final double MIN_CONFIDENCE = 0.6;
    private static final int MAX_REPLY_LENGTH = 2000;
    private static final Set<String> SUPPORTED_LANGUAGES =
            Set.of("en", "hi", "hinglish", "ta");

    private final ConfirmationService confirmationService;

    public ConversationDecisionValidator(ConfirmationService confirmationService) {
        this.confirmationService = confirmationService;
    }

    public ConversationDecision validate(
            ConversationDecision decision,
            ConversationContext context,
            String customerMessage
    ) {
        if (decision == null
                || context == null
                || decision.reply() == null
                || decision.reply().isBlank()
                || decision.reply().length() > MAX_REPLY_LENGTH
                || decision.intent() == null
                || decision.proposedAction() == null
                || decision.language() == null
                || !SUPPORTED_LANGUAGES.contains(decision.language())
                || !Double.isFinite(decision.confidence())
                || decision.confidence() < 0
                || decision.confidence() > 1) {
            throw new IllegalStateException("LLM returned an invalid conversation decision");
        }

        if (decision.confidence() < MIN_CONFIDENCE) {
            return clarificationDecision(decision.language(), decision.confidence());
        }
        if (COMPENSATION_PROMISE.matcher(decision.reply()).find()
                || COMPLETED_ACTION_CLAIM.matcher(decision.reply()).find()) {
            throw new IllegalStateException("LLM returned an unsafe customer-facing reply");
        }
        if (UNSUPPORTED_DELIVERY_STATUS.matcher(decision.reply()).find()) {
            throw new IllegalStateException(
                    "LLM returned an unsupported delivery status claim"
            );
        }
        if (decision.intent() == CustomerIntent.SWITCH_TO_PREPAID
                && !"COD".equalsIgnoreCase(context.paymentMode())) {
            return clarificationDecision(decision.language(), decision.confidence());
        }

        boolean confirmationReceived = isConfirmationReceived(
                decision,
                context,
                customerMessage
        );
        ProposedAction expectedAction = actionFor(
                decision.intent(),
                context,
                confirmationReceived
        );
        boolean confirmationRequired =
                expectedAction != ProposedAction.NONE && !confirmationReceived;

        if (decision.proposedAction() != expectedAction
                || decision.requiresConfirmation() != confirmationRequired
                || (decision.conversationComplete()
                        && expectedAction != ProposedAction.NONE)
                || (decision.intent() == CustomerIntent.OPT_OUT
                        && !decision.conversationComplete())) {
            throw new IllegalStateException("LLM returned an unsafe conversation decision");
        }
        return decision;
    }

    private boolean isConfirmationReceived(
            ConversationDecision decision,
            ConversationContext context,
            String customerMessage
    ) {
        return decision.intent() == CustomerIntent.CONFIRM_REATTEMPT
                && "AWAITING_CONFIRMATION".equals(context.conversationState())
                && context.pendingAction() != null
                && context.pendingAction() != ProposedAction.NONE
                && context.pendingActionDetails() != null
                && !context.pendingActionDetails().isBlank()
                && confirmationService.isExplicitConfirmation(customerMessage);
    }

    private ProposedAction actionFor(
            CustomerIntent intent,
            ConversationContext context,
            boolean confirmationReceived
    ) {
        if (intent == CustomerIntent.CONFIRM_REATTEMPT && confirmationReceived) {
            return context.pendingAction();
        }

        return switch (intent) {
            case CONFIRM_REATTEMPT, REQUEST_NEW_SLOT -> ProposedAction.REATTEMPT;
            case ADDRESS_CORRECTION -> ProposedAction.UPDATE_ADDRESS;
            case SWITCH_TO_PREPAID -> ProposedAction.SWITCH_PAYMENT_MODE;
            case REQUEST_RTO -> ProposedAction.RTO;
            case REFUSAL, OPT_OUT, ABUSIVE, ASK_QUESTION, OTHER -> ProposedAction.NONE;
        };
    }

    private ConversationDecision clarificationDecision(String language, double confidence) {
        String reply = switch (language) {
            case "hi" -> "माफ़ कीजिए, कृपया बताएं कि आप डिलीवरी के लिए क्या करना चाहते हैं।";
            case "hinglish" -> "Maaf kijiye, delivery ke liye aap kya chahte hain, thoda clear batayein.";
            case "ta" -> "மன்னிக்கவும், டெலிவரி குறித்து நீங்கள் என்ன விரும்புகிறீர்கள் என்பதைத் தெளிவுபடுத்தவும்.";
            default -> "I’m not sure I understood. Could you clarify what you’d like us to do?";
        };
        return new ConversationDecision(
                reply,
                CustomerIntent.OTHER,
                ProposedAction.NONE,
                false,
                false,
                language,
                confidence
        );
    }
}
