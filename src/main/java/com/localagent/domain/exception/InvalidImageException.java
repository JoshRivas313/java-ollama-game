package com.localagent.domain.exception;

/** La imagen no se puede crear: la descripción está vacía o el modelo no devolvió un dibujo utilizable. */
public class InvalidImageException extends DomainException {

    public InvalidImageException(String message) {
        super(message);
    }
}
