package com.localagent.domain.exception;

/** La boleta no se puede leer: no trae texto o el texto no contiene nada que extraer. */
public class InvalidReceiptException extends DomainException {

    public InvalidReceiptException(String message) {
        super(message);
    }
}
