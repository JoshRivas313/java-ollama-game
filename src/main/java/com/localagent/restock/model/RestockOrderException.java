package com.localagent.restock.model;

import com.localagent.common.model.DomainException;

public class RestockOrderException extends DomainException {

    public RestockOrderException(String message) {
        super(message);
    }
}
