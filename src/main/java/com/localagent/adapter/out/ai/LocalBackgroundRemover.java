package com.localagent.adapter.out.ai;

import com.localagent.application.exception.AgentExecutionException;
import com.localagent.application.exception.ModelUnavailableException;
import com.localagent.application.port.out.BackgroundRemovalPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/** Ejecuta ONNX en CPU mediante Python local, sin shell ni descargas durante una petición. */
@Component
public class LocalBackgroundRemover implements BackgroundRemovalPort {
    private final String python;
    private final Path worker, model;

    public LocalBackgroundRemover(@Value("${agent.background.python:python}") String python,
            @Value("${agent.background.worker:scripts/remove_background.py}") String worker,
            @Value("${agent.background.model:models/u2netp.onnx}") String model) {
        this.python = python;
        this.worker = Path.of(worker).toAbsolutePath();
        this.model = Path.of(model).toAbsolutePath();
    }

    @Override
    public byte[] remove(byte[] image) {
        if (!Files.isRegularFile(worker) || !Files.isRegularFile(model)) throw unavailable();
        Path input = null, output = null;
        Process process = null;
        try {
            input = Files.createTempFile("localagent-photo-", ".img");
            output = Files.createTempFile("localagent-cutout-", ".png");
            Files.write(input, image);
            process = new ProcessBuilder(python, worker.toString(), "--model", model.toString(),
                    "--input", input.toString(), "--output", output.toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!process.waitFor(60, TimeUnit.SECONDS)) {
                process.destroyForcibly().waitFor();
                throw new AgentExecutionException("El recorte local superó el tiempo máximo.", null);
            }
            if (process.exitValue() == 3) throw unavailable();
            if (process.exitValue() != 0 || Files.size(output) == 0 || Files.size(output) > 64 * 1024 * 1024)
                throw new AgentExecutionException("No se pudo procesar la foto con el modelo local.", null);
            return Files.readAllBytes(output);
        } catch (IOException e) {
            throw new ModelUnavailableException("No se pudo iniciar el recorte local. Comprueba BACKGROUND_PYTHON y la preparación descrita en README.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AgentExecutionException("Se interrumpió el recorte local.", e);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            for (Path file : new Path[]{input, output}) {
                if (file != null) try { Files.deleteIfExists(file); } catch (IOException ignored) { }
            }
        }
    }

    private static ModelUnavailableException unavailable() {
        return new ModelUnavailableException("El recorte local no está preparado. Instala las dependencias y el modelo siguiendo la sección Quitar fondo del README.", null);
    }
}
