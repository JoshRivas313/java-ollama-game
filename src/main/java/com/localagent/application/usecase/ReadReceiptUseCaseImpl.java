package com.localagent.application.usecase;

import com.localagent.application.config.ModelGate;
import com.localagent.application.config.ModelPolicy;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.PageQuery;
import com.localagent.application.dto.ReceiptExtraction;
import com.localagent.application.dto.ReceiptResult;
import com.localagent.application.dto.Stage;
import com.localagent.application.port.in.ReadReceiptUseCase;
import com.localagent.application.port.out.ProductPersistencePort;
import com.localagent.application.port.out.ReceiptExtractorPort;
import com.localagent.domain.exception.InvalidReceiptException;

import java.util.List;

/**
 * Lee una boleta con el modelo local y verifica lo leído. Usa el mismo turno único del modelo que las consultas del agente
 * (un modelo en una laptop atiende una cosa a la vez). Solo lee: nunca escribe en la base de datos.
 */
public class ReadReceiptUseCaseImpl implements ReadReceiptUseCase {

    /** Tamaño de página con el que se trae el inventario para buscar coincidencias (el máximo de la API). */
    private static final int INVENTORY_PAGE = 100;

    private final ReceiptExtractorPort extractor;
    private final ProductPersistencePort products;
    private final ModelPolicy modelPolicy;
    private final ModelGate gate;

    public ReadReceiptUseCaseImpl(ReceiptExtractorPort extractor, ProductPersistencePort products,
                                  ModelPolicy modelPolicy, ModelGate gate) {
        this.extractor = extractor;
        this.products = products;
        this.modelPolicy = modelPolicy;
        this.gate = gate;
    }

    @Override
    public ReceiptResult read(String text, AgentOptions options) {
        if (text == null || text.isBlank()) {
            throw new InvalidReceiptException("La boleta no tiene texto que leer.");
        }
        AgentOptions opts = options == null ? AgentOptions.defaults() : options;
        modelPolicy.ensureAllowed(opts.model());   // antes de tocar al modelo
        long start = System.nanoTime();
        ReceiptExtraction extraction = gate.run(() -> extractor.extract(text, opts));
        long modelEnd = System.nanoTime();
        ReceiptVerifier.Verified verified = ReceiptVerifier.verify(extraction,
                products.findPage(new PageQuery(0, INVENTORY_PAGE)).content());
        long end = System.nanoTime();
        return new ReceiptResult(verified.lines(), extraction.declaredTotal(), verified.computedTotal(), verified.balanced(),
                verified.warnings(), extraction.model(), millis(start, end), extraction.usage(),
                List.of(new Stage("Modelo", millis(start, modelEnd)), new Stage("Verificar", millis(modelEnd, end))));
    }

    private static long millis(long from, long to) {
        return (to - from) / 1_000_000;
    }
}
