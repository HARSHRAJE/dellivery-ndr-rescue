package com.dellivery.ndrrescue.serviceability.service;

import com.dellivery.ndrrescue.serviceability.dto.ServiceabilityResponse;
import com.dellivery.ndrrescue.serviceability.enums.ServiceabilityStatus;
import java.util.Locale;

public final class ServiceabilityMessages {

    private ServiceabilityMessages() {
    }

    public static String customerReply(ServiceabilityResponse serviceability, String language) {
        ServiceabilityStatus status = serviceability == null
                ? ServiceabilityStatus.UNKNOWN
                : serviceability.status();
        return switch (normalizeLanguage(language)) {
            case "hi" -> hindiReply(status);
            case "hinglish" -> hinglishReply(status);
            case "ta" -> tamilReply(status);
            default -> englishReply(status, serviceability == null ? null : serviceability.source());
        };
    }

    public static String initialCustomerReply(
            ServiceabilityResponse serviceability,
            String language
    ) {
        ServiceabilityStatus status = serviceability == null
                ? ServiceabilityStatus.UNKNOWN
                : serviceability.status();
        if (status == ServiceabilityStatus.SERVICEABLE) {
            return customerReply(serviceability, language);
        }
        return switch (normalizeLanguage(language)) {
            case "hi" -> status == ServiceabilityStatus.NOT_SERVICEABLE
                    ? "हम अभी आपके PIN कोड पर डिलीवरी उपलब्धता की पुष्टि नहीं कर सकते। "
                            + "यदि आप दोबारा डिलीवरी चाहते हैं, तो ऑपरेशंस टीम को पहले इसकी जाँच करनी होगी।"
                    : "हमारे पास अभी आपके PIN कोड की सेवा-योग्यता की जानकारी नहीं है। "
                            + "दोबारा डिलीवरी से पहले ऑपरेशंस टीम इसकी जाँच कर सकती है।";
            case "hinglish" -> status == ServiceabilityStatus.NOT_SERVICEABLE
                    ? "Hum abhi aapke PIN code par delivery availability confirm nahi kar sakte. "
                            + "Redelivery se pehle operations team ko verify karna hoga."
                    : "Hamare paas abhi aapke PIN code ki serviceability information nahi hai. "
                            + "Redelivery se pehle operations team ise verify kar sakti hai.";
            case "ta" -> status == ServiceabilityStatus.NOT_SERVICEABLE
                    ? "உங்கள் PIN குறியீட்டிற்கான டெலிவரி கிடைப்பதை இப்போது உறுதிப்படுத்த முடியவில்லை. "
                            + "மீண்டும் டெலிவரிக்கு முன் செயல்பாட்டுக் குழு இதைச் சரிபார்க்க வேண்டும்."
                    : "உங்கள் PIN குறியீட்டிற்கான சேவைத் தகவல் எங்களிடம் இல்லை. "
                            + "மீண்டும் டெலிவரிக்கு முன் செயல்பாட்டுக் குழு சரிபார்க்கலாம்.";
            default -> status == ServiceabilityStatus.NOT_SERVICEABLE
                    ? "We can't confirm delivery availability for your PIN code. "
                            + "Our operations team must verify it before any redelivery."
                    : "We don't have serviceability information for your PIN code yet. "
                            + "Our operations team can verify it before any redelivery.";
        };
    }

    public static String serviceableQualifier(
            ServiceabilityResponse serviceability,
            String language
    ) {
        return switch (normalizeLanguage(language)) {
            case "hi" ->
                    "यह डेमो सेवा-योग्यता रिकॉर्ड है, सत्यापित कूरियर कवरेज नहीं।";
            case "hinglish" ->
                    "Yeh demo serviceability record hai, verified courier coverage nahi.";
            case "ta" ->
                    "இது டெமோ சேவைப் பதிவு; சரிபார்க்கப்பட்ட கூரியர் சேவைப் பகுதி அல்ல.";
            default -> "Our "
                    + ("DEMO_SEED".equals(serviceability.source())
                            ? "demo data"
                            : "OPS-managed demo record")
                    + " marks this PIN code serviceable; this is not verified courier coverage.";
        };
    }

    private static String englishReply(ServiceabilityStatus status, String source) {
        return switch (status) {
            case SERVICEABLE -> "Our "
                    + ("DEMO_SEED".equals(source) ? "demo records" : "operations records")
                    + " mark your delivery PIN code as serviceable, but this is not "
                    + "verified courier coverage. Would you like to request redelivery?";
            case NOT_SERVICEABLE ->
                    "We currently cannot confirm delivery availability for your PIN code. "
                            + "I'll forward this to our operations team.";
            case UNKNOWN ->
                    "We don't currently have serviceability information for your PIN code. "
                            + "I'll ask our operations team to verify it.";
        };
    }

    private static String hindiReply(ServiceabilityStatus status) {
        return switch (status) {
            case SERVICEABLE ->
                    "हमारे डेमो रिकॉर्ड में आपका डिलीवरी PIN कोड सेवा योग्य दिखता है, "
                            + "लेकिन यह सत्यापित कूरियर कवरेज नहीं है। क्या आप दोबारा डिलीवरी का अनुरोध करना चाहेंगे?";
            case NOT_SERVICEABLE ->
                    "हम अभी आपके PIN कोड पर डिलीवरी उपलब्धता की पुष्टि नहीं कर सकते। "
                            + "मैं यह अनुरोध हमारी ऑपरेशंस टीम को भेजूँगा।";
            case UNKNOWN ->
                    "हमारे पास अभी आपके PIN कोड की सेवा-योग्यता की जानकारी नहीं है। "
                            + "मैं ऑपरेशंस टीम से इसकी जाँच करने को कहूँगा।";
        };
    }

    private static String hinglishReply(ServiceabilityStatus status) {
        return switch (status) {
            case SERVICEABLE ->
                    "Hamare demo records mein aapka delivery PIN code serviceable dikh raha hai, "
                            + "lekin yeh verified courier coverage nahi hai. Kya aap redelivery request karna chahenge?";
            case NOT_SERVICEABLE ->
                    "Hum abhi aapke PIN code par delivery availability confirm nahi kar sakte. "
                            + "Main ise operations team ko bhejunga.";
            case UNKNOWN ->
                    "Hamare paas abhi aapke PIN code ki serviceability information nahi hai. "
                            + "Main operations team se verify karne ko kahunga.";
        };
    }

    private static String tamilReply(ServiceabilityStatus status) {
        return switch (status) {
            case SERVICEABLE ->
                    "எங்கள் டெமோ பதிவுகளில் உங்கள் டெலிவரி PIN குறியீடு சேவை செய்யக்கூடியதாக உள்ளது; "
                            + "இது சரிபார்க்கப்பட்ட கூரியர் சேவைப் பகுதி அல்ல. மீண்டும் டெலிவரி கோர விரும்புகிறீர்களா?";
            case NOT_SERVICEABLE ->
                    "உங்கள் PIN குறியீட்டிற்கான டெலிவரி கிடைப்பதை இப்போது உறுதிப்படுத்த முடியவில்லை. "
                            + "இதனை செயல்பாட்டுக் குழுவிற்கு அனுப்புகிறேன்.";
            case UNKNOWN ->
                    "உங்கள் PIN குறியீட்டிற்கான சேவைத் தகவல் எங்களிடம் இல்லை. "
                            + "செயல்பாட்டுக் குழுவிடம் சரிபார்க்கச் சொல்கிறேன்.";
        };
    }

    private static String normalizeLanguage(String language) {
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
