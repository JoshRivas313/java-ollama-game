package com.localagent;

import com.fasterxml.jackson.databind.JsonNode;
import com.localagent.inventory.tools.InventoryTools;
import com.localagent.restock.tools.RestockTools;
import com.localagent.agent.service.AgentIntent;
import com.localagent.agent.service.ModelReply;
import com.localagent.agent.service.AiModelPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * La aplicación entera, de punta a punta: contexto real de Spring, HTTP real, SQLite en memoria con los datos de
 * demostración y los casos de uso verdaderos. Solo el modelo (Ollama) se simula; sus herramientas SÍ se invocan, así
 * que se comprueba el cableado completo tool -> caso de uso -> persistencia -> traza -> respuesta.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.datasource.url=jdbc:sqlite::memory:", "agent.warmup.enabled=false"})
class FullApplicationTest {

    @Autowired TestRestTemplate http;
    @Autowired InventoryTools inventoryTools;
    @Autowired RestockTools restockTools;
    @Autowired com.localagent.restock.service.CreateRestockOrderUseCase createRestockOrder;
    @Autowired com.localagent.restock.service.GetRestockOrdersUseCase getRestockOrders;
    @Autowired com.localagent.agent.service.AskAgentUseCase askAgent;
    @MockitoBean AiModelPort model;

    private ResponseEntity<JsonNode> get(String path) {
        return http.getForEntity(path, JsonNode.class);
    }

    private ResponseEntity<JsonNode> postJson(String path, String json) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.postForEntity(path, new HttpEntity<>(json, headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> ask(String message) {
        return postJson("/api/agent/query", "{\"message\":\"" + message + "\"}");
    }

    // ---------- datos y configuración reales ----------

    @Test
    void losCasosDeUsoDeDatosCorrenEnTransaccionPeroLaConsultaAlModeloNo() {
        assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(createRestockOrder), "escritura: una transacción por llamada");
        assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(getRestockOrders), "lectura: solo lectura");
        // La llamada al modelo dura segundos o minutos: envolverla mantendría una conexión de la base ocupada todo ese tiempo.
        assertFalse(org.springframework.aop.support.AopUtils.isAopProxy(askAgent));
    }

    @Test
    void arrancaYSiembraLosDatosDeDemostracion() {
        JsonNode products = get("/api/products").getBody().get("content");
        assertEquals(7, products.size());
        assertEquals(3, get("/api/products/low-stock").getBody().get("products").size());
    }

    @Test
    void elResumenDeVentasDeHoyTraeLosDatosSembradosYLaMoneda() {
        JsonNode summary = get("/api/sales/summary?date=" + LocalDate.now()).getBody();
        assertEquals(5, summary.get("totalOrders").asInt());
        assertEquals("PEN", summary.get("currency").asText());
        assertEquals("Mouse Logitech", summary.get("bestSellingProduct").get("name").asText());
        assertEquals(34, summary.get("bestSellingProduct").get("unitsSold").asInt());
    }

    @Test
    void laConfiguracionDeLimitesYLaLecturaEstrictaDelJsonEstanActivas() {
        ResponseEntity<JsonNode> tooMany = postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":1001}]}");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, tooMany.getStatusCode());
        assertEquals("BUSINESS_RULE_VIOLATION", tooMany.getBody().get("error").asText());

        ResponseEntity<JsonNode> decimal = postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":2.5}]}");
        assertEquals("MALFORMED_REQUEST", decimal.getBody().get("error").asText());
        assertEquals("MALFORMED_REQUEST", postJson("/api/agent/query", "{\"message\":123}").getBody().get("error").asText());
    }

    @Test
    void losListadosVanPaginadosConUnTopeDeTamanio() {
        JsonNode page = get("/api/products?page=0&size=3").getBody();
        assertEquals(3, page.get("content").size());
        assertEquals(7, page.get("totalElements").asInt());
        assertEquals(3, page.get("totalPages").asInt());
        assertFalse(page.get("last").asBoolean());

        assertEquals(100, get("/api/products?size=100000").getBody().get("size").asInt());   // tope: max-page-size
        assertEquals(20, get("/api/restock-orders").getBody().get("size").asInt());           // tamaño por defecto
    }

    @Test
    void unaOrdenManualSeGuardaYAparece() {
        ResponseEntity<JsonNode> created = postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":17}]}");
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        long id = created.getBody().get("id").asLong();

        List<Long> ids = get("/api/restock-orders").getBody().get("content").findValuesAsText("id").stream().map(Long::valueOf).toList();
        assertTrue(ids.contains(id));
    }

    // Auditoría (OWASP A05): cabeceras de defensa en profundidad.
    @Test
    void lasRespuestasLlevanCabecerasDeSeguridad() {
        HttpHeaders page = http.getForEntity("/", String.class).getHeaders();
        assertEquals("nosniff", page.getFirst("X-Content-Type-Options"));
        assertEquals("DENY", page.getFirst("X-Frame-Options"));
        assertEquals("no-referrer", page.getFirst("Referrer-Policy"));
        String csp = page.getFirst("Content-Security-Policy");
        assertTrue(csp.contains("script-src 'self'") && csp.contains("frame-ancestors 'none'"), csp);
        assertFalse(csp.contains("unsafe-inline"), "la página no tiene scripts ni estilos incrustados");

        HttpHeaders api = get("/api/products").getHeaders();
        assertEquals("no-store", api.getFirst("Cache-Control"));
        assertEquals("nosniff", api.getFirst("X-Content-Type-Options"));
        assertEquals("no-store", get("/api/nada").getHeaders().getFirst("Cache-Control"), "también los errores");
    }

    @Test
    void swaggerUiQuedaFueraDeLaPoliticaCspPeroConservaLasDemasCabeceras() {
        HttpHeaders swagger = http.getForEntity("/v3/api-docs", String.class).getHeaders();
        assertNull(swagger.getFirst("Content-Security-Policy"));
        assertEquals("nosniff", swagger.getFirst("X-Content-Type-Options"));
    }

    // Hallazgos de accesibilidad y presentación del QA: sin h1, sin favicon (un 404 en cada carga) y sin descripción.
    @Test
    void laPaginaTieneUnH1UnFaviconYUnaDescripcion() {
        String html = http.getForEntity("/", String.class).getBody();
        assertEquals(1, java.util.regex.Pattern.compile("<h1[ >]").matcher(html).results().count(), "exactamente un h1");
        assertTrue(html.contains("rel=\"icon\""), "favicon incrustado: no genera una petición /favicon.ico que falle");
        assertTrue(html.contains("name=\"description\""));
        assertTrue(html.contains("lang=\"es\""));
    }

    @Test
    void laPaginaNoUsaScriptsNiEstilosIncrustadosPorqueLaPoliticaLosBloquearia() {
        String html = http.getForEntity("/", String.class).getBody();
        assertFalse(html.contains("<style"), "los estilos van en app.css");
        assertFalse(java.util.regex.Pattern.compile("<script(?![^>]*\\bsrc=)").matcher(html).find(), "los scripts van en app.js");
        assertFalse(java.util.regex.Pattern.compile("\\son[a-z]+\\s*=").matcher(html).find(), "sin manejadores onclick= en el HTML");
        assertFalse(html.contains(" style=\""), "sin atributos style");
    }

    @Test
    void lasRutasInexistentesYLaDocumentacionResponden() {
        ResponseEntity<JsonNode> missing = get("/api/nada");
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode());
        assertEquals("NOT_FOUND", missing.getBody().get("error").asText());

        assertTrue(get("/v3/api-docs").getBody().get("paths").has("/api/agent/query"));
        ResponseEntity<String> page = http.getForEntity("/", String.class);
        assertEquals(HttpStatus.OK, page.getStatusCode());
        assertTrue(page.getBody().contains("<title>"));
    }

    @Test
    void laListaDeModelosPermitidosDeLaConfiguracionRealSeAplica() {
        when(model.ask(any(), any())).thenReturn(new ModelReply("ok", null, "gemma4:e2b"));
        when(model.classifyWithUsage(any(), any(), any())).thenReturn(new com.localagent.agent.service.Classification(AgentIntent.OUT_OF_SCOPE, null));

        ResponseEntity<JsonNode> blocked = postJson("/api/agent/query", "{\"message\":\"hola\",\"model\":\"gemma4:31b\"}");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, blocked.getStatusCode());
        assertEquals("MODEL_NOT_ALLOWED", blocked.getBody().get("error").asText());
        verify(model, never()).ask(any(), any());

        assertEquals(HttpStatus.OK, postJson("/api/agent/query", "{\"message\":\"hola\",\"model\":\"gemma4:e2b\"}").getStatusCode());
    }

    // ---------- el agente, con el modelo simulado y las herramientas reales ----------

    @Test
    void sinHerramientasLaRespuestaDelModeloLlegaIntactaYSeClasifica() {
        when(model.ask(any(), any())).thenReturn(new ModelReply("¡Hola! ¿En qué te ayudo?", null, "gemma4:test"));
        when(model.classifyWithUsage(any(), any(), any())).thenReturn(new com.localagent.agent.service.Classification(AgentIntent.OUT_OF_SCOPE, null));

        JsonNode body = ask("hola").getBody();

        assertEquals("¡Hola! ¿En qué te ayudo?", body.get("message").asText());
        assertEquals("OUT_OF_SCOPE", body.get("intent").asText());
        assertEquals(0, body.get("toolsUsed").size());
        assertTrue(body.get("success").asBoolean());
    }

    @Test
    void unaToolDeLecturaDejaSusDatosRealesYLaIntencionSeDeduceSinClasificar() {
        when(model.ask(any(), any())).thenAnswer(call -> {
            inventoryTools.getLowStockProducts();   // el "modelo" invoca la herramienta real
            return new ModelReply("Hay 3 productos críticos.", null, "gemma4:test");
        });

        JsonNode body = ask("stock crítico").getBody();

        assertEquals("[\"getLowStockProducts\"]", body.get("toolsUsed").toString());
        assertEquals(3, body.get("data").get("getLowStockProducts").size());
        assertEquals("QUERY", body.get("intent").asText());
        verify(model, never()).classifyWithUsage(any(), any(), any());
    }

    @Test
    void unaToolDeEscrituraCreaLaOrdenConLasCantidadesCalculadasPorElServidor() {
        when(model.ask(any(), any())).thenAnswer(call -> {
            restockTools.createRestockOrder(List.of(new RestockTools.RestockItem(2, 20)));   // objetivo 20, stock 3
            return new ModelReply("Orden creada.", null, "gemma4:test");
        });

        JsonNode body = ask("repón el teclado hasta 20").getBody();

        assertEquals("ACTION", body.get("intent").asText());
        JsonNode order = body.get("data").get("createRestockOrder");
        assertEquals("CREATED", order.get("status").asText());
        assertEquals(17, order.get("items").get(0).get("requestedQuantity").asInt());   // 20 - 3, calculado en el servidor
        long id = order.get("id").asLong();
        assertTrue(get("/api/restock-orders").getBody().get("content").findValuesAsText("id").contains(String.valueOf(id)));
    }

    @Test
    void siElProductoYaAlcanzaElObjetivoNoSeCreaOrdenYElErrorLlegaAlUsuario() {
        int before = get("/api/restock-orders").getBody().get("content").size();
        when(model.ask(any(), any())).thenAnswer(call -> {
            restockTools.createRestockOrder(List.of(new RestockTools.RestockItem(2, 3)));   // stock 3, objetivo 3
            return new ModelReply("No hizo falta.", null, "gemma4:test");
        });

        JsonNode body = ask("repón el teclado hasta 3").getBody();

        assertFalse(body.get("success").asBoolean());
        assertTrue(body.get("errors").get(0).asText().contains("ya alcanzan el objetivo"), body.get("errors").toString());
        assertEquals("ACTION", body.get("intent").asText());
        assertFalse(body.get("data").has("createRestockOrder"));
        assertEquals(before, get("/api/restock-orders").getBody().get("content").size());
    }
}
