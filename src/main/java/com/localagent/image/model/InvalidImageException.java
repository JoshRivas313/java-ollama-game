package com.localagent.image.model;

import com.localagent.common.model.DomainException;

/** La imagen no se puede crear: la descripción está vacía o el modelo no devolvió un dibujo utilizable. */
public class InvalidImageException extends DomainException {

    public InvalidImageException(String message) {
        super(message);
    }
}
