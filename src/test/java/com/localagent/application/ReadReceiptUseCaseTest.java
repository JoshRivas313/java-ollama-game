package com.localagent.application;

import com.localagent.application.config.ModelGate;
import com.localagent.application.config.ModelPolicy;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.PageQuery;
import com.localagent.application.dto.PageResult;
import com.localagent.application.dto.ReceiptExtraction;
import com.localagent.application.dto.ReceiptResult;
import com.localagent.application.dto.Stage;
import com.localagent.application.dto.TokenUsage;
import com.localagent.application.exception.ModelNotAllowedException;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.usecase.ReadReceiptUseCaseImpl;
import com.localagent.domain.exception.InvalidReceiptException;
import com.localagent.domain.model.Product;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lo que lee el modelo es un dato no confiable: estas pruebas comprueban lo que el SERVIDOR hace con él (recalcular,
 * comparar con el total y buscar en el inventario), sin ningún modelo. Los casos salen de la prueba con boletas reales
 * de formatos distintos, donde el modelo leyó "3u" como cantidad 1.
 */
class ReadReceiptUseCaseTest {

    private static final ModelGate GATE = new ModelGate(1, Duration.ofMillis(50));
    private static final ModelPolicy POLICY = new ModelPolicy(Set.of("gemma4:e2b"));

    private static Product product(long id, String name) {
        return new Product(id, name, 5, 2, new BigDecimal("10"));
    }

    private static final List<Product> INVENTORY = List.of(product(1, "Teclado Logitech"), product(2, "Mouse MX Master"),
            product(3, "Webcam HD"), product(4, "Mouse Logitech"), product(5, "Mouse Gamer"), product(6, "Mouse Pro"),
            product(7, "Cámara IP"));

    private final List<String> extractCalls = new ArrayList<>();

    private static ReceiptExtraction.Line line(String d, Double q, Double p) {
        return new ReceiptExtraction.Line(d, q, p);
    }

    private ReceiptResult read(ReceiptExtraction extraction) {
        return new ReadReceiptUseCaseImpl((text, options) -> { extractCalls.add(text); return extraction; }, inventory(),
                POLICY, GATE).read("texto de la boleta", new AgentOptions("gemma4:e2b", false));
    }

    private static ProductPersistencePort inventory() {
        return new ProductPersistencePort() {
            public Optional<Product> findById(long id) { return INVENTORY.stream().filter(p -> p.getId() == id).findFirst(); }
            public List<Product> searchByName(String name) { return List.of(); }
            public PageResult<Product> findPage(PageQuery q) { return new PageResult<>(INVENTORY, 0, q.size(), INVENTORY.size()); }
            public List<Product> findAllById(Collection<Long> ids) { return List.of(); }
            public List<Product> findLowStock() { return List.of(); }
            public Product save(Product product) { return product; }
        };
    }

    @Test
    void informaLosTokensDelModeloYLosPasosDelServidorEnOrdenYSumandoElTotal() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("Teclado Logitech", 1.0, 180.0)), 180.0, "gemma4:e2b",
                new TokenUsage(812, 140)));

        assertEquals(new TokenUsage(812, 140), r.tokens());
        assertEquals(List.of("Modelo", "Verificar"), r.stages().stream().map(Stage::name).toList());
        long suma = r.stages().stream().mapToLong(Stage::ms).sum();
        assertTrue(Math.abs(suma - r.executionTimeMs()) <= 1, "los pasos suman el total: " + suma + " vs " + r.executionTimeMs());
    }

    @Test
    void unaBoletaQueCuadraSeMarcaComoCuadradaConSusProductosDelInventarioYSinAvisos() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("Teclado Logitech", 2.0, 180.0), line("Webcam HD", 3.0, 120.0)),
                720.0, "gemma4:e2b"));

        assertTrue(r.balanced());
        assertEquals(720.0, r.computedTotal());
        assertTrue(r.warnings().isEmpty(), r.warnings().toString());
        assertEquals(360.0, r.lines().get(0).lineTotal());
        assertEquals("Teclado Logitech", r.lines().get(0).match().productName());
        assertEquals(3, r.lines().get(1).match().productId());
    }

    // Caso real de la prueba: el modelo leyó "tecl. logitech 3u" con cantidad 1; el total leído (1230) era correcto.
    @Test
    void unaCantidadMalLeidaSeDelataPorqueLasLineasNoSumanElTotalDeLaBoleta() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("tecl. logitech 3u", 1.0, 180.0), line("webcam HD", 2.0, 120.0),
                line("mouse mx master", 1.0, 450.0)), 1230.0, "gemma4:e2b"));

        assertFalse(r.balanced());
        assertEquals(870.0, r.computedTotal());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("suman 870") && w.contains("dice 1230") && w.contains("diferencia 360")),
                r.warnings().toString());
        assertEquals("Teclado Logitech", r.lines().get(0).match().productName(), "'tecl.' es prefijo de 'teclado'");
    }

    @Test
    void unTotalConImpuestosNoCuadraConLasLineasPeroElAvisoDiceQueEsoPuedeSerNormal() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("Mouse Logitech", 2.0, 60.0)), 141.6, "gemma4:e2b"));

        assertFalse(r.balanced());
        assertTrue(r.warnings().get(0).contains("IGV, descuento o envío"), r.warnings().toString());
    }

    @Test
    void elMargenDeUnCentavoAbsorbeElRedondeoPeroUnaDiferenciaMayorNo() {
        assertTrue(read(new ReceiptExtraction(List.of(line("Webcam HD", 3.0, 33.33)), 100.0, "m")).balanced(), "99.99 frente a 100.00");
        assertFalse(read(new ReceiptExtraction(List.of(line("Webcam HD", 3.0, 33.33)), 100.05, "m")).balanced());
    }

    @Test
    void unProductoQueNoEstaEnElInventarioSeAvisaYQuedaSinCoincidencia() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("Cargador Samsung", 1.0, 50.0)), 50.0, "m"));

        assertNull(r.lines().get(0).match());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("«Cargador Samsung» no coincide con ningún producto")), r.warnings().toString());
    }

    @Test
    void unaDescripcionIncompletaNoSeAsociaAUnProductoPorUnaPalabraSuelta() {
        // "mouse" solo encajaría con cuatro productos; "logitech" con dos: ninguna palabra sola identifica un producto
        assertNull(read(new ReceiptExtraction(List.of(line("mouse", 1.0, 10.0)), 10.0, "m")).lines().get(0).match());
        assertNull(read(new ReceiptExtraction(List.of(line("logitech", 1.0, 10.0)), 10.0, "m")).lines().get(0).match());
    }

    @Test
    void conVariosCandidatosGanaElDeNombreMasLargoYSiEmpatanEsAmbiguoYNoSeElige() {
        // "Mouse Logitech" (2 palabras) y "Mouse MX Master" (3): la descripción cubre solo el primero
        assertEquals("Mouse Logitech", read(new ReceiptExtraction(List.of(line("mouse logitech grande", 1.0, 10.0)), 10.0, "m"))
                .lines().get(0).match().productName());

        // "Mouse Gamer" y "Mouse Pro" tienen igual número de palabras y la descripción cubre ambos
        ReceiptResult ambiguo = read(new ReceiptExtraction(List.of(line("mouse gamer pro", 1.0, 10.0)), 10.0, "m"));
        assertNull(ambiguo.lines().get(0).match());
        assertTrue(ambiguo.warnings().stream().anyMatch(w -> w.contains("más de un producto")), ambiguo.warnings().toString());
    }

    // Caso real: el modelo devolvió dos veces "Mouse Logitech 10 x 60" en una boleta de una sola línea (suma 1200, total 600).
    @Test
    void unaLineaRepetidaSeAvisaConSuNombreYLaSumaLaDelata() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("Mouse Logitech", 10.0, 60.0), line("mouse  logitech", 10.0, 60.0)),
                600.0, "m"));

        assertFalse(r.balanced());
        assertEquals(1, r.warnings().stream().filter(w -> w.contains("más de una vez")).count(), "un aviso por línea repetida, no uno por copia");
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("suman 1200") && w.contains("dice 600")), r.warnings().toString());
    }

    @Test
    void dosLineasDelMismoProductoConPrecioOCantidadDistintosNoSeTomanPorRepetidas() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("Webcam HD", 1.0, 120.0), line("Webcam HD", 2.0, 120.0)), 360.0, "m"));

        assertTrue(r.balanced());
        assertTrue(r.warnings().isEmpty(), r.warnings().toString());
    }

    @Test
    void laCoincidenciaIgnoraAcentosMayusculasYPuntuacion() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("  CAMARA,  ip. ", 1.0, 10.0), line("WEBCAM - hd", 1.0, 10.0)), 20.0, "m"));

        assertEquals("Cámara IP", r.lines().get(0).match().productName(), "sin acento y en mayúsculas encaja con 'Cámara IP'");
        assertEquals("Webcam HD", r.lines().get(1).match().productName());
    }

    @Test
    void sinCantidadOSinPrecioDelModeloSeAvisaEnLugarDeInventarUnNumero() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("Webcam HD", null, 120.0), line("Mouse Logitech", 2.0, null)),
                null, "m"));

        assertEquals(0.0, r.computedTotal());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("«Webcam HD»: el modelo no informó la cantidad")), r.warnings().toString());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("«Mouse Logitech»: el modelo no informó el precio")), r.warnings().toString());
    }

    @Test
    void cantidadesOPreciosNoPositivosSeAvisan() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("Webcam HD", -1.0, 120.0)), -120.0, "m"));

        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("no positivos")), r.warnings().toString());
    }

    @Test
    void sinTotalDeclaradoNoSePuedeAfirmarQueCuadraYSinProductosSeDiceQueNoSeEncontroNada() {
        ReceiptResult sinTotal = read(new ReceiptExtraction(List.of(line("Webcam HD", 1.0, 120.0)), null, "m"));
        assertFalse(sinTotal.balanced());
        assertTrue(sinTotal.warnings().stream().anyMatch(w -> w.contains("no encontró el total")), sinTotal.warnings().toString());

        ReceiptResult vacia = read(new ReceiptExtraction(List.of(), 0.0, "m"));
        assertTrue(vacia.lines().isEmpty());
        assertEquals(List.of("No se encontró ningún producto en el texto."), vacia.warnings());
    }

    @Test
    void elTextoVacioSeRechazaAntesDeTocarAlModelo() {
        ReadReceiptUseCaseImpl useCase = new ReadReceiptUseCaseImpl((t, o) -> { extractCalls.add(t); return null; }, inventory(), POLICY, GATE);

        assertThrows(InvalidReceiptException.class, () -> useCase.read("   ", AgentOptions.defaults()));
        assertThrows(InvalidReceiptException.class, () -> useCase.read(null, AgentOptions.defaults()));
        assertTrue(extractCalls.isEmpty());
    }

    @Test
    void unModeloNoPermitidoSeRechazaAntesDeTocarAlModelo() {
        ReadReceiptUseCaseImpl useCase = new ReadReceiptUseCaseImpl((t, o) -> { extractCalls.add(t); return null; }, inventory(), POLICY, GATE);

        assertThrows(ModelNotAllowedException.class, () -> useCase.read("texto", new AgentOptions("gemma4:31b", false)));
        assertTrue(extractCalls.isEmpty());
    }

    @Test
    void elResultadoLlevaElModeloQueRealmenteLeyoYElTotalDeclarado() {
        ReceiptResult r = read(new ReceiptExtraction(List.of(line("Webcam HD", 1.0, 120.0)), 120.0, "gemma4:e2b"));

        assertEquals("gemma4:e2b", r.model());
        assertEquals(120.0, r.declaredTotal());
        assertEquals(List.of("texto de la boleta"), extractCalls);
    }
}
