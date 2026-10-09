package com.localagent.application.usecase;

import com.localagent.application.config.ModelGate;
import com.localagent.application.config.ModelPolicy;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.CreatedImage;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.port.in.CreateImageUseCase;
import com.localagent.application.port.out.ImageDrawerPort;
import com.localagent.domain.exception.InvalidImageException;

/**
 * Crea un dibujo con el modelo local. Usa el mismo turno único del modelo que el agente (un modelo en una laptop atiende una
 * cosa a la vez; un dibujo tarda de uno a dos minutos en CPU) y NUNCA confía en lo que devuelve el modelo: todo pasa por
 * {@link SvgSanitizer} antes de salir.
 */
public class CreateImageUseCaseImpl implements CreateImageUseCase {

    public static final int MAX_DESCRIPTION = 300;

    private final ImageDrawerPort drawer;
    private final ModelPolicy modelPolicy;
    private final ModelGate gate;

    public CreateImageUseCaseImpl(ImageDrawerPort drawer, ModelPolicy modelPolicy, ModelGate gate) {
        this.drawer = drawer;
        this.modelPolicy = modelPolicy;
        this.gate = gate;
    }

    @Override
    public CreatedImage create(String description, AgentOptions options) {
        if (description == null || description.isBlank()) {
            throw new InvalidImageException("Describe qué quieres dibujar.");
        }
        if (description.length() > MAX_DESCRIPTION) {
            throw new InvalidImageException("La descripción es demasiado larga: el máximo son %d caracteres.".formatted(MAX_DESCRIPTION));
        }
        AgentOptions opts = options == null ? AgentOptions.defaults() : options;
        modelPolicy.ensureAllowed(opts.model());   // antes de tocar al modelo
        long start = System.nanoTime();
        ModelReply reply = gate.run(() -> drawer.draw(description.strip(), opts));
        SvgSanitizer.Result safe = SvgSanitizer.sanitize(reply.text());
        return new CreatedImage(safe.svg(), reply.model(), safe.removed(), (System.nanoTime() - start) / 1_000_000);
    }
}
