package com.dellivery.ndrrescue.ndr.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class NdrNotFoundException extends RuntimeException {

    public NdrNotFoundException(String message) {
        super(message);
    }
}
