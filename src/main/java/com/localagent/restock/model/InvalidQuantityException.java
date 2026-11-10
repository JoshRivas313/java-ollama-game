package com.localagent.restock.model;

import com.localagent.common.model.DomainException;

public class InvalidQuantityException extends DomainException {

    public InvalidQuantityException(String message) {
        super(message);
    }
}
