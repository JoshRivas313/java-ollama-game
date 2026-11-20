package com.localagent.image.model;

import com.localagent.image.dto.CreatedImage;

/**
 * Estado de un dibujo que se crea en segundo plano. Es una foto del momento: no cambia después de entregarse.
 *
 * @param id        identificador del trabajo
 * @param status    RUNNING, DONE, FAILED o CANCELLED
 * @param elapsedMs milisegundos desde que empezó (hasta que terminó, si ya terminó)
 * @param image     el dibujo, solo cuando status es DONE
 * @param error     la causa, solo cuando status es FAILED
 */
public record ImageJob(String id, Status status, long elapsedMs, CreatedImage image, Exception error) {

    public enum Status { RUNNING, DONE, FAILED, CANCELLED }
}
