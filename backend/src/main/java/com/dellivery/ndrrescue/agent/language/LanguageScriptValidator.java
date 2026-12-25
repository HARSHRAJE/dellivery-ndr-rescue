package com.dellivery.ndrrescue.agent.language;

import org.springframework.stereotype.Component;

@Component
public class LanguageScriptValidator {

    public boolean isValid(String response, CustomerLanguage language) {
        if (response == null || response.isBlank()) {
            return false;
        }
        if (language == CustomerLanguage.ENGLISH) {
            return true;
        }

        int hindiCount = 0;
        int tamilCount = 0;
        for (int index = 0; index < response.length();) {
            int codePoint = response.codePointAt(index);
            if (codePoint >= 0x0900 && codePoint <= 0x097F) {
                hindiCount++;
            }
            if (codePoint >= 0x0B80 && codePoint <= 0x0BFF) {
                tamilCount++;
            }
            index += Character.charCount(codePoint);
        }

        return switch (language) {
            case HINDI -> hindiCount > 0;
            case TAMIL -> tamilCount > 0;
            case ENGLISH -> true;
        };
    }

    public String correctionInstruction(CustomerLanguage language) {
        return "Your previous response did not use the required "
                + language.getScript()
                + ". Rewrite the customer-facing reply entirely in "
                + language.getName()
                + " using "
                + language.getScript()
                + ". Preserve the original intent, action fields, and JSON schema.";
    }
}
