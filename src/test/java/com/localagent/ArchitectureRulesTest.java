package com.localagent;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reglas de la arquitectura hexagonal, comprobadas sobre los imports del código fuente (sin librerías extra):
 * <pre>
 *   domain      no importa application, adapter ni ningún framework
 *   application no importa adapter ni frameworks (Spring, JPA, Jackson)
 *   las tools y los controladores no acceden a la persistencia
 *   el tiempo se lee del Clock inyectado, nunca del reloj del sistema
 * </pre>
 * Si un import nuevo rompe una regla, el mensaje dice qué archivo y qué import.
 */
class ArchitectureRulesTest {

    private static final Path MAIN = Path.of("src/main/java/com/localagent");
    private static final Pattern IMPORT = Pattern.compile("^import\\s+(?:static\\s+)?([\\w.]+)(?:\\.\\*)?;", Pattern.MULTILINE);
    private static final Pattern SYSTEM_CLOCK = Pattern.compile(
            "\\b(Instant|LocalDate|LocalDateTime|ZonedDateTime|OffsetDateTime)\\.now\\(\\s*\\)|System\\.currentTimeMillis\\(");

    private static List<Path> sources(String layer) throws IOException {
        try (Stream<Path> files = Files.walk(MAIN.resolve(layer))) {
            return files.filter(f -> f.toString().endsWith(".java")).toList();
        }
    }

    private static List<String> importViolations(String layer, List<String> forbiddenPrefixes) throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : sources(layer)) {
            Matcher m = IMPORT.matcher(Files.readString(file));
            while (m.find()) {
                String imported = m.group(1);
                for (String prefix : forbiddenPrefixes) {
                    if (imported.startsWith(prefix)) {
                        violations.add(MAIN.relativize(file) + " importa " + imported);
                    }
                }
            }
        }
        return violations;
    }

    @Test
    void laPruebaEncuentraElCodigoQueDeberiaVigilar() throws IOException {
        // Evita que las reglas "pasen" por no haber leído ningún archivo.
        assertTrue(sources("domain").size() >= 8, "domain");
        assertTrue(sources("application").size() >= 30, "application");
        assertTrue(sources("adapter").size() >= 30, "adapter");
    }

    @Test
    void elDominioNoDependeDeAplicacionAdaptadoresNiFrameworks() throws IOException {
        assertEquals(List.of(), importViolations("domain", List.of("com.localagent.application", "com.localagent.adapter",
                "org.springframework", "jakarta.", "org.hibernate", "com.fasterxml", "org.slf4j")));
    }

    @Test
    void laAplicacionNoDependeDeAdaptadoresNiFrameworks() throws IOException {
        assertEquals(List.of(), importViolations("application", List.of("com.localagent.adapter", "org.springframework",
                "jakarta.", "org.hibernate", "com.fasterxml")));
    }

    @Test
    void lasToolsDelModeloYLosControladoresNoAccedenALaPersistencia() throws IOException {
        // Se permite org.springframework.data.domain.Pageable (contrato de paginación web que el controlador traduce a
        // PageQuery); se veda todo acceso a datos: repositorios, JPA, Hibernate y los adaptadores de persistencia.
        List<String> forbidden = List.of("com.localagent.adapter.out", "jakarta.persistence",
                "org.springframework.data.jpa", "org.springframework.data.repository", "org.hibernate");
        assertEquals(List.of(), importViolations("adapter/in", forbidden));
    }

    @Test
    void losAdaptadoresDeSalidaNoDependenDeLosDeEntrada() throws IOException {
        assertEquals(List.of(), importViolations("adapter/out", List.of("com.localagent.adapter.in")));
    }

    @Test
    void elTiempoSeLeeDelClockInyectadoNuncaDelRelojDelSistema() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : sources("")) {
            if (SYSTEM_CLOCK.matcher(Files.readString(file)).find()) {
                violations.add(MAIN.relativize(file) + " usa el reloj del sistema; inyecta un Clock");
            }
        }
        assertEquals(List.of(), violations);
    }
}
