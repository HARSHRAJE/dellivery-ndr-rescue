package com.dellivery.ndrrescue.tms.client;

public class TmsRequestTimeoutException extends RuntimeException {

    public TmsRequestTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
