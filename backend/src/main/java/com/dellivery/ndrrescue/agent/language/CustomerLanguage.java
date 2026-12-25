package com.dellivery.ndrrescue.agent.language;

import java.util.Locale;

public enum CustomerLanguage {

    ENGLISH("en", "English", "Latin script"),
    HINDI("hi", "Hindi", "Devanagari script"),
    TAMIL("ta", "Tamil", "Tamil script");

    private final String code;
    private final String name;
    private final String script;

    CustomerLanguage(String code, String name, String script) {
        this.code = code;
        this.name = name;
        this.script = script;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getScript() {
        return script;
    }

    public static CustomerLanguage fromCode(String code) {
        if (code == null) {
            return ENGLISH;
        }

        return switch (code.trim().toLowerCase(Locale.ROOT)) {
            case "hi" -> HINDI;
            case "ta" -> TAMIL;
            default -> ENGLISH;
        };
    }
}
