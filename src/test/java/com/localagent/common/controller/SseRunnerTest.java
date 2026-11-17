package com.localagent.common.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

/** El ciclo de vida de un flujo SSE: si el cliente se va, el trabajo se interrumpe y libera al modelo. */
class SseRunnerTest {

    private final SseRunner runner = new SseRunner(new GlobalExceptionHandler());
    private final CountDownLatch started = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private final CountDownLatch ended = new CountDownLatch(1);
    private final AtomicBoolean interrupted = new AtomicBoolean();

    @RestController
    class Ctl {
        @PostMapping(value = "/slow", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter slow() {
            return runner.run(60_000, sink -> {
                sink.send("hola", "x");
                started.countDown();
                try {
                    release.await();   // hace de modelo: espera hasta que lo liberen o lo interrumpan
                } catch (InterruptedException e) {
                    interrupted.set(true);
                    throw e;
                } finally {
                    ended.countDown();
                }
            });
        }

        @PostMapping(value = "/quick", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter quick() {
            return runner.run(60_000, sink -> sink.send("result", "ok"));
        }

        @PostMapping(value = "/boom", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter boom() {
            return runner.run(60_000, sink -> { throw new IllegalStateException("secreto interno"); });
        }
    }

    private MockMvc mvc() {
        return MockMvcBuilders.standaloneSetup(new Ctl()).build();
    }

    @Test
    void siElClienteSeVaElTrabajoSeInterrumpe() throws Exception {
        MvcResult r = mvc().perform(post("/slow")).andExpect(request().asyncStarted()).andReturn();
        assertTrue(started.await(2, TimeUnit.SECONDS));

        r.getRequest().getAsyncContext().complete();   // el navegador cerró la conexión

        assertTrue(ended.await(2, TimeUnit.SECONDS), "el trabajo debía cortarse al irse el cliente");
        assertTrue(interrupted.get());
    }

    @Test
    void unTrabajoQueTerminaBienNoSeInterrumpeNiAlCerrar() throws Exception {
        MvcResult r = mvc().perform(post("/quick")).andExpect(request().asyncStarted()).andReturn();
        long deadline = System.currentTimeMillis() + 2000;
        String sent = "";
        while (System.currentTimeMillis() < deadline && !sent.contains("event:result")) {
            sent = r.getResponse().getContentAsString();
            Thread.sleep(20);
        }
        assertTrue(sent.contains("event:result") && sent.contains("ok"), sent);
        assertFalse(interrupted.get());
    }

    @Test
    void unFalloLlegaComoEventoErrorSinFiltrarElMensajeInterno() throws Exception {
        MvcResult r = mvc().perform(post("/boom")).andExpect(request().asyncStarted()).andReturn();
        long deadline = System.currentTimeMillis() + 2000;
        String sent = "";
        while (System.currentTimeMillis() < deadline && !sent.contains("event:error")) {
            sent = r.getResponse().getContentAsString();
            Thread.sleep(20);
        }
        assertTrue(sent.contains("event:error") && sent.contains("500"), sent);
        assertFalse(sent.contains("secreto interno"), sent);
    }
}
