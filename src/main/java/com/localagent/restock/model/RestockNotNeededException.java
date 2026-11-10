package com.localagent.restock.model;

import com.localagent.common.model.DomainException;

/** Se pidió reponer hasta un objetivo que el producto ya alcanza: no hay nada que pedir. */
public class RestockNotNeededException extends DomainException {

    public RestockNotNeededException(String message) {
        super(message);
    }
}
