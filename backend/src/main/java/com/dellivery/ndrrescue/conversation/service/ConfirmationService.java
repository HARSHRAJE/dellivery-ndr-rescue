package com.dellivery.ndrrescue.conversation.service;

import com.dellivery.ndrrescue.action.dto.AddressCorrectionRequest;
import com.dellivery.ndrrescue.action.dto.ReattemptRequest;
import com.dellivery.ndrrescue.ai.dto.ConversationDecision;
import com.dellivery.ndrrescue.ai.enums.CustomerIntent;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ConfirmationService {

    private static final Pattern WORD_SEPARATOR =
            Pattern.compile("[^\\p{L}\\p{M}\\p{N}\\s]");

    private final ObjectMapper objectMapper;

    public ConfirmationService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Optional<ConversationDecision> interpretControlMessage(
            ConversationEntity conversation,
            String customerMessage
    ) {
        String normalized = normalize(customerMessage);
        if (isOptOut(normalized)) {
            clearPendingAction(conversation);
            conversation.setState(ConversationState.OPTED_OUT);
            return Optional.of(decision(
                    optOutReply(conversation.getLanguage()),
                    CustomerIntent.OPT_OUT,
                    ProposedAction.NONE,
                    true,
                    conversation.getLanguage()
            ));
        }

        if (isExplicitConfirmation(normalized)) {
            if (conversation.getState() == ConversationState.AWAITING_CONFIRMATION
                    && conversation.getPendingAction() != null
                    && conversation.getPendingAction() != ProposedAction.NONE
                    && hasStructuredDetails(conversation.getPendingActionDetails())) {
                confirm(
                        conversation,
                        conversation.getPendingAction(),
                        conversation.getPendingActionDetails()
                );
                return Optional.of(decision(
                        confirmationReply(conversation.getLanguage()),
                        CustomerIntent.CONFIRM_REATTEMPT,
                        conversation.getPendingAction(),
                        false,
                        conversation.getLanguage()
                ));
            }
            return Optional.of(decision(
                    clarificationReply(conversation.getLanguage()),
                    CustomerIntent.OTHER,
                    ProposedAction.NONE,
                    false,
                    conversation.getLanguage()
            ));
        }

        if (conversation.getState() == ConversationState.AWAITING_CONFIRMATION
                && isExplicitRefusal(normalized)) {
            cancel(conversation);
            return Optional.of(decision(
                    cancellationReply(conversation.getLanguage()),
                    CustomerIntent.OTHER,
                    ProposedAction.NONE,
                    false,
                    conversation.getLanguage()
            ));
        }
        return Optional.empty();
    }

    public boolean isExplicitConfirmation(String customerMessage) {
        String normalized = normalize(customerMessage);
        return switch (normalized) {
            case "yes", "yes please", "yes please do", "yeah", "yep", "ok", "okay",
                    "okay please", "i confirm", "confirmed", "go ahead", "please proceed",
                    "proceed", "haan", "haan ji", "bilkul", "theek hai", "thik hai",
                    "kar do", "kar dijiye", "हाँ", "हाँ जी", "ठीक है", "कर दीजिए",
                    "ஆம்", "சரி", "செய்க" -> true;
            default -> false;
        };
    }

    public void propose(
            ConversationEntity conversation,
            ProposedAction action,
            String request
    ) {
        savePendingAction(conversation, action, request);
        conversation.setState(ConversationState.AWAITING_CONFIRMATION);
    }

    public void proposeReattempt(
            ConversationEntity conversation,
            ReattemptRequest request
    ) {
        if (request == null
                || request.date() == null
                || request.slot() == null
                || request.note() == null) {
            throw new IllegalArgumentException("Complete reattempt details are required");
        }
        try {
            conversation.setPendingActionDetails(objectMapper.writeValueAsString(
                    Map.of(
                            "action", ProposedAction.REATTEMPT.name(),
                            "requestId", UUID.randomUUID().toString(),
                            "date", request.date(),
                            "slot", request.slot(),
                            "note", request.note()
                    )
            ));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize reattempt details", exception);
        }
        conversation.setPendingAction(ProposedAction.REATTEMPT);
        conversation.setState(ConversationState.AWAITING_CONFIRMATION);
    }

    public void proposeAddressCorrection(
            ConversationEntity conversation,
            AddressCorrectionRequest request
    ) {
        if (request == null
                || request.line1() == null || request.line1().isBlank()
                || request.city() == null || request.city().isBlank()
                || request.pincode() == null || request.pincode().isBlank()) {
            throw new IllegalArgumentException("Complete corrected address details are required");
        }
        try {
            conversation.setPendingActionDetails(objectMapper.writeValueAsString(
                    Map.of(
                            "action", ProposedAction.UPDATE_ADDRESS.name(),
                            "requestId", UUID.randomUUID().toString(),
                            "line1", request.line1().trim(),
                            "landmark", request.landmark() == null
                                    ? ""
                                    : request.landmark().trim(),
                            "city", request.city().trim(),
                            "pincode", request.pincode().trim()
                    )
            ));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize corrected address details", exception);
        }
        conversation.setPendingAction(ProposedAction.UPDATE_ADDRESS);
        conversation.setState(ConversationState.AWAITING_CONFIRMATION);
    }

    public void collectInformation(
            ConversationEntity conversation,
            ProposedAction action,
            String request
    ) {
        savePendingAction(conversation, action, request);
        conversation.setState(ConversationState.COLLECTING_INFORMATION);
    }

    private void savePendingAction(
            ConversationEntity conversation,
            ProposedAction action,
            String request
    ) {
        if (action == null || action == ProposedAction.NONE
                || request == null || request.isBlank()) {
            throw new IllegalArgumentException(
                    "A pending action and its redacted request details are required"
            );
        }
        try {
            conversation.setPendingActionDetails(objectMapper.writeValueAsString(
                    Map.of(
                            "action", action.name(),
                            "requestId", UUID.randomUUID().toString(),
                            "request", request
                    )
            ));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize pending action details", exception);
        }
        conversation.setPendingAction(action);
    }

    public void confirm(
            ConversationEntity conversation,
            ProposedAction action,
            String actionDetails
    ) {
        if (conversation.getState() != ConversationState.AWAITING_CONFIRMATION
                || action == null
                || action == ProposedAction.NONE
                || action != conversation.getPendingAction()
                || !hasStructuredDetails(actionDetails)
                || !actionDetails.equals(conversation.getPendingActionDetails())) {
            throw new IllegalStateException(
                    "Confirmation does not match the pending action and details"
            );
        }
        conversation.setState(ConversationState.EXECUTING_ACTION);
    }

    public void cancel(ConversationEntity conversation) {
        clearPendingAction(conversation);
        conversation.setState(ConversationState.AWAITING_CUSTOMER);
    }

    public void clearPendingAction(ConversationEntity conversation) {
        conversation.setPendingAction(null);
        conversation.setPendingActionDetails(null);
    }

    private boolean hasStructuredDetails(String actionDetails) {
        if (actionDetails == null || actionDetails.isBlank()) {
            return false;
        }
        try {
            JsonNode details = objectMapper.readTree(actionDetails);
            return details != null && details.isObject() && details.size() > 0;
        } catch (JacksonException exception) {
            return false;
        }
    }

    private boolean isOptOut(String normalized) {
        String wrapped = " " + normalized + " ";
        return normalized.equals("stop")
                || normalized.equals("unsubscribe")
                || normalized.equals("opt out")
                || wrapped.contains(" stop ")
                || normalized.equals("संदेश बंद")
                || normalized.equals("செய்தி வேண்டாம்");
    }

    private boolean isExplicitRefusal(String normalized) {
        return switch (normalized) {
            case "no", "no thanks", "no thank you", "actually no",
                    "actually no thanks", "no cancel", "no cancel it",
                    "no i do not want it", "i do not want it",
                    "nahi", "nahi chahiye", "नहीं", "नहीं चाहिए",
                    "நன்றி வேண்டாம்", "வேண்டாம்" -> true;
            default -> false;
        };
    }

    private String normalize(String message) {
        if (message == null) {
            return "";
        }
        return WORD_SEPARATOR.matcher(
                        message.toLowerCase(Locale.ROOT).replace('’', '\'')
                                .replaceAll("n't\\b", " not")
                )
                .replaceAll(" ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private ConversationDecision decision(
            String reply,
            CustomerIntent intent,
            ProposedAction action,
            boolean complete,
            String language
    ) {
        return new ConversationDecision(
                reply,
                intent,
                action,
                false,
                complete,
                supportedLanguage(language),
                1.0
        );
    }

    private String optOutReply(String language) {
        return switch (supportedLanguage(language)) {
            case "hi" -> "ठीक है, हम डिलीवरी से जुड़े संदेश भेजना बंद करेंगे।";
            case "hinglish" -> "Theek hai, hum delivery messages bhejna band karenge.";
            case "ta" -> "சரி, டெலிவரி தொடர்பான செய்திகளை நிறுத்துகிறோம்.";
            default -> "Understood. We will stop sending delivery messages.";
        };
    }

    private String confirmationReply(String language) {
        return switch (supportedLanguage(language)) {
            case "hi" -> "धन्यवाद। आपकी पुष्टि दर्ज है; अभी तक कोई डिलीवरी बदलाव नहीं किया गया है।";
            case "hinglish" ->
                    "Thanks, confirmation noted. Abhi tak delivery mein koi change nahi kiya gaya hai.";
            case "ta" ->
                    "நன்றி. உங்கள் உறுதிப்படுத்தல் பதிவு செய்யப்பட்டது; டெலிவரியில் இன்னும் எந்த மாற்றமும் செய்யப்படவில்லை.";
            default ->
                    "Thanks for confirming. Your request is recorded; no shipment change has been made yet.";
        };
    }

    private String cancellationReply(String language) {
        return switch (supportedLanguage(language)) {
            case "hi" -> "ठीक है, मैंने उस अनुरोध को रद्द कर दिया है।";
            case "hinglish" -> "Theek hai, maine woh request cancel kar di hai.";
            case "ta" -> "சரி, அந்த கோரிக்கையை ரத்து செய்துவிட்டேன்.";
            default -> "Understood. I canceled that request; no shipment change was made.";
        };
    }

    private String clarificationReply(String language) {
        return switch (supportedLanguage(language)) {
            case "hi" -> "किसी कार्रवाई की पुष्टि करने के लिए पहले एक लंबित अनुरोध होना चाहिए। कृपया बताएं कि आप क्या चाहते हैं।";
            case "hinglish" ->
                    "Confirm karne ke liye pehle ek pending request honi chahiye. Aap kya chahte hain, please batayein.";
            case "ta" ->
                    "உறுதிப்படுத்த நிலுவையில் உள்ள கோரிக்கை தேவை. நீங்கள் என்ன விரும்புகிறீர்கள் என்பதைத் தெளிவுபடுத்தவும்.";
            default -> "There is no pending action to confirm. What would you like us to do?";
        };
    }

    private String supportedLanguage(String language) {
        if (language == null) {
            return "en";
        }
        return switch (language.trim().toLowerCase(Locale.ROOT)) {
            case "hi", "hindi" -> "hi";
            case "hinglish" -> "hinglish";
            case "ta", "tamil" -> "ta";
            default -> "en";
        };
    }
}
