package com.dellivery.ndrrescue.agent.language;

import org.springframework.stereotype.Component;

@Component
public class CustomerLanguageDetector {

    public CustomerLanguage detect(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }

        int hindiCount = 0;
        int tamilCount = 0;
        for (int index = 0; index < message.length();) {
            int codePoint = message.codePointAt(index);
            if (codePoint >= 0x0900 && codePoint <= 0x097F) {
                hindiCount++;
            }
            if (codePoint >= 0x0B80 && codePoint <= 0x0BFF) {
                tamilCount++;
            }
            index += Character.charCount(codePoint);
        }

        if (hindiCount > tamilCount) {
            return CustomerLanguage.HINDI;
        }
        if (tamilCount > hindiCount) {
            return CustomerLanguage.TAMIL;
        }
        return null;
    }

    public CustomerLanguage resolve(
            String message,
            String explicitPreference,
            String savedPreference,
            String shipmentPreference
    ) {
        CustomerLanguage detected = detect(message);
        if (detected != null) {
            return detected;
        }
        if (explicitPreference != null && !explicitPreference.isBlank()) {
            return CustomerLanguage.fromCode(explicitPreference);
        }
        if (savedPreference != null && !savedPreference.isBlank()) {
            return CustomerLanguage.fromCode(savedPreference);
        }
        return CustomerLanguage.fromCode(shipmentPreference);
    }
}
