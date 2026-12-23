package com.dellivery.ndrrescue.ai.service;

import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class ConversationPiiRedactor {

    private static final Pattern EMAIL = Pattern.compile(
            "(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b"
    );
    private static final Pattern PHONE_NUMBER = Pattern.compile(
            "(?<!\\d)(?:\\+?\\d[\\s().-]*){10,15}(?!\\d)"
    );
    private static final Pattern POSTAL_CODE = Pattern.compile(
            "(?<!\\d)\\d{6}(?!\\d)"
    );
    private static final Pattern DELIVERY_ADDRESS_PHRASE = Pattern.compile(
            "(?iu)\\b(?:deliver|ship)\\s+to\\b"
    );
    private static final Pattern ADDRESS_HINT = Pattern.compile(
            "(?iu)\\b(?:street|st|road|rd|lane|ln|avenue|ave|boulevard|blvd|"
                    + "apartment|apt|flat|building|bldg|floor|block|colony|sector|"
                    + "plot|nagar|layout|society|phase|pincode|pin\\s+code|zip\\s+code|"
                    + "landmark|house|door)\\b"
    );

    public String redact(String text, boolean addressUpdatePending) {
        return redact(text, addressUpdatePending, null);
    }

    public String redact(
            String text,
            boolean addressUpdatePending,
            String customerName
    ) {
        if (text == null || text.isBlank()) {
            return text;
        }

        String normalized = text.toLowerCase(Locale.ROOT);
        if (isAddressCorrection(normalized)) {
            return "Customer says the delivery address needs correction; address details withheld.";
        }
        if (addressUpdatePending && !isSimpleControlMessage(normalized)) {
            return "Customer provided an updated delivery address; address details withheld.";
        }
        if (containsAddressDetails(normalized) || POSTAL_CODE.matcher(text).find()) {
            return "Customer mentioned delivery address details; address details withheld.";
        }

        String redacted = EMAIL.matcher(text).replaceAll("[EMAIL REDACTED]");
        redacted = PHONE_NUMBER.matcher(redacted).replaceAll("[PHONE REDACTED]");
        redacted = POSTAL_CODE.matcher(redacted).replaceAll("[POSTAL CODE REDACTED]");
        if (customerName != null && !customerName.isBlank()) {
            redacted = Pattern.compile(
                    Pattern.quote(customerName),
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
            ).matcher(redacted).replaceAll("[CUSTOMER NAME]");
        }
        return redacted;
    }

    private boolean isAddressCorrection(String message) {
        boolean englishOrHinglish = containsAny(message, "address")
                && containsAny(message, "wrong", "incorrect", "correction", "change", "update", "galat");
        boolean hindi = containsAny(message, "पता")
                && containsAny(message, "गलत", "बदल");
        boolean tamil = containsAny(message, "முகவரி")
                && containsAny(message, "தவறு", "மாற்ற");
        return englishOrHinglish || hindi || tamil;
    }

    private boolean containsAddressDetails(String message) {
        return DELIVERY_ADDRESS_PHRASE.matcher(message).find()
                || ADDRESS_HINT.matcher(message).find()
                || containsAny(message, "address", "पता", "முகவரி",
                "i live at", "my location", "house no", "door no",
                "தெரு", "நகர்");
    }

    private boolean isSimpleControlMessage(String message) {
        String normalized = message
                .replace('’', '\'')
                .replaceAll("n't\\b", " not")
                .replaceAll("[^\\p{L}\\p{M}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return switch (normalized) {
            case "yes", "yes please", "no", "no thanks", "no i do not want it",
                    "i do not want it", "stop", "unsubscribe", "haan", "haan ji",
                    "हाँ", "हाँ जी", "नहीं चाहिए", "नही चाहिए", "ஆம்", "வேண்டாம்" -> true;
            default -> false;
        };
    }

    private boolean containsAny(String message, String... values) {
        for (String value : values) {
            if (message.contains(value)) {
                return true;
            }
        }
        return false;
    }
}
