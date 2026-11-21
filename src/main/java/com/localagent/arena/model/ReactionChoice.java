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

    /** La jugada o el objeto que tiene esa clave ({@code attack(rayo)}, {@code heal}, {@code useItem(botiquin)}…), o vacío si no existe. */
    public static Optional<ReactionChoice> byKey(String key) {
        if (key == null) {
            return Optional.empty();
        }
        for (Move m : Move.values()) {
            ReactionChoice c = new ReactionChoice(m, null);
            if (c.key().equals(key)) {
                return Optional.of(c);
            }
        }
        for (Item i : Item.values()) {
            ReactionChoice c = new ReactionChoice(null, i);
            if (c.key().equals(key)) {
                return Optional.of(c);
            }
        }
        return Optional.empty();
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

    // Los espacios entre «razon», «:» y el texto no pueden cruzar de línea: con una razón vacía se llevaría por delante la línea de la jugada.
    private static final Pattern REASON = Pattern.compile("(?im)^[ \\t\\-*>\"'`]*raz[oó]n[ \\t]*[:=][ \\t]*(.*)$");

    /**
     * La razón que escribió el modelo en su línea «razon: …», tal cual pero sin adornos de formato y sin el punto final, y sin pasar de 160
     * caracteres. Vacío si no escribió ninguna. Es lo que el modelo DICE: no se comprueba ni se corrige.
     */
    public static Optional<String> reason(String reply) {
        if (reply == null) {
            return Optional.empty();
        }
        Matcher m = REASON.matcher(reply);
        if (!m.find()) {
            return Optional.empty();
        }
        String text = m.group(1).replaceAll("[*_`\"«»]", "").strip().replaceAll("[.\\s]+$", "");
        if (text.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(text.length() > 160 ? text.substring(0, 157).stripTrailing() + "…" : text);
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
