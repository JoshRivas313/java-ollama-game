package com.localagent.application;

import com.localagent.application.config.ModelGate;
import com.localagent.application.config.ModelPolicy;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.Transcription;
import com.localagent.application.exception.ModelBusyException;
import com.localagent.application.exception.ModelNotAllowedException;
import com.localagent.application.usecase.TranscribeAudioUseCaseImpl;
import com.localagent.domain.exception.InvalidAudioException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El audio llega del navegador y no es de fiar: se valida antes de tocar al modelo. Lo que el modelo oye es una transcripción
 * sin verificar, por eso el caso de uso solo la devuelve: nunca la ejecuta.
 */
class TranscribeAudioUseCaseTest {

    private static final ModelPolicy POLICY = new ModelPolicy(Set.of("gemma4:e2b"));
    private final List<Integer> heard = new ArrayList<>();

    /** Un WAV mínimo válido: cabecera RIFF/WAVE y algo de contenido. */
    private static byte[] wav(int size) {
        byte[] b = new byte[size];
        System.arraycopy("RIFF".getBytes(), 0, b, 0, 4);
        System.arraycopy("WAVE".getBytes(), 0, b, 8, 4);
        return b;
    }

    private TranscribeAudioUseCaseImpl useCase(String answer) {
        return new TranscribeAudioUseCaseImpl((audio, options) -> { heard.add(audio.length); return new ModelReply(answer, null, "gemma4:e2b"); },
                POLICY, new ModelGate(1, Duration.ofMillis(50)));
    }

    @Test
    void unaudioValidoDevuelveLaTranscripcionSinEspaciosSobrantesYElModeloQueLaHizo() {
        Transcription t = useCase("  Cuántas unidades quedan del teclado Logitech \n").transcribe(wav(1000), new AgentOptions("gemma4:e2b", false));

        assertEquals("Cuántas unidades quedan del teclado Logitech", t.text());
        assertEquals("gemma4:e2b", t.model());
        assertEquals(List.of(1000), heard);
    }

    @Test
    void siElModeloNoEntendioNadaElTextoQuedaVacioYNoNull() {
        assertEquals("", useCase(null).transcribe(wav(1000), AgentOptions.defaults()).text());
        assertEquals("", useCase("   ").transcribe(wav(1000), AgentOptions.defaults()).text());
    }

    @Test
    void unAudioVacioONuloSeRechazaAntesDeTocarAlModelo() {
        assertThrows(InvalidAudioException.class, () -> useCase("x").transcribe(new byte[0], AgentOptions.defaults()));
        assertThrows(InvalidAudioException.class, () -> useCase("x").transcribe(null, AgentOptions.defaults()));
        assertTrue(heard.isEmpty());
    }

    @Test
    void unAudioQueSuperaElMaximoSeRechazaYElMaximoExactoSeAcepta() {
        assertThrows(InvalidAudioException.class,
                () -> useCase("x").transcribe(wav(TranscribeAudioUseCaseImpl.MAX_BYTES + 1), AgentOptions.defaults()));
        assertTrue(heard.isEmpty());

        useCase("x").transcribe(wav(TranscribeAudioUseCaseImpl.MAX_BYTES), AgentOptions.defaults());
        assertEquals(List.of(TranscribeAudioUseCaseImpl.MAX_BYTES), heard);
    }

    @Test
    void bytesQueNoSonUnWavSeRechazanAunqueSeanDelTamanoCorrecto() {
        byte[] sinCabecera = new byte[1000];
        byte[] riffSinWave = wav(1000);
        riffSinWave[8] = 'A';
        byte[] muyCorto = wav(30);   // una cabecera WAV completa son 44 bytes

        for (byte[] malo : List.of(sinCabecera, riffSinWave, muyCorto)) {
            InvalidAudioException e = assertThrows(InvalidAudioException.class, () -> useCase("x").transcribe(malo, AgentOptions.defaults()));
            assertTrue(e.getMessage().contains("WAV"), e.getMessage());
        }
        assertTrue(heard.isEmpty());
    }

    @Test
    void unModeloNoPermitidoSeRechazaAntesDeTocarAlModelo() {
        assertThrows(ModelNotAllowedException.class, () -> useCase("x").transcribe(wav(1000), new AgentOptions("gemma4:31b", false)));
        assertTrue(heard.isEmpty());
    }

    @Test
    void comparteElTurnoUnicoDelModeloYSiEstaOcupadoRechazaEnLugarDeEncolar() throws Exception {
        ModelGate gate = new ModelGate(1, Duration.ofMillis(50));
        CountDownLatch inside = new CountDownLatch(1), release = new CountDownLatch(1);
        TranscribeAudioUseCaseImpl useCase = new TranscribeAudioUseCaseImpl((audio, options) -> {
            inside.countDown();
            try { release.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return new ModelReply("ok", null, "gemma4:e2b");
        }, POLICY, gate);
        Thread first = new Thread(() -> useCase.transcribe(wav(1000), AgentOptions.defaults()));
        first.start();
        assertTrue(inside.await(5, TimeUnit.SECONDS));

        assertThrows(ModelBusyException.class, () -> useCase.transcribe(wav(1000), AgentOptions.defaults()));

        release.countDown();
        first.join(5000);
    }
}
