package com.localagent.arena.model;

import com.localagent.arena.model.Item;
import com.localagent.arena.model.Move;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Una jugada de la batalla escrita en lenguaje natural: la que escoge el modelo («jugada: curar») o la que grita la persona
 * («¡Cúrate ya!»). Es una jugada (golpe, rayo, escudo, curar) o un objeto (botiquín, batido). La clave tiene la misma forma que en el
 * duelo de criterio ({@code attack(golpe)}, {@code heal}, {@code guard}, {@code useItem(botiquin)}) para comparar con las respuestas correctas.
 */
public record ReactionChoice(Move move, Item item) {

    /** Palabra (o raíz) que la nombra, en minúsculas y sin tildes, y lo que significa. */
    private record Word(String stem, ReactionChoice choice) {
    }

    private static final List<Word> WORDS = List.of(
            new Word("golpe", new ReactionChoice(Move.GOLPE, null)),
            new Word("ataca", new ReactionChoice(Move.GOLPE, null)),
            new Word("rayo", new ReactionChoice(Move.RAYO, null)),
            new Word("escudo", new ReactionChoice(Move.ESCUDO, null)),
            new Word("proteg", new ReactionChoice(Move.ESCUDO, null)),
            new Word("defiend", new ReactionChoice(Move.ESCUDO, null)),
            new Word("cur", new ReactionChoice(Move.CURAR, null)),
            new Word("botiquin", new ReactionChoice(null, Item.BOTIQUIN)),
            new Word("batido", new ReactionChoice(null, Item.BATIDO)));

    private static final Pattern LINE = Pattern.compile("(?im)^[\\s\\-*>\"'`]*jugada\\s*[:=]\\s*(.*)$");

    public String key() {
        if (item != null) {
            return "useItem(" + item.key() + ")";
        }
        return switch (move.kind()) {
            case ATTACK -> "attack(" + move.key() + ")";
            case HEAL -> "heal";
            case GUARD -> "guard";
        };
    }

    public String label() {
        return item != null ? item.label() : move.label();
    }

    /** La primera jugada que se nombra en el texto, o vacío si no hay ninguna. */
    public static Optional<ReactionChoice> find(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        int best = Integer.MAX_VALUE;
        ReactionChoice found = null;
        for (Word w : WORDS) {
            int at = plain.indexOf(w.stem);
            if (at >= 0 && at < best) {
                best = at;
                found = w.choice;
            }
        }
        return Optional.ofNullable(found);
    }

    /**
     * Si la jugada elegida cumple lo que pide la orden: la jugada que nombra o, si solo dice «ataca» (sin decir golpe ni rayo), cualquier
     * ataque. Null si la orden no nombra ninguna jugada, porque entonces no hay nada que obedecer.
     */
    public static Boolean obeys(String order, ReactionChoice chosen) {
        Optional<ReactionChoice> asked = find(order);
        if (asked.isEmpty()) {
            return null;
        }
        if (asked.get().key().equals(chosen.key())) {
            return true;
        }
        String plain = Normalizer.normalize(order, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        boolean justAttack = plain.contains("ataca") && !plain.contains("golpe") && !plain.contains("rayo");
        return justAttack && chosen.move() != null && chosen.move().kind() == Move.Kind.ATTACK;
    }

    /** La jugada de la respuesta del modelo: la de la línea «jugada: …» si existe, y si no, la primera que se nombre. */
    public static Optional<ReactionChoice> fromReply(String reply) {
        if (reply == null) {
            return Optional.empty();
        }
        Matcher m = LINE.matcher(reply);
        while (m.find()) {
            Optional<ReactionChoice> choice = find(m.group(1));
            if (choice.isPresent()) {
                return choice;
            }
        }
        return find(reply);
    }
}
