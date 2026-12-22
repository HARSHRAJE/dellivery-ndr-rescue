package com.dellivery.ndrrescue.ingestion.service;

public class InvalidNdrRecordException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public InvalidNdrRecordException(String message) {
        super(message);
    }
}
