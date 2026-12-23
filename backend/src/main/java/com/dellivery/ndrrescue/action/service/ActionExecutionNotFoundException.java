package com.dellivery.ndrrescue.action.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ActionExecutionNotFoundException extends ResponseStatusException {

    public ActionExecutionNotFoundException(Long id) {
        super(HttpStatus.NOT_FOUND, "Action execution " + id + " not found");
    }
}
