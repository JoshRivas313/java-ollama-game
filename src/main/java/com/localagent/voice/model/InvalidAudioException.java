package com.localagent.voice.model;

import com.localagent.common.model.DomainException;

/** El audio no se puede transcribir: está vacío, es demasiado grande o no es un WAV. */
public class InvalidAudioException extends DomainException {

    public InvalidAudioException(String message) {
        super(message);
    }
}
