package com.localagent.image.service.impl;

import com.localagent.common.service.ModelGate;
import com.localagent.common.service.ModelPolicy;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.ModelReply;
import com.localagent.agent.model.Stage;
import com.localagent.image.model.InvalidImageException;

import java.util.List;
import com.localagent.image.dto.CreatedImage;
import com.localagent.image.model.ImageStyle;
import com.localagent.image.service.CreateImageUseCase;
import com.localagent.image.service.ImageDrawerPort;
import com.localagent.image.service.SvgSanitizer;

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
        return create(description, options, ImageStyle.ILLUSTRATION);
    }

    @Override
    public CreatedImage create(String description, AgentOptions options, ImageStyle style) {
        if (description == null || description.isBlank()) {
            throw new InvalidImageException("Describe qué quieres dibujar.");
        }
        if (description.length() > MAX_DESCRIPTION) {
            throw new InvalidImageException("La descripción es demasiado larga: el máximo son %d caracteres.".formatted(MAX_DESCRIPTION));
        }
        AgentOptions opts = options == null ? AgentOptions.defaults() : options;
        modelPolicy.ensureAllowed(opts.model());   // antes de tocar al modelo
        long start = System.nanoTime();
        ModelReply reply = gate.run(() -> drawer.draw(description.strip(), opts,
                style == null ? ImageStyle.ILLUSTRATION : style));
        long modelEnd = System.nanoTime();
        SvgSanitizer.Result safe = SvgSanitizer.sanitize(reply.text());
        long end = System.nanoTime();
        return new CreatedImage(safe.svg(), reply.model(), safe.removed(), millis(start, end), reply.usage(),
                List.of(new Stage("Modelo", millis(start, modelEnd)), new Stage("Reconstruir SVG", millis(modelEnd, end))));
    }

    private static long millis(long from, long to) {
        return (to - from) / 1_000_000;
    }
}
