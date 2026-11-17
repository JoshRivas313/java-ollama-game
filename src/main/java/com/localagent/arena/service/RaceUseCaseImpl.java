package com.localagent.arena.service;

import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.ModelReply;
import com.localagent.common.service.ModelGate;
import com.localagent.common.service.ModelPolicy;
import com.localagent.image.model.InvalidImageException;
import com.localagent.image.service.ImageStreamPort;
import com.localagent.image.service.ImageStyle;
import com.localagent.image.service.PartialSvg;
import com.localagent.image.service.SvgSanitizer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RaceUseCaseImpl implements RaceUseCase {

    public static final int MAX_PROMPT = 120;
    /** Cada cuánto, como mucho, se reconstruye y se envía lo dibujado hasta ahora. */
    static final long MIN_GAP_MS = 350;
    private static final Pattern PAINT = Pattern.compile("(?:fill|stroke|stop-color)=\"([^\"]+)\"");

    private final ImageStreamPort stream;
    private final ModelPolicy modelPolicy;
    private final ModelGate gate;

    public RaceUseCaseImpl(ImageStreamPort stream, ModelPolicy modelPolicy, ModelGate gate) {
        this.stream = stream;
        this.modelPolicy = modelPolicy;
        this.gate = gate;
    }

    @Override
    public RaceReport run(String prompt, List<String> models, RaceListener listener) {
        if (prompt == null || prompt.isBlank()) {
            throw new InvalidImageException("Describe al personaje que van a dibujar.");
        }
        if (prompt.strip().length() > MAX_PROMPT) {
            throw new InvalidImageException("La descripción es demasiado larga: el máximo son %d caracteres.".formatted(MAX_PROMPT));
        }
        if (models == null || models.size() != 2 || new HashSet<>(models).size() != 2) {
            throw new InvalidImageException("La carrera es entre dos modelos distintos.");
        }
        models.forEach(modelPolicy::ensureAllowed);   // antes de tocar al modelo
        RaceListener out = listener == null ? RaceListener.NONE : listener;
        String description = prompt.strip();
        return gate.run(() -> race(description, List.copyOf(models), out));
    }

    private RaceReport race(String prompt, List<String> models, RaceListener out) {
        List<RaceFinish> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            CountDownLatch ready = new CountDownLatch(models.size());
            CountDownLatch gun = new CountDownLatch(1);
            List<Future<RaceFinish>> futures = new ArrayList<>();
            for (String model : models) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    gun.await();   // los dos salen a la vez: nadie tiene ventaja por haber empezado antes
                    return drawOne(prompt, model, out);
                }));
            }
            ready.await();
            safe(() -> out.started(models));
            gun.countDown();
            for (Future<RaceFinish> f : futures) {
                results.add(f.get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InvalidImageException("La carrera se interrumpió.");
        } catch (ExecutionException e) {
            throw new IllegalStateException("La carrera falló: " + e.getCause().getMessage(), e.getCause());
        }
        return report(prompt, results);
    }

    private RaceFinish drawOne(String prompt, String model, RaceListener out) {
        long t0 = System.nanoTime();
        StringBuilder text = new StringBuilder();
        int[] chunks = {0};
        long[] lastEmit = {-MIN_GAP_MS};
        SvgSanitizer.Result[] lastGood = new SvgSanitizer.Result[1];   // lo último dibujable: si el final se rompe, se muestra esto
        RaceFinish finish;
        try {
            ModelReply reply = stream.drawStreaming(prompt, new AgentOptions(model, false), ImageStyle.CHARACTER, chunk -> {
                text.append(chunk);
                chunks[0]++;
                long now = millis(t0);
                if (chunk.contains(">") && now - lastEmit[0] >= MIN_GAP_MS) {   // una etiqueta pudo terminar: hay algo nuevo que dibujar
                    PartialSvg.snapshot(text.toString()).ifPresent(snapshot -> {
                        try {
                            SvgSanitizer.Result safe = SvgSanitizer.sanitize(snapshot);
                            lastEmit[0] = now;   // solo cuenta cuando de verdad se envió algo dibujable
                            lastGood[0] = safe;
                            safe(() -> out.update(new RaceUpdate(model, safe.svg(), safe.shapes(), colors(safe.svg()), safe.removed(), chunks[0], now)));
                        } catch (InvalidImageException notYet) {
                            // todavía no hay nada dibujable: se espera al siguiente trozo
                        }
                    });
                }
            });
            String full = reply.text() == null || reply.text().isBlank() ? text.toString() : reply.text();
            try {
                SvgSanitizer.Result safe = SvgSanitizer.sanitize(full);
                finish = new RaceFinish(model, true, safe.svg(), null, safe.shapes(), colors(safe.svg()), safe.removed(), chunks[0],
                        millis(t0), reply.usage() == null ? null : reply.usage().totalTokens(), false);
            } catch (InvalidImageException broken) {
                finish = partialOrFailure(model, broken, lastGood[0], chunks[0], millis(t0));
            }
        } catch (RuntimeException e) {
            finish = partialOrFailure(model, e, lastGood[0], chunks[0], millis(t0));
        }
        RaceFinish done = finish;
        safe(() -> out.finish(done));
        return finish;
    }

    /** Si el final del dibujo se rompió pero antes había algo dibujable, se entrega eso marcado como incompleto; si no, es un fallo. */
    private static RaceFinish partialOrFailure(String model, RuntimeException cause, SvgSanitizer.Result lastGood, int chunks, long ms) {
        if (lastGood != null) {
            return new RaceFinish(model, true, lastGood.svg(), null, lastGood.shapes(), colors(lastGood.svg()), lastGood.removed(), chunks, ms, null, true);
        }
        return new RaceFinish(model, false, null, cause.getMessage() == null ? "No pudo dibujar." : cause.getMessage(), 0, 0, 0, chunks, ms, null, false);
    }

    static int colors(String svg) {
        Set<String> seen = new HashSet<>();
        Matcher m = PAINT.matcher(svg);
        while (m.find()) {
            String color = m.group(1).strip().toLowerCase();
            if (!color.equals("none") && !color.equals("transparent")) {
                seen.add(color);
            }
        }
        return seen.size();
    }

    static RaceReport report(String prompt, List<RaceFinish> results) {
        List<RaceFinish> ok = results.stream().filter(RaceFinish::ok).toList();
        // Quien se quedó a medias no gana en velocidad: no terminó.
        String speed = ok.stream().filter(r -> !r.partial()).min(Comparator.comparingLong(RaceFinish::ms)).map(RaceFinish::model).orElse(null);
        String clean = uniqueBest(ok, Comparator.comparingInt(RaceFinish::removed));
        String detail = uniqueBest(ok, Comparator.comparingInt(RaceFinish::shapes).reversed());
        return new RaceReport(prompt, List.copyOf(results), speed, clean, detail, interpret(results, ok, speed, clean, detail));
    }

    /** El mejor según el criterio, o null si hay empate en lo mejor (o no hay a quién comparar). */
    private static String uniqueBest(List<RaceFinish> ok, Comparator<RaceFinish> order) {
        if (ok.size() < 2) {
            return null;
        }
        List<RaceFinish> sorted = ok.stream().sorted(order).toList();
        return order.compare(sorted.get(0), sorted.get(1)) == 0 ? null : sorted.get(0).model();
    }

    private static String interpret(List<RaceFinish> all, List<RaceFinish> ok, String speed, String clean, String detail) {
        if (ok.isEmpty()) {
            return "Ninguno pudo dibujar al personaje. Prueba con una descripción más simple.";
        }
        if (ok.size() == 1) {
            RaceFinish loser = all.stream().filter(r -> !r.ok()).findFirst().orElseThrow();
            return "%s fue el único que entregó un dibujo; %s no pudo: %s".formatted(shortName(ok.get(0).model()), shortName(loser.model()), loser.error());
        }
        if (ok.stream().anyMatch(RaceFinish::partial)) {
            return interpretWithPartial(ok, detail);
        }
        RaceFinish first = ok.stream().filter(r -> r.model().equals(speed)).findFirst().orElseThrow();
        RaceFinish second = ok.stream().filter(r -> !r.model().equals(speed)).findFirst().orElseThrow();
        StringBuilder text = new StringBuilder("%s terminó primero (%s frente a %s). ".formatted(shortName(first.model()), seconds(first.ms()), seconds(second.ms())));
        if (detail == null) {
            text.append("Dibujaron la misma cantidad de formas (%d). ".formatted(first.shapes()));
        } else {
            RaceFinish more = detail.equals(first.model()) ? first : second;
            RaceFinish less = more == first ? second : first;
            text.append("%s dibujó más formas (%d frente a %d). ".formatted(shortName(more.model()), more.shapes(), less.shapes()));
        }
        if (clean != null) {
            RaceFinish dirty = clean.equals(first.model()) ? second : first;
            text.append("El servidor descartó %d piezas de %s. ".formatted(dirty.removed(), shortName(dirty.model())));
        }
        text.append("Más rápido o con más formas no siempre es mejor dibujo: vota cuál se parece más a lo pedido.");
        return text.toString();
    }

    private static String interpretWithPartial(List<RaceFinish> ok, String detail) {
        StringBuilder text = new StringBuilder();
        for (RaceFinish r : ok) {
            if (r.partial()) {
                text.append("%s se quedó a medias: no cerró bien el SVG, y se muestra lo que alcanzó a dibujar (%s). ".formatted(shortName(r.model()), seconds(r.ms())));
            } else {
                text.append("%s terminó su dibujo en %s. ".formatted(shortName(r.model()), seconds(r.ms())));
            }
        }
        if (detail != null) {
            RaceFinish more = ok.stream().filter(r -> r.model().equals(detail)).findFirst().orElseThrow();
            text.append("%s dibujó más formas (%d). ".formatted(shortName(more.model()), more.shapes()));
        }
        text.append("Vota cuál se parece más a lo pedido.");
        return text.toString();
    }

    private static String seconds(long ms) {
        return ms < 10_000 ? String.format(java.util.Locale.ROOT, "%.1f s", ms / 1000.0) : Math.round(ms / 1000.0) + " s";
    }

    private static String shortName(String model) {
        return model.replaceFirst("^gemma4:", "");
    }

    private static long millis(long from) {
        return (System.nanoTime() - from) / 1_000_000;
    }

    /** Un oyente que falla (por ejemplo, el navegador se desconectó) no debe romper la carrera. */
    private static void safe(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ignored) {
            // la carrera sigue aunque nadie la mire
        }
    }
}
