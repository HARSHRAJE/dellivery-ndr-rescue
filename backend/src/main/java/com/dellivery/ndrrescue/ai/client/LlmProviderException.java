package com.dellivery.ndrrescue.ai.client;

public class LlmProviderException extends RuntimeException {

    public LlmProviderException(String message, Throwable cause) {
        super(message, cause);
    }

    public LlmProviderException(String message) {
        super(message);
    }
}
