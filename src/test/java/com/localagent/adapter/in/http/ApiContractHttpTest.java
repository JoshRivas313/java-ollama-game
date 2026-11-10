package com.localagent.adapter.in.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.mockito.ArgumentCaptor;
import com.localagent.common.service.PageResult;
import com.localagent.common.service.PageQuery;
import com.localagent.config.JsonConfig;
import com.localagent.restock.service.RestockOrderResult;
import com.localagent.agent.service.AskAgentUseCase;
import com.localagent.restock.service.CreateRestockOrderUseCase;
import com.localagent.agent.service.EvaluateAgentUseCase;
import com.localagent.inventory.service.GetLowStockProductsUseCase;
import com.localagent.inventory.service.GetProductUseCase;
import com.localagent.restock.service.GetRestockOrdersUseCase;
import com.localagent.sales.service.GetSalesSummaryUseCase;
import com.localagent.inventory.model.ProductNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato de la API: cada error sale con {success:false, error, message}, con un código estable y sin exponer
 * detalles internos. Los casos salen del QA manual (500 con listas nulas, 415 con formato de Spring, números
 * convertidos en silencio).
 */
@WebMvcTest
@Import(JsonConfig.class)
class ApiContractHttpTest {

    @Autowired MockMvc mvc;
    @MockitoBean AskAgentUseCase askAgent;
    @MockitoBean com.localagent.common.service.CostEstimator costEstimator;
    @MockitoBean EvaluateAgentUseCase evaluateAgent;
    @MockitoBean com.localagent.image.service.CreateImageUseCase createImage;
    @MockitoBean com.localagent.image.service.ImageJobUseCase imageJobs;
    @MockitoBean com.localagent.image.service.RemoveBackgroundUseCase removeBackground;
    @MockitoBean com.localagent.voice.service.TranscribeAudioUseCase transcribeAudio;
    @MockitoBean com.localagent.receipt.service.ReadReceiptUseCase readReceipt;
    @MockitoBean GetProductUseCase getProduct;
    @MockitoBean GetLowStockProductsUseCase getLowStock;
    @MockitoBean GetSalesSummaryUseCase getSalesSummary;
    @MockitoBean CreateRestockOrderUseCase createRestock;
    @MockitoBean GetRestockOrdersUseCase getRestockOrders;

    private ResultActions postJson(String path, String json) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void elRecorteDevuelveUnPngYElModeloEspecializado() throws Exception {
        when(removeBackground.remove(any())).thenReturn(new com.localagent.image.service.RemovedBackground(new byte[]{1, 2}, 1200));
        mvc.perform(post("/api/images/remove-background").contentType("image/png").content(new byte[]{1}))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pngBase64").value("AQI="))
                .andExpect(jsonPath("$.model").value("u2netp · CPU local"))
                .andExpect(jsonPath("$.executionTimeMs").value(1200));
    }

    @Test
    void elRecorteInformaModeloSinPrepararYRechazaFormatosNoAdmitidos() throws Exception {
        when(removeBackground.remove(any())).thenThrow(new com.localagent.common.service.ModelUnavailableException("Prepara el recorte local.", null));
        assertError(mvc.perform(post("/api/images/remove-background").contentType("image/jpeg").content(new byte[]{1})), 503, "MODEL_UNAVAILABLE");
        assertError(mvc.perform(post("/api/images/remove-background").contentType("image/svg+xml").content("<svg/>")), 415, "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void elEstiloSeEnviaAlCasoDeUsoYUnEstiloDesconocidoSeRechaza() throws Exception {
        when(imageJobs.start(any(), any(), any())).thenReturn("icon-job");
        postJson("/api/images/jobs", "{\"prompt\":\"una laptop\",\"style\":\"ICON\"}")
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.id").value("icon-job"));
        org.mockito.Mockito.verify(imageJobs).start(org.mockito.ArgumentMatchers.eq("una laptop"), any(),
                org.mockito.ArgumentMatchers.eq(com.localagent.image.service.ImageStyle.ICON));
        assertError(postJson("/api/images/jobs", "{\"prompt\":\"una laptop\",\"style\":\"UNKNOWN\"}"), 400, "MALFORMED_REQUEST");
    }

    private static ResultActions assertError(ResultActions r, int status, String code) throws Exception {
        return r.andExpect(status().is(status))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value(code))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    // ---------- entrada estricta ----------

    @Test
    void unItemNuloEnLaListaEsUn400YNoUn500() throws Exception {
        assertError(postJson("/api/restock-orders", "{\"items\":[null]}"), 400, "VALIDATION_ERROR");
    }

    @Test
    void unaCantidadDecimalSeRechazaEnLugarDeTruncarla() throws Exception {
        assertError(postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":2.5}]}"),
                400, "MALFORMED_REQUEST");
    }

    @Test
    void unaCantidadComoTextoSeRechaza() throws Exception {
        assertError(postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":\"abc\"}]}"),
                400, "MALFORMED_REQUEST");
        assertError(postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":\"5\"}]}"),
                400, "MALFORMED_REQUEST");
    }

    @Test
    void unaCantidadFueraDeRangoDeEnteroSeRechaza() throws Exception {
        assertError(postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":2147483648}]}"),
                400, "MALFORMED_REQUEST");
    }

    @Test
    void unMensajeNumericoNoSeEnviaAlModelo() throws Exception {
        assertError(postJson("/api/agent/query", "{\"message\":123}"), 400, "MALFORMED_REQUEST");
    }

    @Test
    void validacionesDeCampos() throws Exception {
        assertError(postJson("/api/restock-orders", "{\"items\":[]}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/restock-orders", "{}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/restock-orders", "{\"items\":[{\"productId\":0,\"quantity\":1}]}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":0}]}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/agent/query", "{\"message\":\"   \"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/agent/query", "{\"message\":\"" + "a".repeat(2001) + "\"}"), 400, "VALIDATION_ERROR");
    }

    // ---------- errores de validación legibles por máquina (details) ----------

    @Test
    void laValidacionDelCuerpoListaCadaCampoInvalidoEnDetails() throws Exception {
        assertError(postJson("/api/restock-orders", "{\"items\":[{\"productId\":0,\"quantity\":0}]}"), 400, "VALIDATION_ERROR")
                .andExpect(jsonPath("$.details.length()").value(2))
                .andExpect(jsonPath("$.details[?(@.field=='items[0].productId')].message").value("productId debe ser mayor a 0"))
                .andExpect(jsonPath("$.details[?(@.field=='items[0].quantity')].message").value("quantity debe ser mayor a 0"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("items[0].quantity")));
    }

    @Test
    void elIdDeRutaDebeSerPositivo() throws Exception {
        for (String id : List.of("0", "-5")) {
            assertError(mvc.perform(get("/api/products/" + id)), 400, "VALIDATION_ERROR")
                    .andExpect(jsonPath("$.details[0].field").value("id"));
        }
    }

    @Test
    void unErrorSinCamposNoTrataDetailsEnLaRespuesta() throws Exception {
        assertError(mvc.perform(get("/api/nada")), 404, "NOT_FOUND")
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    // ---------- límites de /evaluate y del modelo (cada caso y modelo es una corrida de 10 a 60 s) ----------

    @Test
    void evaluateAcotaElNumeroDeModelosYDeCasos() throws Exception {
        assertError(postJson("/api/agent/evaluate", "{\"models\":[\"a\",\"b\",\"c\",\"d\"]}"), 400, "VALIDATION_ERROR");

        String caso = "{\"name\":\"n\",\"prompt\":\"p\",\"expectedTools\":[]}";
        String veintiuno = String.join(",", java.util.Collections.nCopies(21, caso));
        assertError(postJson("/api/agent/evaluate", "{\"cases\":[" + veintiuno + "]}"), 400, "VALIDATION_ERROR");
    }

    @Test
    void evaluateValidaCadaCaso() throws Exception {
        assertError(postJson("/api/agent/evaluate", "{\"cases\":[{\"name\":\"n\",\"prompt\":\"  \",\"expectedTools\":[]}]}"),
                400, "VALIDATION_ERROR");
        assertError(postJson("/api/agent/evaluate", "{\"cases\":[{\"name\":\"n\",\"prompt\":\"" + "a".repeat(2001) + "\",\"expectedTools\":[]}]}"),
                400, "VALIDATION_ERROR");
        assertError(postJson("/api/agent/evaluate", "{\"cases\":[{\"name\":\"n\",\"prompt\":\"p\"}]}"),
                400, "VALIDATION_ERROR");   // expectedTools obligatorio: null no significa "ninguna"
        assertError(postJson("/api/agent/evaluate", "{\"cases\":[null]}"), 400, "VALIDATION_ERROR");
    }

    @Test
    void elNombreDelModeloTieneUnFormatoYUnaLongitudAcotados() throws Exception {
        assertError(postJson("/api/agent/query", "{\"message\":\"hola\",\"model\":\"../../etc/passwd x\"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/agent/query", "{\"message\":\"hola\",\"model\":\"" + "a".repeat(65) + "\"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/agent/evaluate", "{\"models\":[\"gemma4 e4b\"]}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/agent/evaluate", "{\"models\":[\" \"]}"), 400, "VALIDATION_ERROR");
    }

    @Test
    void lasRepeticionesDeLaEvaluacionVanDe1A5() throws Exception {
        assertError(postJson("/api/agent/evaluate", "{\"runs\":0}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/agent/evaluate", "{\"runs\":6}"), 400, "VALIDATION_ERROR");
    }

    @Test
    void unRequestDeEvaluacionVacioOConValoresValidosSeAcepta() throws Exception {
        when(evaluateAgent.evaluate(any(), any(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(new com.localagent.agent.service.EvaluationReport(List.of(), java.util.Map.of()));
        postJson("/api/agent/evaluate", "{}").andExpect(status().isOk());
        postJson("/api/agent/evaluate", "{\"models\":[\"gemma4:e2b\",\"gemma4:e4b\"],\"cases\":[{\"name\":\"n\",\"prompt\":\"p\",\"expectedTools\":[]}]}")
                .andExpect(status().isOk());
    }

    @Test
    void unModeloNoPermitidoEsUn422ConSuCodigoYLaListaDeLosPermitidos() throws Exception {
        when(askAgent.ask(any(), any())).thenThrow(
                new com.localagent.common.service.ModelNotAllowedException("gemma4:31b", java.util.Set.of("gemma4:e4b")));
        assertError(postJson("/api/agent/query", "{\"message\":\"hola\",\"model\":\"gemma4:31b\"}"), 422, "MODEL_NOT_ALLOWED")
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("gemma4:e4b")));
    }

    @Test
    void todaReglaDeNegocioIncumplidaEsUn422ConElMismoCodigo() throws Exception {
        String body = "{\"items\":[{\"productId\":2,\"quantity\":1}]}";
        for (RuntimeException e : List.of(
                new com.localagent.restock.model.InvalidQuantityException("cantidad inválida"),
                new com.localagent.inventory.model.InvalidStockException("stock inválido"),
                new com.localagent.restock.model.RestockOrderException("demasiados productos"),
                new com.localagent.restock.model.RestockNotNeededException("ya alcanza el objetivo"))) {
            org.mockito.Mockito.doThrow(e).when(createRestock).create(anyList());   // doThrow: el mock ya lanza de la vuelta anterior
            assertError(postJson("/api/restock-orders", body), 422, "BUSINESS_RULE_VIOLATION")
                    .andExpect(jsonPath("$.message").value(e.getMessage()));
        }
    }

    @Test
    void unFalloDelAgenteNoFiltraElTextoInternoDelProveedor() throws Exception {
        when(askAgent.ask(any(), any())).thenThrow(new com.localagent.agent.service.AgentExecutionException(
                "Error al ejecutar el modelo", new IllegalStateException("HTTP 500 - {\"error\":\"clave interna abc123\"}")));
        assertError(postJson("/api/agent/query", "{\"message\":\"hola\"}"), 500, "AGENT_EXECUTION_ERROR")
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("abc123"))))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("registro")));
    }

    // ---------- paginación: el tamaño tiene tope y la respuesta un contrato fijo ----------

    @Test
    void elListadoDeProductosUsaLaPaginaPorDefectoYAcotaElTamanio() throws Exception {
        when(getProduct.getPage(any())).thenReturn(new PageResult<>(List.of(), 0, 20, 0));
        ArgumentCaptor<PageQuery> query = ArgumentCaptor.forClass(PageQuery.class);

        mvc.perform(get("/api/products")).andExpect(status().isOk());
        mvc.perform(get("/api/products").param("page", "2").param("size", "5")).andExpect(status().isOk());
        mvc.perform(get("/api/products").param("size", "100000")).andExpect(status().isOk());

        org.mockito.Mockito.verify(getProduct, org.mockito.Mockito.times(3)).getPage(query.capture());
        assertEquals(new PageQuery(0, 20), query.getAllValues().get(0));      // por defecto
        assertEquals(new PageQuery(2, 5), query.getAllValues().get(1));
        assertEquals(new PageQuery(0, 100), query.getAllValues().get(2));     // 100000 se recorta al máximo
    }

    @Test
    void elListadoDeOrdenesDevuelveElContratoDePaginacion() throws Exception {
        when(getRestockOrders.getPage(any())).thenReturn(new PageResult<>(List.of(new RestockOrderResult(12L, "CREATED",
                LocalDateTime.parse("2026-10-06T10:30:00"), List.of(new RestockOrderResult.Item(2, "Teclado", 3, 17)))), 1, 10, 25));
        mvc.perform(get("/api/restock-orders").param("page", "1").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(12))
                .andExpect(jsonPath("$.content[0].items[0].quantity").value(17))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(25))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.last").value(false));
    }

    @Test
    void unModeloOcupadoEsUn429ConRetryAfterYSuCodigo() throws Exception {
        when(askAgent.ask(any(), any())).thenThrow(new com.localagent.common.service.ModelBusyException());
        assertError(postJson("/api/agent/query", "{\"message\":\"hola\"}"), 429, "MODEL_BUSY")
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Retry-After", "5"));
    }

    // ---------- protocolo ----------

    @Test
    void jsonRotoYCuerpoVacio() throws Exception {
        assertError(postJson("/api/restock-orders", "{\"items\": ["), 400, "MALFORMED_REQUEST");
        assertError(postJson("/api/restock-orders", ""), 400, "MALFORMED_REQUEST");
    }

    @Test
    void tipoDeContenidoIncorrectoSaleConFormatoUniforme() throws Exception {
        assertError(mvc.perform(post("/api/restock-orders").contentType(MediaType.TEXT_PLAIN).content("{}")),
                415, "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void metodoNoPermitidoYRutaInexistente() throws Exception {
        assertError(mvc.perform(delete("/api/restock-orders")), 405, "METHOD_NOT_ALLOWED");
        assertError(mvc.perform(get("/api/agent/query")), 405, "METHOD_NOT_ALLOWED");
        assertError(mvc.perform(get("/api/nada")), 404, "NOT_FOUND");
    }

    @Test
    void parametrosDeFechaYDeRuta() throws Exception {
        assertError(mvc.perform(get("/api/sales/summary")), 400, "MISSING_PARAMETER");
        assertError(mvc.perform(get("/api/sales/summary").param("date", "ayer")), 400, "INVALID_PARAMETER");
        assertError(mvc.perform(get("/api/products/abc")), 400, "INVALID_PARAMETER");
    }

    // ---------- negocio y fallos internos ----------

    @Test
    void productoInexistenteEsUn404ConSuCodigo() throws Exception {
        when(getProduct.byId(anyLong())).thenThrow(ProductNotFoundException.withId(99));
        assertError(mvc.perform(get("/api/products/99")), 404, "PRODUCT_NOT_FOUND")
                .andExpect(jsonPath("$.message").value("No existe un producto con id 99"));
    }

    @Test
    void unaExcepcionInesperadaNoFiltraDetallesInternos() throws Exception {
        when(createRestock.create(anyList())).thenThrow(new IllegalStateException("clave interna: abc123"));
        assertError(postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":1}]}"),
                500, "INTERNAL_ERROR")
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("abc123"))));
    }

    @Test
    void crearUnaOrdenValidaDevuelve201() throws Exception {
        when(createRestock.create(anyList())).thenReturn(new RestockOrderResult(12L, "CREATED",
                LocalDateTime.parse("2026-10-06T10:30:00"),
                List.of(new RestockOrderResult.Item(2, "Teclado Logitech", 3, 17))));
        postJson("/api/restock-orders", "{\"items\":[{\"productId\":2,\"quantity\":17}]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.items[0].quantity").value(17));
    }

    @Test
    void laRespuestaDelAgenteIncluyeCuandoTerminoCadaHerramienta() throws Exception {
        when(askAgent.ask(any(), any())).thenReturn(new com.localagent.agent.service.AgentResult("ok",
                com.localagent.agent.service.AgentIntent.ACTION, "m", null, java.util.List.of("getLowStockProducts"), 900,
                java.util.Map.of(), java.util.List.of(),
                java.util.List.of(new com.localagent.agent.service.AgentTrace.ToolCall("getLowStockProducts", 420, false)),
                new com.localagent.common.service.TokenUsage(812, 47)));

        postJson("/api/agent/query", "{\"message\":\"hola\"}").andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.toolCalls[0].tool").value("getLowStockProducts"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.toolCalls[0].atMs").value(420))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.toolCalls[0].failed").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.tokens.prompt").value(812))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.tokens.completion").value(47))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.tokens.total").value(859));
    }

    @Test
    void sinTokensDelModeloLaRespuestaLlevaNullEnLugarDeCero() throws Exception {
        when(askAgent.ask(any(), any())).thenReturn(new com.localagent.agent.service.AgentResult("ok",
                com.localagent.agent.service.AgentIntent.QUERY, "m", null, java.util.List.of(), 10, java.util.Map.of(), java.util.List.of()));

        postJson("/api/agent/query", "{\"message\":\"hola\"}").andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.tokens").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void conTarifasConfiguradasLaRespuestaTraeElCostoMarcadoComoEstimado() throws Exception {
        when(askAgent.ask(any(), any())).thenReturn(new com.localagent.agent.service.AgentResult("ok",
                com.localagent.agent.service.AgentIntent.QUERY, "m", null, java.util.List.of(), 4000, java.util.Map.of(),
                java.util.List.of(), java.util.List.of(), new com.localagent.common.service.TokenUsage(1000, 50)));
        when(costEstimator.estimate(any(), org.mockito.ArgumentMatchers.anyLong())).thenReturn(java.util.Optional.of(
                new com.localagent.common.service.CostEstimate("USD", 0.00002, 0.0075)));

        postJson("/api/agent/query", "{\"message\":\"hola\"}").andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.cost.currency").value("USD"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.cost.local").value(0.00002))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.cost.cloud").value(0.0075))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.cost.estimated").value(true));
    }

    @Test
    void sinTarifasLaRespuestaNoTraeCosto() throws Exception {
        when(askAgent.ask(any(), any())).thenReturn(new com.localagent.agent.service.AgentResult("ok",
                com.localagent.agent.service.AgentIntent.QUERY, "m", null, java.util.List.of(), 10, java.util.Map.of(), java.util.List.of()));

        postJson("/api/agent/query", "{\"message\":\"hola\"}").andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.cost").value(org.hamcrest.Matchers.nullValue()));
    }

    // ---------- POST /api/receipts/read ----------

    @Test
    void leerUnaBoletaDevuelveLineasTotalesAvisosYElProductoDelInventario() throws Exception {
        when(readReceipt.read(any(), any())).thenReturn(new com.localagent.receipt.service.ReceiptResult(
                java.util.List.of(new com.localagent.receipt.service.ReceiptResult.Line("tecl. logitech 3u", 1.0, 180.0, 180.0,
                                new com.localagent.receipt.service.ReceiptResult.Match(2, "Teclado Logitech")),
                        new com.localagent.receipt.service.ReceiptResult.Line("Cargador", 1.0, 50.0, 50.0, null)),
                1230.0, 230.0, false, java.util.List.of("Las líneas suman 230 pero la boleta dice 1230"), "gemma4:e2b", 9500,
                new com.localagent.common.service.TokenUsage(812, 140),
                java.util.List.of(new com.localagent.agent.service.Stage("Modelo", 9300), new com.localagent.agent.service.Stage("Verificar", 200))));

        postJson("/api/receipts/read", "{\"text\":\"tecl. logitech 3u 180.00\"}").andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.lines[0].match.productName").value("Teclado Logitech"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.lines[0].match.productId").value(2))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.lines[1].match").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.declaredTotal").value(1230.0))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.computedTotal").value(230.0))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.balanced").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.warnings[0]").value(org.hamcrest.Matchers.containsString("suman 230")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.model").value("gemma4:e2b"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.tokens.prompt").value(812))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.tokens.completion").value(140))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.tokens.total").value(952))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.stages[0].name").value("Modelo"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.stages[1].ms").value(200))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.cost").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void laBoletaSeValidaAntesDeLlegarAlModeloVaciaDemasiadoLargaOConModeloInvalido() throws Exception {
        assertError(postJson("/api/receipts/read", "{\"text\":\"   \"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/receipts/read", "{}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/receipts/read", "{\"text\":\"" + "a".repeat(4001) + "\"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/receipts/read", "{\"text\":\"x\",\"model\":\"../../etc x\"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/receipts/read", "{\"text\":123}"), 400, "MALFORMED_REQUEST");
        org.mockito.Mockito.verifyNoInteractions(readReceipt);
    }

    @Test
    void elTextoMaximoDeLaBoletaSeAcepta() throws Exception {
        when(readReceipt.read(any(), any())).thenReturn(new com.localagent.receipt.service.ReceiptResult(
                java.util.List.of(), null, 0, false, java.util.List.of("No se encontró ningún producto en el texto."), "m", 1, null, java.util.List.of()));

        postJson("/api/receipts/read", "{\"text\":\"" + "a".repeat(4000) + "\"}").andExpect(status().isOk());
    }

    @Test
    void erroresDeLaLecturaDeBoletasUsanElContratoComun() throws Exception {
        org.mockito.Mockito.doThrow(new com.localagent.receipt.model.InvalidReceiptException("La boleta no tiene texto que leer.")).when(readReceipt).read(any(), any());
        assertError(postJson("/api/receipts/read", "{\"text\":\"x\"}"), 422, "BUSINESS_RULE_VIOLATION");

        org.mockito.Mockito.doThrow(new com.localagent.common.service.ModelUnavailableException("Ollama apagado", null)).when(readReceipt).read(any(), any());
        assertError(postJson("/api/receipts/read", "{\"text\":\"x\"}"), 503, "MODEL_UNAVAILABLE");

        org.mockito.Mockito.doThrow(new com.localagent.common.service.ModelBusyException()).when(readReceipt).read(any(), any());
        assertError(postJson("/api/receipts/read", "{\"text\":\"x\"}"), 429, "MODEL_BUSY");

        org.mockito.Mockito.doThrow(new com.localagent.agent.service.AgentExecutionException("Error al ejecutar el modelo 'm'", null)).when(readReceipt).read(any(), any());
        assertError(postJson("/api/receipts/read", "{\"text\":\"x\"}"), 500, "AGENT_EXECUTION_ERROR");
    }

    // ---------- POST /api/voice/transcribe ----------

    private org.springframework.test.web.servlet.ResultActions postAudio(byte[] body, String query) throws Exception {
        return mvc.perform(post("/api/voice/transcribe" + query).contentType("audio/wav").content(body));
    }

    @Test
    void transcribirUnAudioDevuelveElTextoElModeloYElTiempo() throws Exception {
        when(transcribeAudio.transcribe(any(), any())).thenReturn(new com.localagent.voice.service.Transcription(
                "cuántas unidades quedan del teclado", "gemma4:e2b", 4300));

        postAudio(new byte[]{1, 2, 3}, "?model=gemma4:e2b").andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.text").value("cuántas unidades quedan del teclado"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.model").value("gemma4:e2b"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.executionTimeMs").value(4300));
    }

    @Test
    void elAudioYElModeloLleganAlCasoDeUsoTalComoSeEnviaron() throws Exception {
        when(transcribeAudio.transcribe(any(), any())).thenReturn(new com.localagent.voice.service.Transcription("x", "m", 1));
        ArgumentCaptor<byte[]> audio = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<com.localagent.agent.service.AgentOptions> options = ArgumentCaptor.forClass(com.localagent.agent.service.AgentOptions.class);

        postAudio(new byte[]{7, 8, 9}, "?model=gemma4:e2b").andExpect(status().isOk());

        org.mockito.Mockito.verify(transcribeAudio).transcribe(audio.capture(), options.capture());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new byte[]{7, 8, 9}, audio.getValue());
        assertEquals("gemma4:e2b", options.getValue().model());
        org.junit.jupiter.api.Assertions.assertFalse(options.getValue().thinking(), "transcribir no necesita razonar");
    }

    @Test
    void unAudioDeMasDeDosMegasSeRechazaConUn413SinLlegarAlCasoDeUso() throws Exception {
        assertError(postAudio(new byte[com.localagent.voice.service.TranscribeAudioUseCaseImpl.MAX_BYTES + 1], ""), 413, "PAYLOAD_TOO_LARGE");
        org.mockito.Mockito.verifyNoInteractions(transcribeAudio);
    }

    @Test
    void soloAceptaAudioWavYLoDiceConElCodigoDeTipoNoSoportado() throws Exception {
        assertError(mvc.perform(post("/api/voice/transcribe").contentType(MediaType.APPLICATION_JSON).content("{}")), 415, "UNSUPPORTED_MEDIA_TYPE");
        assertError(mvc.perform(post("/api/voice/transcribe").contentType("audio/mpeg").content(new byte[]{1})), 415, "UNSUPPORTED_MEDIA_TYPE");
        org.mockito.Mockito.verifyNoInteractions(transcribeAudio);
    }

    @Test
    void erroresDeLaTranscripcionUsanElContratoComun() throws Exception {
        org.mockito.Mockito.doThrow(new com.localagent.voice.model.InvalidAudioException("El audio debe ser un archivo WAV."))
                .when(transcribeAudio).transcribe(any(), any());
        assertError(postAudio(new byte[]{1}, ""), 422, "BUSINESS_RULE_VIOLATION");

        org.mockito.Mockito.doThrow(new com.localagent.common.service.ModelUnavailableException("Ollama apagado", null))
                .when(transcribeAudio).transcribe(any(), any());
        assertError(postAudio(new byte[]{1}, ""), 503, "MODEL_UNAVAILABLE");

        org.mockito.Mockito.doThrow(new com.localagent.common.service.ModelBusyException())
                .when(transcribeAudio).transcribe(any(), any());
        assertError(postAudio(new byte[]{1}, ""), 429, "MODEL_BUSY");

        org.mockito.Mockito.doThrow(new com.localagent.common.service.ModelNotAllowedException("gemma4:31b", java.util.Set.of("gemma4:e2b")))
                .when(transcribeAudio).transcribe(any(), any());
        assertError(postAudio(new byte[]{1}, "?model=gemma4:31b"), 422, "MODEL_NOT_ALLOWED");
    }

    @Test
    void elNombreDelModeloDeLaTranscripcionSeValidaComoEnLasDemasRutas() throws Exception {
        assertError(postAudio(new byte[]{1}, "?model=" + "a".repeat(65)), 400, "VALIDATION_ERROR");
        assertError(postAudio(new byte[]{1}, "?model=gemma4%20e2b"), 400, "VALIDATION_ERROR");
        org.mockito.Mockito.verifyNoInteractions(transcribeAudio);
    }

    // ---------- POST /api/images/create ----------

    @Test
    void crearUnaImagenDevuelveElSvgElModeloLasPiezasDescartadasYElTiempo() throws Exception {
        when(createImage.create(any(), any())).thenReturn(new com.localagent.image.service.CreatedImage(
                "<svg xmlns=\"http://www.w3.org/2000/svg\"><circle/></svg>", "gemma4:e2b", 2, 61000,
                new com.localagent.common.service.TokenUsage(150, 700),
                java.util.List.of(new com.localagent.agent.service.Stage("Modelo", 60900), new com.localagent.agent.service.Stage("Reconstruir SVG", 100))));

        postJson("/api/images/create", "{\"prompt\":\"un sol\",\"model\":\"gemma4:e2b\"}").andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.svg").value(org.hamcrest.Matchers.startsWith("<svg")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.model").value("gemma4:e2b"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.removed").value(2))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.executionTimeMs").value(61000))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.tokens.total").value(850))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.stages[0].name").value("Modelo"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.stages[1].name").value("Reconstruir SVG"));
    }

    @Test
    void laDescripcionYElModeloLleganAlCasoDeUsoTalComoSeEnviaron() throws Exception {
        when(createImage.create(any(), any())).thenReturn(new com.localagent.image.service.CreatedImage("<svg/>", "m", 0, 1, null, java.util.List.of()));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<com.localagent.agent.service.AgentOptions> options = ArgumentCaptor.forClass(com.localagent.agent.service.AgentOptions.class);

        postJson("/api/images/create", "{\"prompt\":\"un paisaje\",\"model\":\"gemma4:e2b\"}").andExpect(status().isOk());

        org.mockito.Mockito.verify(createImage).create(prompt.capture(), options.capture());
        assertEquals("un paisaje", prompt.getValue());
        assertEquals("gemma4:e2b", options.getValue().model());
        org.junit.jupiter.api.Assertions.assertFalse(options.getValue().thinking(), "dibujar no necesita razonar");
    }

    @Test
    void laPeticionDeImagenSeValidaAntesDeLlegarAlModelo() throws Exception {
        assertError(postJson("/api/images/create", "{\"prompt\":\"   \"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/images/create", "{}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/images/create", "{\"prompt\":\"" + "a".repeat(301) + "\"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/images/create", "{\"prompt\":\"x\",\"model\":\"a b\"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/images/create", "{\"prompt\":123}"), 400, "MALFORMED_REQUEST");
        org.mockito.Mockito.verifyNoInteractions(createImage);
    }

    @Test
    void laDescripcionMaximaSeAcepta() throws Exception {
        when(createImage.create(any(), any())).thenReturn(new com.localagent.image.service.CreatedImage("<svg/>", "m", 0, 1, null, java.util.List.of()));

        postJson("/api/images/create", "{\"prompt\":\"" + "a".repeat(300) + "\"}").andExpect(status().isOk());
    }

    @Test
    void erroresDeLaCreacionDeImagenesUsanElContratoComun() throws Exception {
        org.mockito.Mockito.doThrow(new com.localagent.image.model.InvalidImageException("El modelo no devolvió un dibujo SVG."))
                .when(createImage).create(any(), any());
        assertError(postJson("/api/images/create", "{\"prompt\":\"x\"}"), 422, "BUSINESS_RULE_VIOLATION");

        org.mockito.Mockito.doThrow(new com.localagent.common.service.ModelUnavailableException("Ollama apagado", null))
                .when(createImage).create(any(), any());
        assertError(postJson("/api/images/create", "{\"prompt\":\"x\"}"), 503, "MODEL_UNAVAILABLE");

        org.mockito.Mockito.doThrow(new com.localagent.common.service.ModelBusyException())
                .when(createImage).create(any(), any());
        assertError(postJson("/api/images/create", "{\"prompt\":\"x\"}"), 429, "MODEL_BUSY");

        org.mockito.Mockito.doThrow(new com.localagent.agent.service.AgentExecutionException("Error al ejecutar el modelo 'm'", null))
                .when(createImage).create(any(), any());
        assertError(postJson("/api/images/create", "{\"prompt\":\"x\"}"), 500, "AGENT_EXECUTION_ERROR");
    }

    // ---------- dibujos en segundo plano ----------

    @Test
    void empezarUnDibujoResponde202ConElIdSinEsperarAlModelo() throws Exception {
        when(imageJobs.start(any(), any())).thenReturn("abc-123");

        postJson("/api/images/jobs", "{\"prompt\":\"un sol\",\"model\":\"gemma4:e2b\"}").andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value("abc-123"))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.image").doesNotExist());
    }

    @Test
    void unDibujoTerminadoTraeLaImagenConSusTokensYPasos() throws Exception {
        when(imageJobs.find("abc")).thenReturn(java.util.Optional.of(new com.localagent.image.service.ImageJob("abc",
                com.localagent.image.service.ImageJob.Status.DONE, 54004, new com.localagent.image.service.CreatedImage(
                "<svg xmlns=\"http://www.w3.org/2000/svg\"/>", "gemma4:e2b", 0, 54004, new com.localagent.common.service.TokenUsage(150, 700),
                java.util.List.of(new com.localagent.agent.service.Stage("Modelo", 54000))), null)));

        mvc.perform(get("/api/images/jobs/abc")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.elapsedMs").value(54004))
                .andExpect(jsonPath("$.image.svg").value(org.hamcrest.Matchers.startsWith("<svg")))
                .andExpect(jsonPath("$.image.tokens.total").value(850))
                .andExpect(jsonPath("$.image.stages[0].name").value("Modelo"))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    void unDibujoFallidoTraeElMismoErrorDeSiempreConSuEstado() throws Exception {
        when(imageJobs.find("abc")).thenReturn(java.util.Optional.of(new com.localagent.image.service.ImageJob("abc",
                com.localagent.image.service.ImageJob.Status.FAILED, 10, null, new com.localagent.common.service.ModelBusyException())));

        mvc.perform(get("/api/images/jobs/abc")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.error.status").value(429))
                .andExpect(jsonPath("$.error.body.error").value("MODEL_BUSY"))
                .andExpect(jsonPath("$.image").doesNotExist());
    }

    @Test
    void unDibujoQueNoExisteEsUn404ConElFormatoComun() throws Exception {
        when(imageJobs.find("nada")).thenReturn(java.util.Optional.empty());

        assertError(mvc.perform(get("/api/images/jobs/nada")), 404, "NOT_FOUND");
    }

    @Test
    void cancelarUnDibujoEnCursoEsUn204YUnoQueNoExisteOYaTerminoEsUn404() throws Exception {
        when(imageJobs.cancel("en-curso")).thenReturn(true);
        when(imageJobs.cancel("viejo")).thenReturn(false);

        mvc.perform(delete("/api/images/jobs/en-curso")).andExpect(status().isNoContent());
        assertError(mvc.perform(delete("/api/images/jobs/viejo")), 404, "NOT_FOUND");
    }

    @Test
    void laDescripcionDeUnDibujoEnSegundoPlanSeValidaAntesDeEmpezar() throws Exception {
        assertError(postJson("/api/images/jobs", "{\"prompt\":\"   \"}"), 400, "VALIDATION_ERROR");
        assertError(postJson("/api/images/jobs", "{\"prompt\":\"" + "a".repeat(301) + "\"}"), 400, "VALIDATION_ERROR");
        org.mockito.Mockito.verifyNoInteractions(imageJobs);
    }
}
