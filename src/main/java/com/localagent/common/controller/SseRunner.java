package com.localagent.common.controller;

import com.localagent.common.controller.dto.ApiFailure;
import com.localagent.common.controller.dto.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Ejecuta un trabajo largo y cuenta su avance como flujo SSE. Lo usan todos los controladores en directo, así el ciclo de vida
 * está en un solo sitio: un hilo virtual por trabajo, el error traducido igual que en una petición normal y, sobre todo,
 * <b>si el cliente se va (cierra o recarga la pestaña, o vence el tiempo) el trabajo se interrumpe</b>. Sin eso, el modelo
 * seguía trabajando para nadie y ocupaba su único turno: el siguiente cliente recibía un 429 hasta que terminara.
 */
@Component
public class SseRunner implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(SseRunner.class);

    /** El trabajo: usa {@code sink} para contar su avance y devuelve cuando ya envió su último evento. */
    @FunctionalInterface
    public interface Job {
        void run(Sink sink) throws Exception;
    }

    /** Envía un evento; si el cliente ya no está, no hace nada. */
    @FunctionalInterface
    public interface Sink {
        void send(String name, Object data);
    }

    private final GlobalExceptionHandler errors;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public SseRunner(GlobalExceptionHandler errors) {
        this.errors = errors;
    }

    public SseEmitter run(long timeoutMs, Job job) {
        SseEmitter emitter = new SseEmitter(timeoutMs);
        AtomicBoolean finished = new AtomicBoolean();
        AtomicBoolean abandoned = new AtomicBoolean();
        AtomicReference<Future<?>> task = new AtomicReference<>();
        Runnable abandon = () -> {
            if (finished.get()) {
                return;
            }
            abandoned.set(true);
            Future<?> running = task.get();
            if (running != null && running.cancel(true)) {
                log.info("El cliente se fue: se interrumpe el trabajo para liberar el modelo");
            }
        };
        emitter.onCompletion(abandon);
        emitter.onTimeout(abandon);
        emitter.onError(e -> abandon.run());

        Sink sink = (name, data) -> {
            if (abandoned.get()) {
                return;
            }
            try {
                emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException gone) {
                abandoned.set(true);   // conexión cerrada: no se insiste con cada evento que falte
            }
        };
        task.set(executor.submit(() -> {
            try {
                job.run(sink);
            } catch (Exception e) {
                if (!abandoned.get()) {
                    ResponseEntity<ErrorResponse> failure = errors.translate(e);
                    sink.send("error", new ApiFailure(failure.getStatusCode().value(), failure.getBody()));
                }
            } finally {
                finished.set(true);
                emitter.complete();
            }
        }));
        if (abandoned.get()) {   // el cliente se fue antes de que el trabajo quedara registrado
            task.get().cancel(true);
        }
        return emitter;
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
    }
}
