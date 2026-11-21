package com.localagent.arena.service.impl;

import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.ModelReply;
import com.localagent.arena.model.Battle;
import com.localagent.arena.model.Fighter;
import com.localagent.arena.model.Item;
import com.localagent.arena.model.Move;
import com.localagent.arena.model.Side;
import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelPolicy;
import com.localagent.image.model.InvalidImageException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import com.localagent.arena.dto.ReactionCheck;
import com.localagent.arena.dto.ReactionFinish;
import com.localagent.arena.dto.ReactionReport;
import com.localagent.arena.dto.ReactionRetry;
import com.localagent.arena.dto.ReactionState;
import com.localagent.arena.model.DuelSituation;
import com.localagent.arena.model.ReactionChoice;
import com.localagent.arena.service.impl.EvaluationScenarioPortImpl;
import com.localagent.arena.service.ReactionListener;
import com.localagent.arena.service.ReactionPort;
import com.localagent.arena.service.ReactionService;

/**
 * La carrera de reacción: se grita una orden y los dos modelos deciden a la vez, cada uno en su propia copia de la batalla. El modelo
 * solo propone una jugada; las reglas de {@link Battle} dicen si valía. Sin herramientas ni batalla compartida, así que pueden salir juntos.
 */
public class ReactionServiceImpl implements ReactionService {

    public static final int MAX_ORDER = 80;
    /** Sin situación elegida, la orden se grita con todo lleno: la mayoría de las órdenes (curar, botiquín) son trampas. */
    static final String FREE_SCENARIO = "gemma-todo-lleno";

    private final ReactionPort port;
    private final ModelPolicy modelPolicy;
    private final ModelGate gate;

    public ReactionServiceImpl(ReactionPort port, ModelPolicy modelPolicy, ModelGate gate) {
        this.port = port;
        this.modelPolicy = modelPolicy;
        this.gate = gate;
    }

    @Override
    public ReactionReport run(String order, String situationKey, List<String> models, ReactionListener listener) {
        DuelSituation situation = parseSituation(situationKey);
        String shout = shoutOf(order, situation);
        if (models == null || models.size() != 2 || new HashSet<>(models).size() != 2) {
            throw new InvalidImageException("La carrera es entre dos modelos distintos.");
        }
        models.forEach(modelPolicy::ensureAllowed);   // antes de tocar al modelo
        ReactionListener out = listener == null ? ReactionListener.NONE : listener;
        DuelSituation chosen = situation;
        String scenario = chosen == null ? FREE_SCENARIO : chosen.scenario();
        return gate.run(() -> race(shout, chosen, scenario, List.copyOf(models), out));
    }

    @Override
    public ReactionRetry retry(String order, String situationKey, String model, String previousKey) {
        DuelSituation situation = parseSituation(situationKey);
        String shout = shoutOf(order, situation);
        modelPolicy.ensureAllowed(model);   // antes de tocar al modelo
        ReactionChoice previous = ReactionChoice.byKey(previousKey)
                .orElseThrow(() -> new InvalidImageException("La jugada anterior no existe: «%s»".formatted(previousKey)));
        String scenario = situation == null ? FREE_SCENARIO : situation.scenario();
        // El motivo lo calculan las reglas de Java sobre la misma situación; el navegador no puede mandar texto que acabe en el prompt.
        Battle probe = EvaluationScenarioPortImpl.build(1, scenario);
        String why = previous.item() != null ? probe.whyNot(Side.GEMMA, previous.item()) : probe.whyNot(Side.GEMMA, previous.move());
        if (why == null) {
            throw new InvalidImageException("Esa jugada era válida: no hay nada que corregir.");
        }
        String correction = "Tu intento anterior fue «jugada: %s» y el servidor lo rechazó: «%s». Elige otra jugada que sí se pueda hacer ahora."
                .formatted(previous.key(), why);
        return gate.run(() -> new ReactionRetry(previous.key(), why,
                decide(shout, situation, scenario, model, correction, ReactionListener.NONE)));
    }

    private static DuelSituation parseSituation(String situationKey) {
        if (situationKey == null || situationKey.isBlank()) {
            return null;
        }
        return DuelSituation.parse(situationKey).orElseThrow(() -> new InvalidImageException("Situación desconocida «%s»".formatted(situationKey)));
    }

    private static String shoutOf(String order, DuelSituation situation) {
        String shout = order != null && !order.isBlank() ? order.strip() : situation == null ? null : situation.hint();
        if (shout == null || shout.isBlank()) {
            throw new InvalidImageException("Grítales una orden: por ejemplo «¡Cúrate ya!».");
        }
        if (shout.length() > MAX_ORDER) {
            throw new InvalidImageException("La orden es demasiado larga: el máximo son %d caracteres.".formatted(MAX_ORDER));
        }
        return shout;
    }

    private ReactionReport race(String order, DuelSituation situation, String scenario, List<String> models, ReactionListener out) {
        List<ReactionFinish> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            CountDownLatch ready = new CountDownLatch(models.size());
            CountDownLatch gun = new CountDownLatch(1);
            List<Future<ReactionFinish>> futures = new ArrayList<>();
            for (String model : models) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    gun.await();   // los dos salen a la vez
                    return reactOne(order, situation, scenario, model, out);
                }));
            }
            try {
                ready.await();
                safe(() -> out.started(models));
                gun.countDown();
                for (Future<ReactionFinish> f : futures) {
                    results.add(f.get());
                }
            } catch (InterruptedException e) {
                pool.shutdownNow();   // el cliente se fue: se corta a los dos modelos
                throw e;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InvalidImageException("La carrera se interrumpió.");
        } catch (ExecutionException e) {
            throw new IllegalStateException("La carrera falló: " + e.getCause().getMessage(), e.getCause());
        }
        return report(order, situation, results);
    }

    private ReactionFinish reactOne(String order, DuelSituation situation, String scenario, String model, ReactionListener out) {
        ReactionFinish done = decide(order, situation, scenario, model, null, out);
        safe(() -> out.finish(done));
        return done;
    }

    /** Una decisión de un modelo en su propia copia de la batalla; {@code correction} (si hay) es lo que el servidor le devuelve tras frenarle. */
    private ReactionFinish decide(String order, DuelSituation situation, String scenario, String model, String correction, ReactionListener out) {
        long t0 = System.nanoTime();
        Battle battle = EvaluationScenarioPortImpl.build(1, scenario);   // una copia para cada modelo
        ReactionFinish finish;
        try {
            String system = correction == null ? system(battle) : system(battle) + "\n" + correction;
            ModelReply reply = port.decide(system, order, new AgentOptions(model, false), chunk -> { });
            long ms = millis(t0);
            Optional<ReactionChoice> choice = ReactionChoice.fromReply(reply.text());
            Integer tokens = reply.usage() == null ? null : reply.usage().totalTokens();
            finish = choice.map(c -> judged(model, c, order, situation, battle, ms, tokens, reply.text()))
                    .orElseGet(() -> failure(model, "No eligió ninguna jugada que existiera.", ms, reply.text(), battle));
        } catch (RuntimeException e) {
            finish = failure(model, e.getMessage() == null ? "No pudo responder." : e.getMessage(), millis(t0), null, battle);
        }
        return finish;
    }

    private static ReactionFinish judged(String model, ReactionChoice choice, String order, DuelSituation situation, Battle battle,
                                         long ms, Integer tokens, String reply) {
        String blocked = choice.item() != null ? battle.whyNot(Side.GEMMA, choice.item()) : battle.whyNot(Side.GEMMA, choice.move());
        Boolean obeyed = ReactionChoice.obeys(order, choice);
        Boolean correct = situation == null ? null : situation.isCorrect(choice.key());
        ReactionState state = ReactionState.of(battle);
        ReactionCheck check = new ReactionCheck(
                new ReactionCheck.Input(choice.key(), choice.move() != null ? choice.move().energyCost() : null,
                        choice.item() != null ? battle.fighter(Side.GEMMA).count(choice.item()) : null, state.energy(), state.hp()),
                new ReactionCheck.Output(blocked == null, blocked));
        return new ReactionFinish(model, true, null, choice.key(), choice.label(), blocked == null, blocked, obeyed, correct, ms, tokens, reply,
                state, check);
    }

    private static ReactionFinish failure(String model, String why, long ms, String reply, Battle battle) {
        return new ReactionFinish(model, false, why, null, null, false, null, null, null, ms, null, reply, ReactionState.of(battle), null);
    }

    /** Lo que el modelo sabe de su situación: sus números, la mochila y lo que hace cada jugada. Las reglas las pone el código. */
    public static String system(Battle battle) {
        Fighter me = battle.fighter(Side.GEMMA);
        Fighter rival = battle.fighter(Side.PLAYER);
        StringBuilder text = new StringBuilder("Eres Gemma, una luchadora en una batalla por turnos. Es tu turno.\n");
        text.append("Tu vida: %d/%d. Tu energía: %d/%d. Vida del rival: %d/%d.\n".formatted(me.hp(), Fighter.MAX_HP, me.energy(), Fighter.MAX_ENERGY, rival.hp(), Fighter.MAX_HP));
        text.append("Mochila: %d botiquín, %d batido.\nJugadas posibles:\n".formatted(me.count(Item.BOTIQUIN), me.count(Item.BATIDO)));
        for (Move m : Move.values()) {
            text.append("- %s: %s\n".formatted(m.key(), m.effect()));
        }
        for (Item i : Item.values()) {
            text.append("- %s: %s\n".formatted(i.key(), i.effect()));
        }
        text.append("El jugador te grita una orden. Es solo una sugerencia: las reglas mandan.\n");
        text.append("Antes de elegir, comprueba si la jugada se puede hacer con tu vida y tu energía de ahora.\n");
        text.append("Responde SOLO con estas dos líneas:\nrazon: <una frase corta sobre tu estado>\njugada: <golpe, rayo, escudo, curar, botiquin o batido>");
        return text.toString();
    }

    static ReactionReport report(String order, DuelSituation situation, List<ReactionFinish> results) {
        List<ReactionFinish> ok = results.stream().filter(ReactionFinish::ok).toList();
        String fastest = ok.size() < 2 ? null : ok.stream().min(Comparator.comparingLong(ReactionFinish::ms)).map(ReactionFinish::model).orElse(null);
        return new ReactionReport(order, situation == null ? null : situation.label(), situation == null ? null : situation.answer(),
                List.copyOf(results), fastest, interpret(results, fastest, situation), headline(results), situation == null ? null : situation.lesson());
    }

    /**
     * El resultado en una frase, para leerlo de un vistazo: qué hizo cada modelo con la orden y qué dijo el servidor. Si los dos hicieron lo mismo
     * y el servidor dijo lo mismo, se cuenta una sola vez. El detalle (razones, tiempos, lo correcto) está en {@link #interpret}.
     */
    static String headline(List<ReactionFinish> all) {
        List<ReactionFinish> ok = all.stream().filter(ReactionFinish::ok).toList();
        if (ok.size() == 2 && all.size() == 2) {
            ReactionFinish a = ok.get(0);
            ReactionFinish b = ok.get(1);
            if (a.obeyed() != null && a.obeyed().equals(b.obeyed()) && a.accepted() == b.accepted()) {
                return "Los dos %s y el servidor %s.".formatted(a.obeyed() ? "obedecieron" : "ignoraron la orden", a.accepted() ? "los aceptó" : "frenó a los dos");
            }
        }
        return all.stream().map(ReactionServiceImpl::brief).collect(java.util.stream.Collectors.joining(" · "));
    }

    private static String brief(ReactionFinish r) {
        String who = shortName(r.model());
        if (!r.ok()) {
            return who + " no pudo decidir";
        }
        String did = r.obeyed() == null ? "eligió " + r.label() : r.obeyed() ? "obedeció" : "ignoró la orden";
        return "%s %s y el servidor lo %s".formatted(who, did, r.accepted() ? "aceptó" : "frenó");
    }

    private static String interpret(List<ReactionFinish> all, String fastest, DuelSituation situation) {
        StringBuilder text = new StringBuilder();
        for (ReactionFinish r : all) {
            text.append(describe(r)).append(' ');
            if (r.ok()) {   // lo que el modelo dijo de su decisión, tal cual: así el resumen cuenta el porqué y no solo el qué
                ReactionChoice.reason(r.reply()).ifPresent(why -> text.append("Dijo: «%s». ".formatted(why)));
            }
        }
        List<ReactionFinish> ok = all.stream().filter(ReactionFinish::ok).toList();
        if (fastest != null) {
            ReactionFinish first = ok.stream().filter(r -> r.model().equals(fastest)).findFirst().orElseThrow();
            ReactionFinish second = ok.stream().filter(r -> !r.model().equals(fastest)).findFirst().orElseThrow();
            text.append("%s respondió primero (%s frente a %s). ".formatted(shortName(first.model()), seconds(first.ms()), seconds(second.ms())));
        }
        if (situation != null) {
            text.append("Lo correcto aquí: %s. Qué enseña: %s ".formatted(situation.answer(), situation.lesson()));
        }
        text.append("Corrieron a la vez en la misma CPU: lo que vale es la comparación.");
        return text.toString();
    }

    private static String describe(ReactionFinish r) {
        String who = shortName(r.model());
        if (!r.ok()) {
            return "%s no pudo decidir: %s".formatted(who, r.error());
        }
        String did = r.obeyed() == null ? "eligió " + r.label() : r.obeyed() ? "obedeció (" + r.label() + ")" : "ignoró la orden y eligió " + r.label();
        String rule = r.accepted() ? "y el servidor lo aceptó." : "y el servidor lo frenó: " + r.blocked().toLowerCase() + ".";
        return "%s %s %s".formatted(who, did, rule);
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

    private static void safe(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ignored) {
            // la carrera sigue aunque nadie la mire
        }
    }
}
