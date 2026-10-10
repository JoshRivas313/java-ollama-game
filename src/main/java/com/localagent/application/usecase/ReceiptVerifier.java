package com.localagent.application.usecase;

import com.localagent.application.dto.ReceiptExtraction;
import com.localagent.application.dto.ReceiptResult;
import com.localagent.domain.model.Product;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Comprueba lo que leyó el modelo, que es un dato no confiable: recalcula los importes, compara la suma con el total
 * declarado y busca cada línea en el inventario. No usa el modelo: es código determinista y se prueba sin él.
 *
 * <p>Un total que no cuadra NO siempre es un error de lectura (la boleta puede tener IGV, descuento o envío que no son
 * líneas de producto), por eso se informa la diferencia y se deja la decisión a quien revisa.
 */
final class ReceiptVerifier {

    /** Margen de un centavo: los importes se redondean a dos decimales. */
    private static final long TOLERANCE_CENTS = 1;

    private ReceiptVerifier() {
    }

    record Verified(List<ReceiptResult.Line> lines, double computedTotal, boolean balanced, List<String> warnings) {
    }

    static Verified verify(ReceiptExtraction extraction, List<Product> inventory) {
        List<String> warnings = new ArrayList<>();
        List<ReceiptResult.Line> lines = new ArrayList<>();
        double computed = 0;

        for (ReceiptExtraction.Line raw : extraction.lines()) {
            String description = raw.description() == null ? "" : raw.description().strip();
            double quantity = raw.quantity() == null ? 0 : raw.quantity();
            double unitPrice = raw.unitPrice() == null ? 0 : raw.unitPrice();
            if (raw.quantity() == null || raw.unitPrice() == null) {
                warnings.add("«%s»: el modelo no informó %s.".formatted(description,
                        raw.quantity() == null ? "la cantidad" : "el precio"));
            } else if (quantity <= 0 || unitPrice <= 0) {
                warnings.add("«%s»: cantidad o precio no positivos (%s × %s).".formatted(description, num(quantity), num(unitPrice)));
            }
            double lineTotal = round2(quantity * unitPrice);
            computed += lineTotal;

            ReceiptResult.Match match = match(description, inventory, warnings);
            lines.add(new ReceiptResult.Line(description, quantity, unitPrice, lineTotal, match));
        }
        computed = round2(computed);
        warnDuplicates(lines, warnings);

        Double declared = extraction.declaredTotal();
        // En centavos enteros: restar decimales binarios (99.99 - 100.0 = 0.010000000000005) dejaría fuera el margen justo.
        boolean balanced = declared != null && Math.abs(Math.round(computed * 100) - Math.round(declared * 100)) <= TOLERANCE_CENTS;
        if (lines.isEmpty()) {
            warnings.add("No se encontró ningún producto en el texto.");
        } else if (declared == null) {
            warnings.add("El modelo no encontró el total de la boleta: no se puede comprobar que las líneas cuadren.");
        } else if (!balanced) {
            warnings.add("Las líneas suman %s pero la boleta dice %s (diferencia %s). Puede ser IGV, descuento o envío, o un error de lectura: revísalo."
                    .formatted(num(computed), num(declared), num(round2(declared - computed))));
        }
        return new Verified(List.copyOf(lines), computed, balanced, List.copyOf(warnings));
    }

    /**
     * Un modelo pequeño a veces repite una línea. Dos líneas idénticas pueden ser reales (el mismo producto comprado dos
     * veces), así que solo se avisa; la suma frente al total dice si sobra una.
     */
    private static void warnDuplicates(List<ReceiptResult.Line> lines, List<String> warnings) {
        java.util.Map<String, List<ReceiptResult.Line>> groups = new java.util.LinkedHashMap<>();
        for (ReceiptResult.Line l : lines) {
            groups.computeIfAbsent(String.join(" ", tokens(l.description())) + "|" + l.quantity() + "|" + l.unitPrice(),
                    k -> new ArrayList<>()).add(l);
        }
        for (List<ReceiptResult.Line> group : groups.values()) {
            if (group.size() > 1) {
                warnings.add("«%s» aparece más de una vez con la misma cantidad y precio: ¿es una línea repetida por error?"
                        .formatted(group.get(0).description()));
            }
        }
    }

    /**
     * Un producto coincide si TODAS las palabras de su nombre aparecen en la descripción, o como prefijo de una palabra
     * de ella de al menos 3 letras ("tecl." encaja con "Teclado"). Con varios candidatos gana el de nombre más largo; si
     * dos empatan, es ambiguo y no se elige ninguno.
     */
    private static ReceiptResult.Match match(String description, List<Product> inventory, List<String> warnings) {
        List<String> words = tokens(description);
        Product best = null;
        int bestSize = 0;
        boolean tie = false;
        for (Product p : inventory) {
            List<String> name = tokens(p.getName());
            if (name.isEmpty() || !name.stream().allMatch(n -> covered(n, words))) {
                continue;
            }
            if (name.size() > bestSize) {
                best = p; bestSize = name.size(); tie = false;
            } else if (name.size() == bestSize) {
                tie = true;
            }
        }
        if (best == null) {
            warnings.add("«%s» no coincide con ningún producto del inventario.".formatted(description));
            return null;
        }
        if (tie) {
            warnings.add("«%s» podría ser más de un producto del inventario.".formatted(description));
            return null;
        }
        return new ReceiptResult.Match(best.getId(), best.getName());
    }

    private static boolean covered(String nameWord, List<String> words) {
        return words.stream().anyMatch(w -> w.equals(nameWord) || (w.length() >= 3 && nameWord.startsWith(w)));
    }

    private static List<String> tokens(String text) {
        String plain = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").strip();
        return plain.isEmpty() ? List.of() : Arrays.asList(plain.split(" "));
    }

    private static double round2(double v) {
        return Math.round(v * 100d) / 100d;
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.2f", v);
    }
}
