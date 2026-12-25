package com.dellivery.ndrrescue.ai.client;

import com.dellivery.ndrrescue.ai.dto.ConversationContext;
import com.dellivery.ndrrescue.ai.dto.ConversationDecision;
import com.dellivery.ndrrescue.ai.enums.CustomerIntent;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import java.util.Locale;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "ai.provider", havingValue = "mock")
public class MockLlmClient implements LlmClient {

    @Override
    public ConversationDecision generateDecision(
            ConversationContext context,
            String customerMessage
    ) {
        String normalizedMessage = normalize(customerMessage);
        String language = detectLanguage(context.preferredLanguage(), normalizedMessage);
        CustomerIntent intent = classify(normalizedMessage, context);
        ProposedAction action = proposedAction(intent, context);
        boolean confirmationReceived = intent == CustomerIntent.CONFIRM_REATTEMPT
                && isState(context, ConversationState.AWAITING_CONFIRMATION)
                && context.pendingAction() != null
                && context.pendingAction() != ProposedAction.NONE;
        return new ConversationDecision(
                reply(intent, language, confirmationReceived),
                intent,
                action,
                action != ProposedAction.NONE && !confirmationReceived,
                intent == CustomerIntent.REFUSAL
                        || intent == CustomerIntent.OPT_OUT
                        || intent == CustomerIntent.ABUSIVE,
                language,
                intent == CustomerIntent.OTHER ? 0.68 : 0.96
        );
    }

    @Override
    public ConversationDecision generateDecision(
            ConversationContext context,
            String customerMessage,
            String correctionInstruction
    ) {
        return generateDecision(context, customerMessage);
    }

    private CustomerIntent classify(String message, ConversationContext context) {
        if (containsAny(message, "stop", "unsubscribe", "opt out", "stop messages",
                "संदेश बंद", "செய்தி வேண்டாம்")) {
            return CustomerIntent.OPT_OUT;
        }
        if (containsAny(message, "idiot", "stupid", "shut up", "abuse")) {
            return CustomerIntent.ABUSIVE;
        }
        if (isRefusal(message)) {
            return CustomerIntent.REFUSAL;
        }
        if (isAddressCorrection(message)) {
            return CustomerIntent.ADDRESS_CORRECTION;
        }
        if (containsAny(message, "pay online", "online payment", "prepaid", "upi",
                "ऑनलाइन", "प्रीपेड", "ஆன்லைன்", "முன்பணம்")) {
            return CustomerIntent.SWITCH_TO_PREPAID;
        }
        if (containsAny(message, "return my order", "return the order", "return order",
                "return my parcel", "return parcel", "send it back", "send order back",
                "rto", "ऑर्डर वापस", "order wapas",
                "திருப்பி அனுப்பு")) {
            return CustomerIntent.REQUEST_RTO;
        }
        if (containsAny(message, "where is", "where's", "track my", "tracking",
                "delivery status", "parcel kahan", "कहाँ", "कहां", "எங்கே", "நிலை")) {
            return CustomerIntent.ASK_QUESTION;
        }
        if (isNewSlotRequest(message)) {
            return CustomerIntent.REQUEST_NEW_SLOT;
        }
        if (isState(context, ConversationState.AWAITING_CONFIRMATION)
                && containsAny(message, "yes", "confirm", "haan", "हाँ", "ஆம்")) {
            return CustomerIntent.CONFIRM_REATTEMPT;
        }
        if (containsAny(message, "yes", "haan", "हाँ", "ஆம்")
                && isState(context, ConversationState.AWAITING_CUSTOMER)) {
            return CustomerIntent.CONFIRM_REATTEMPT;
        }
        return CustomerIntent.OTHER;
    }

    private boolean isRefusal(String message) {
        return containsAny(message, "do not want", "dont want", "not interested",
                "no thanks", "no", "नहीं चाहिए", "नही चाहिए", "nahi chahiye", "வேண்டாம்");
    }

    private boolean isAddressCorrection(String message) {
        boolean englishOrHinglish = containsAny(message, "address")
                && containsAny(message, "wrong", "incorrect", "correction", "change",
                        "update", "updated", "galat");
        boolean hindi = containsAny(message, "पता")
                && containsAny(message, "गलत", "बदल");
        boolean tamil = containsAny(message, "முகவரி")
                && containsAny(message, "தவறு", "மாற்ற");
        return englishOrHinglish || hindi || tamil;
    }

    private boolean isNewSlotRequest(String message) {
        return containsAny(message, "tomorrow", "reschedule", "another slot",
                "new slot", "different time", "kal", "कल", "நாளை", "நாளைக்கு");
    }

    private ProposedAction proposedAction(
            CustomerIntent intent,
            ConversationContext context
    ) {
        if (intent == CustomerIntent.CONFIRM_REATTEMPT
                && isState(context, ConversationState.AWAITING_CONFIRMATION)
                && context.pendingAction() != null
                && context.pendingAction() != ProposedAction.NONE) {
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

    private String confirmationReply(String language) {
        return switch (language) {
            case "hi" -> "धन्यवाद। आपकी पुष्टि दर्ज है; अभी तक कोई डिलीवरी बदलाव नहीं किया गया है।";
            case "hinglish" ->
                    "Thanks, confirmation noted. Abhi tak delivery mein koi change nahi kiya gaya hai.";
            case "ta" ->
                    "நன்றி. உங்கள் உறுதிப்படுத்தல் பதிவு செய்யப்பட்டது; டெலிவரியில் இன்னும் எந்த மாற்றமும் செய்யப்படவில்லை.";
            default ->
                    "Thanks for confirming. Your request is ready for operations to process; no shipment change has been made yet.";
        };
    }

    private String reply(
            CustomerIntent intent,
            String language,
            boolean confirmationReceived
    ) {
        if (confirmationReceived) {
            return confirmationReply(language);
        }
        return switch (language) {
            case "hi" -> hindiReply(intent);
            case "hinglish" -> hinglishReply(intent);
            case "ta" -> tamilReply(intent);
            default -> englishReply(intent);
        };
    }

    private String englishReply(CustomerIntent intent) {
        return switch (intent) {
            case CONFIRM_REATTEMPT, REQUEST_NEW_SLOT ->
                    "Would you like us to schedule another delivery for the requested time?";
            case ADDRESS_CORRECTION ->
                    "Please share the correct delivery address so we can review the change.";
            case SWITCH_TO_PREPAID ->
                    "Would you like to change this COD order to prepaid? Please confirm.";
            case REQUEST_RTO ->
                    "Would you like us to return this order to the seller? Please confirm.";
            case REFUSAL -> "Understood. I won't arrange another delivery.";
            case OPT_OUT -> "Understood. We won't send further delivery messages.";
            case ABUSIVE ->
                    "I can help with the delivery or ask an operations representative to assist.";
            case ASK_QUESTION ->
                    "I don't have a live tracking update here. Would you like an operations representative to check?";
            case OTHER -> "Could you clarify what you'd like us to do about the delivery?";
        };
    }

    private String hindiReply(CustomerIntent intent) {
        return switch (intent) {
            case CONFIRM_REATTEMPT, REQUEST_NEW_SLOT ->
                    "क्या आप बताए गए समय पर दोबारा डिलीवरी करवाना चाहते हैं?";
            case ADDRESS_CORRECTION -> "कृपया सही डिलीवरी पता साझा करें।";
            case SWITCH_TO_PREPAID -> "क्या आप इस ऑर्डर का भुगतान ऑनलाइन करना चाहते हैं? कृपया पुष्टि करें।";
            case REQUEST_RTO -> "क्या आप यह ऑर्डर वापस भेजना चाहते हैं? कृपया पुष्टि करें।";
            case REFUSAL -> "ठीक है, हम दोबारा डिलीवरी की व्यवस्था नहीं करेंगे।";
            case OPT_OUT -> "ठीक है, हम डिलीवरी से जुड़े संदेश भेजना बंद करेंगे।";
            case ABUSIVE -> "मैं डिलीवरी में मदद कर सकता हूँ या ऑपरेशंस टीम से सहायता माँग सकता हूँ।";
            case ASK_QUESTION -> "मेरे पास लाइव ट्रैकिंग जानकारी नहीं है। क्या ऑपरेशंस टीम से जाँच करवाएँ?";
            case OTHER -> "कृपया बताएं कि आप डिलीवरी के बारे में क्या करना चाहते हैं।";
        };
    }

    private String hinglishReply(CustomerIntent intent) {
        return switch (intent) {
            case CONFIRM_REATTEMPT, REQUEST_NEW_SLOT ->
                    "Kya hum aapke bataye waqt par dobara delivery schedule karein?";
            case ADDRESS_CORRECTION -> "Kripya sahi delivery address share karein.";
            case SWITCH_TO_PREPAID -> "Kya aap COD order ka payment online karna chahenge? Please confirm.";
            case REQUEST_RTO -> "Kya aap order seller ko return karna chahenge? Please confirm.";
            case REFUSAL -> "Theek hai, hum dobara delivery arrange nahi karenge.";
            case OPT_OUT -> "Theek hai, hum delivery messages bhejna band karenge.";
            case ABUSIVE -> "Main delivery mein help kar sakta hoon ya ops team se support maang sakta hoon.";
            case ASK_QUESTION -> "Mere paas live tracking update nahi hai. Kya ops team se check karvaun?";
            case OTHER -> "Please batayein ki delivery ke liye aap kya chahte hain.";
        };
    }

    private String tamilReply(CustomerIntent intent) {
        return switch (intent) {
            case CONFIRM_REATTEMPT, REQUEST_NEW_SLOT ->
                    "நீங்கள் கூறிய நேரத்தில் மீண்டும் டெலிவரி செய்ய வேண்டுமா?";
            case ADDRESS_CORRECTION -> "சரியான டெலிவரி முகவரியைப் பகிரவும்.";
            case SWITCH_TO_PREPAID -> "இந்த ஆர்டருக்கான கட்டணத்தை ஆன்லைனில் செலுத்த விரும்புகிறீர்களா? உறுதிப்படுத்தவும்.";
            case REQUEST_RTO -> "இந்த ஆர்டரை விற்பனையாளரிடம் திருப்பி அனுப்ப வேண்டுமா? உறுதிப்படுத்தவும்.";
            case REFUSAL -> "சரி, மீண்டும் டெலிவரி ஏற்பாடு செய்யமாட்டோம்.";
            case OPT_OUT -> "சரி, டெலிவரி தொடர்பான செய்திகளை நிறுத்துகிறோம்.";
            case ABUSIVE -> "டெலிவரியில் உதவலாம் அல்லது செயல்பாட்டுக் குழுவின் உதவியைப் பெறலாம்.";
            case ASK_QUESTION -> "நேரடி கண்காணிப்பு விவரம் இல்லை. செயல்பாட்டுக் குழுவிடம் சரிபார்க்கவா?";
            case OTHER -> "டெலிவரி குறித்து என்ன செய்ய வேண்டும் என்பதைத் தெளிவுபடுத்தவும்.";
        };
    }

    private String detectLanguage(String preferredLanguage, String message) {
        long tamilCount = message.codePoints()
                .filter(codePoint -> codePoint >= 0x0B80 && codePoint <= 0x0BFF)
                .count();
        long hindiCount = message.codePoints()
                .filter(codePoint -> codePoint >= 0x0900 && codePoint <= 0x097F)
                .count();
        if (tamilCount > hindiCount) {
            return "ta";
        }
        if (hindiCount > tamilCount) {
            return "hi";
        }
        if (preferredLanguage == null) {
            return "en";
        }
        return switch (preferredLanguage.trim().toLowerCase(Locale.ROOT)) {
            case "hi", "hindi" -> "hi";
            case "ta", "tamil" -> "ta";
            default -> "en";
        };
    }

    private String normalize(String message) {
        if (message == null) {
            return "";
        }
        return message.toLowerCase(Locale.ROOT)
                .replace('’', '\'')
                .replaceAll("n't\\b", " not")
                .replaceAll("[^\\p{L}\\p{M}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private boolean containsAny(String message, String... phrases) {
        for (String phrase : phrases) {
            if ((" " + message + " ").contains(" " + phrase + " ")) {
                return true;
            }
        }
        return false;
    }

    private boolean isState(ConversationContext context, ConversationState state) {
        return state.name().equals(context.conversationState());
    }
}
