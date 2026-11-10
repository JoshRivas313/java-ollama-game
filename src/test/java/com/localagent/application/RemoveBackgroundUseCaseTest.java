package com.localagent.application;

import com.localagent.application.config.ModelGate;
import com.localagent.application.usecase.RemoveBackgroundUseCaseImpl;
import com.localagent.domain.exception.InvalidImageException;
import org.junit.jupiter.api.Test;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

class RemoveBackgroundUseCaseTest {
    private static byte[] image(String format, int width, int height) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, bytes);
        return bytes.toByteArray();
    }

    @Test
    void aceptaPngYJpegYDevuelveElResultadoDelModelo() throws Exception {
        byte[] png = image("png", 2, 2);
        var service = new RemoveBackgroundUseCaseImpl(input -> png, new ModelGate(1, Duration.ZERO));
        assertArrayEquals(png, service.remove(png).png());
        assertArrayEquals(png, service.remove(image("jpeg", 2, 2)).png());
    }

    @Test
    void rechazaArchivosInvalidosAntesDeLlamarAlModelo() throws Exception {
        var service = new RemoveBackgroundUseCaseImpl(input -> { fail("No debe invocar el modelo"); return null; },
                new ModelGate(1, Duration.ZERO));
        assertThrows(InvalidImageException.class, () -> service.remove(null));
        assertThrows(InvalidImageException.class, () -> service.remove("<svg/>".getBytes()));
        assertThrows(InvalidImageException.class, () -> service.remove(image("gif", 2, 2)));
        assertThrows(InvalidImageException.class, () -> service.remove(new byte[RemoveBackgroundUseCaseImpl.MAX_BYTES + 1]));
        byte[] large = image("png", 4000, 3001);
        assertThrows(InvalidImageException.class, () -> service.remove(large));
    }

    @Test
    void respetaElTurnoCompartidoConGemma() throws Exception {
        var gate = new ModelGate(1, Duration.ZERO);
        var service = new RemoveBackgroundUseCaseImpl(input -> input, gate);
        byte[] png = image("png", 2, 2);
        gate.run(() -> {
            assertThrows(com.localagent.application.exception.ModelBusyException.class, () -> service.remove(png));
            return null;
        });
        assertArrayEquals(png, service.remove(png).png());
    }
}
