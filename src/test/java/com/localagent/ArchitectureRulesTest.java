package com.localagent;

import org.junit.jupiter.api.Test;

import java.io.File;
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
 * Reglas de la arquitectura MVC por funcionalidad, comprobadas sobre los imports del código fuente (sin librerías extra):
 * <pre>
 *   model       no importa service, controller, repository, ai, tools ni frameworks
 *   service     no importa capas externas ni frameworks (Spring, JPA, Jackson): usa interfaces (puertos)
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

    private static final List<String> FRAMEWORKS = List.of("org.springframework", "jakarta.", "org.hibernate", "com.fasterxml", "org.slf4j");
    private static final List<String> OUTER_LAYERS = List.of(".controller", ".repository", ".ai.", ".tools", "com.localagent.config");

    /** Archivos de una capa MVC (carpeta con ese nombre) en cualquier funcionalidad. */
    private static List<Path> sources(String layer) throws IOException {
        try (Stream<Path> files = Files.walk(MAIN)) {
            return files.filter(f -> f.toString().endsWith(".java"))
                    .filter(f -> layer.isEmpty() || MAIN.relativize(f).toString().replace(File.separatorChar, '/').contains("/" + layer + "/"))
                    .toList();
        }
    }

    private static List<String> importViolations(String layer, List<String> forbiddenPrefixes) throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : sources(layer)) {
            Matcher m = IMPORT.matcher(Files.readString(file));
            while (m.find()) {
                String imported = m.group(1);
                for (String prefix : forbiddenPrefixes) {
                    if (imported.startsWith(prefix) || (prefix.startsWith(".") && imported.startsWith("com.localagent") && imported.contains(prefix))) {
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
        assertTrue(sources("model").size() >= 8, "model");
        assertTrue(sources("service").size() >= 30, "service");
        assertTrue(sources("controller").size() >= 8, "controller");
        assertTrue(sources("repository").size() >= 10, "repository");
    }

    @Test
    void elModeloNoDependeDeServiciosCapasExternasNiFrameworks() throws IOException {
        List<String> forbidden = new ArrayList<>(OUTER_LAYERS);
        forbidden.add(".service");
        forbidden.addAll(FRAMEWORKS);
        assertEquals(List.of(), importViolations("model", forbidden));
    }

    @Test
    void losServiciosNoDependenDeCapasExternasNiFrameworks() throws IOException {
        // Los casos de uso hablan con la IA y la base solo a través de interfaces (puertos) que viven en service.
        List<String> forbidden = new ArrayList<>(OUTER_LAYERS);
        forbidden.addAll(FRAMEWORKS.stream().filter(f -> !f.equals("org.slf4j")).toList());
        assertEquals(List.of(), importViolations("service", forbidden));
    }

    @Test
    void lasToolsDelModeloYLosControladoresNoAccedenALaPersistencia() throws IOException {
        // Se permite org.springframework.data.domain.Pageable (contrato de paginación web que el controlador traduce a
        // PageQuery); se veda todo acceso a datos: repositorios, JPA, Hibernate y los adaptadores de persistencia.
        List<String> forbidden = List.of(".repository", "jakarta.persistence",
                "org.springframework.data.jpa", "org.springframework.data.repository", "org.hibernate");
        assertEquals(List.of(), importViolations("controller", forbidden));
        assertEquals(List.of(), importViolations("tools", forbidden));
    }

    @Test
    void laPersistenciaNoDependeDeControladoresNiTools() throws IOException {
        assertEquals(List.of(), importViolations("repository", List.of(".controller", ".tools")));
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
