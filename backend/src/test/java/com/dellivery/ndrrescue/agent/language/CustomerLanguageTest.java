package com.dellivery.ndrrescue.agent.language;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CustomerLanguageTest {

    private final CustomerLanguageDetector detector = new CustomerLanguageDetector();
    private final LanguageScriptValidator validator = new LanguageScriptValidator();

    @Test
    void detectsNativeScriptsAndLeavesLatinOrTiedMessagesToPreference() {
        assertEquals(
                CustomerLanguage.HINDI,
                detector.detect("मेरा पार्सल कहाँ है?")
        );
        assertEquals(
                CustomerLanguage.TAMIL,
                detector.detect("எனது பார்சல் எங்கே?")
        );
        assertNull(detector.detect("mera parcel kahan hai"));
        assertNull(detector.detect("अஆ"));
    }

    @Test
    void resolvesNativeScriptBeforeExplicitAndSavedPreferences() {
        assertEquals(
                CustomerLanguage.HINDI,
                detector.resolve("मेरा पार्सल", "ta", "en", "en")
        );
        assertEquals(
                CustomerLanguage.TAMIL,
                detector.resolve("en parcel naalaiku", "ta", "hi", "en")
        );
        assertEquals(
                CustomerLanguage.HINDI,
                detector.resolve("hello", null, "hi", "en")
        );
        assertEquals(
                CustomerLanguage.ENGLISH,
                detector.resolve("hello", null, null, null)
        );
    }

    @Test
    void validatesRequiredNativeScriptButRejectsEmptyReplies() {
        assertTrue(validator.isValid("कृपया प्रतीक्षा करें। AWB 123", CustomerLanguage.HINDI));
        assertFalse(validator.isValid("Please wait. AWB 123", CustomerLanguage.HINDI));
        assertTrue(validator.isValid("சற்று காத்திருக்கவும். AWB 123", CustomerLanguage.TAMIL));
        assertFalse(validator.isValid("   ", CustomerLanguage.ENGLISH));
        assertTrue(validator.isValid("Please wait. AWB 123", CustomerLanguage.ENGLISH));
    }
}
