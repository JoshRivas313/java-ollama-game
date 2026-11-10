package com.localagent.inventory.model;

import com.localagent.common.model.DomainException;

public class InvalidStockException extends DomainException {

    public InvalidStockException(String message) {
        super(message);
    }
}
