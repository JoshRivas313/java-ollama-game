package com.localagent.application.usecase;

import com.localagent.application.config.ModelGate;
import com.localagent.application.dto.RemovedBackground;
import com.localagent.application.port.in.RemoveBackgroundUseCase;
import com.localagent.application.port.out.BackgroundRemovalPort;
import com.localagent.domain.exception.InvalidImageException;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Valida formato y dimensiones antes de ejecutar un modelo local. */
public class RemoveBackgroundUseCaseImpl implements RemoveBackgroundUseCase {
    public static final int MAX_BYTES = 6 * 1024 * 1024;
    public static final long MAX_PIXELS = 12_000_000;
    private final BackgroundRemovalPort remover;
    private final ModelGate gate;

    public RemoveBackgroundUseCaseImpl(BackgroundRemovalPort remover, ModelGate gate) {
        this.remover = remover;
        this.gate = gate;
    }

    @Override
    public RemovedBackground remove(byte[] image) {
        validate(image);
        return gate.run(() -> {
            long start = System.nanoTime();
            byte[] png = remover.remove(image);
            return new RemovedBackground(png, (System.nanoTime() - start) / 1_000_000);
        });
    }

    private static void validate(byte[] image) {
        if (image == null || image.length == 0 || image.length > MAX_BYTES)
            throw new InvalidImageException("Selecciona una foto PNG o JPEG de hasta 6 MB.");
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(image))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new InvalidImageException("El archivo no es una foto PNG o JPEG válida.");
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!format.equalsIgnoreCase("png") && !format.equalsIgnoreCase("jpeg"))
                    throw new InvalidImageException("Solo se admiten fotos PNG y JPEG.");
                reader.setInput(input);
                long width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width * height > MAX_PIXELS)
                    throw new InvalidImageException("La foto supera 12 megapíxeles. Reduce sus dimensiones antes de continuar.");
            } finally { reader.dispose(); }
        } catch (IOException | IllegalArgumentException e) {
            throw new InvalidImageException("No se pudo leer la foto. Selecciona un PNG o JPEG válido.");
        }
    }
}
