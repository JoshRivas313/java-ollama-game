package com.localagent.domain.exception;

/** Se pidió reponer hasta un objetivo que el producto ya alcanza: no hay nada que pedir. */
public class RestockNotNeededException extends DomainException {

    public RestockNotNeededException(String message) {
        super(message);
    }
}
