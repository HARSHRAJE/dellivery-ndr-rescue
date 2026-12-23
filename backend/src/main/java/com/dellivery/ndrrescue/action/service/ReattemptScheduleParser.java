package com.dellivery.ndrrescue.action.service;

import com.dellivery.ndrrescue.action.dto.ReattemptRequest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class ReattemptScheduleParser {

    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");
    private static final Pattern ISO_DATE = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b");
    private static final DateTimeFormatter DISPLAY_DATE =
            DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);

    public Optional<ReattemptRequest> parse(String customerMessage) {
        if (customerMessage == null || customerMessage.isBlank()) {
            return Optional.empty();
        }

        LocalDate date = parseDate(customerMessage).orElse(null);
        String slot = parseSlot(customerMessage).orElse(null);
        if (date == null || slot == null || !isAllowedDate(date)) {
            return Optional.empty();
        }
        return Optional.of(new ReattemptRequest(
                date.toString(),
                slot,
                "Customer-confirmed delivery reattempt"
        ));
    }

    public boolean isAllowedDate(LocalDate date) {
        LocalDate today = LocalDate.now(INDIA_ZONE);
        return !date.isBefore(today)
                && !date.isAfter(today.plusDays(3))
                && date.getDayOfWeek() != java.time.DayOfWeek.SUNDAY;
    }

    public String confirmationPrompt(String language, ReattemptRequest request) {
        LocalDate date = LocalDate.parse(request.date());
        String displayDate = DISPLAY_DATE.format(date);
        return switch (normalizeLanguage(language)) {
            case "hi" -> "क्या आप " + displayDate + " को "
                    + hindiSlot(request.slot()) + " समय पर दोबारा डिलीवरी की पुष्टि करते हैं?";
            case "hinglish" -> "Kya aap " + displayDate + " ko "
                    + request.slot() + " slot mein reattempt confirm karte hain?";
            case "ta" -> "இந்த " + displayDate + " அன்று "
                    + tamilSlot(request.slot()) + " நேரத்தில் மீண்டும் டெலிவரி செய்யலாமா?";
            default -> "Please confirm delivery on " + displayDate
                    + " in the " + request.slot() + " slot.";
        };
    }

    public String detailsPrompt(String language) {
        return switch (normalizeLanguage(language)) {
            case "hi" -> "कृपया अगले तीन दिनों में डिलीवरी की तारीख और समय चुनें: सुबह, दोपहर या शाम। रविवार उपलब्ध नहीं है।";
            case "hinglish" -> "Please delivery date agle 3 din mein batayein aur morning, afternoon, ya evening slot choose karein. Sunday available nahi hai.";
            case "ta" -> "அடுத்த மூன்று நாட்களுக்குள் டெலிவரி தேதியையும் காலை, பிற்பகல் அல்லது மாலை நேரத்தையும் தெரிவிக்கவும். ஞாயிற்றுக்கிழமை கிடையாது.";
            default -> "Please provide a delivery date within the next three days and choose a morning, afternoon, or evening slot. Sunday is unavailable.";
        };
    }

    private Optional<LocalDate> parseDate(String message) {
        Matcher matcher = ISO_DATE.matcher(message);
        if (matcher.find()) {
            try {
                return Optional.of(LocalDate.parse(matcher.group()));
            } catch (DateTimeParseException invalidDate) {
                return Optional.empty();
            }
        }

        String normalized = message.toLowerCase(Locale.ROOT);
        LocalDate today = LocalDate.now(INDIA_ZONE);
        if (containsAny(normalized, "day after tomorrow", "परसों", "parso", "நாளை மறுநாள்")) {
            return Optional.of(today.plusDays(2));
        }
        if (containsAny(normalized, "tomorrow", "कल", "kal", "நாளை", "நாளைக்கு")) {
            return Optional.of(today.plusDays(1));
        }
        if (containsAny(normalized, "today", "आज", "aaj", "இன்று")) {
            return Optional.of(today);
        }
        return Optional.empty();
    }

    private Optional<String> parseSlot(String message) {
        String normalized = message.toLowerCase(Locale.ROOT);
        if (containsAny(normalized, "morning", "सुबह", "subah", "காலை")) {
            return Optional.of("morning");
        }
        if (containsAny(normalized, "afternoon", "दोपहर", "dopahar", "பிற்பகல்")) {
            return Optional.of("afternoon");
        }
        if (containsAny(normalized, "evening", "शाम", "shaam", "மாலை")) {
            return Optional.of("evening");
        }
        return Optional.empty();
    }

    private boolean containsAny(String message, String... phrases) {
        for (String phrase : phrases) {
            if (message.contains(phrase)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeLanguage(String language) {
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

    private String hindiSlot(String slot) {
        return switch (slot) {
            case "morning" -> "सुबह";
            case "afternoon" -> "दोपहर";
            default -> "शाम";
        };
    }

    private String tamilSlot(String slot) {
        return switch (slot) {
            case "morning" -> "காலை";
            case "afternoon" -> "பிற்பகல்";
            default -> "மாலை";
        };
    }
}
