package com.localagent.image.controller;

import com.localagent.common.controller.GlobalExceptionHandler;

import com.localagent.image.controller.dto.CreateImageRequest;
import com.localagent.common.controller.dto.ApiFailure;
import com.localagent.common.controller.dto.ErrorCode;
import com.localagent.common.controller.dto.ErrorResponse;
import com.localagent.image.controller.dto.ImageJobResponse;
import com.localagent.image.controller.dto.ImageResponse;
import com.localagent.common.service.CostEstimator;
import com.localagent.agent.service.AgentOptions;
import com.localagent.image.service.ImageJob;
import com.localagent.image.service.CreateImageUseCase;
import com.localagent.image.service.ImageJobUseCase;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/images")
public class ImageHttpAdapter {

    private final CreateImageUseCase createImage;
    private final ImageJobUseCase jobs;
    private final CostEstimator costs;
    private final GlobalExceptionHandler errors;

    public ImageHttpAdapter(CreateImageUseCase createImage, ImageJobUseCase jobs, CostEstimator costs, GlobalExceptionHandler errors) {
        this.createImage = createImage;
        this.jobs = jobs;
        this.costs = costs;
        this.errors = errors;
    }

    @Operation(summary = "Empezar un dibujo en segundo plano",
            description = "Igual que /create, pero responde 202 enseguida con el id de un trabajo en lugar de mantener la petición "
                    + "abierta uno o dos minutos. Consulta GET /api/images/jobs/{id} hasta que `status` deje de ser RUNNING. "
                    + "Una petición inválida responde su 400 normal; si el modelo está ocupado o apagado, el trabajo termina FAILED "
                    + "con ese mismo error dentro de `error`.")
    @PostMapping("/jobs")
    public ResponseEntity<ImageJobResponse> startJob(@Valid @RequestBody CreateImageRequest request) {
        var options = new AgentOptions(request.model(), false);
        String id = request.style() == null ? jobs.start(request.prompt(), options)
                : jobs.start(request.prompt(), options, request.style());
        return ResponseEntity.accepted().body(new ImageJobResponse(id, ImageJob.Status.RUNNING.name(), 0, null, null));
    }

    @Operation(summary = "Ver el estado de un dibujo en segundo plano",
            description = "RUNNING mientras el modelo dibuja; DONE con `image` (igual que /create); FAILED con `error` (estado y "
                    + "cuerpo habituales); CANCELLED si se canceló. 404 si el id no existe o ya se olvidó (se recuerdan los últimos 20).")
    @GetMapping("/jobs/{id}")
    public ResponseEntity<?> job(@PathVariable String id) {
        return jobs.find(id).<ResponseEntity<?>>map(j -> ResponseEntity.ok(toResponse(j)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ErrorResponse.of(ErrorCode.NOT_FOUND, "No existe un dibujo con ese id (quizá ya se olvidó).")));
    }

    @Operation(summary = "Dejar de esperar un dibujo",
            description = "El modelo no se puede detener a mitad: termina el dibujo y su resultado se descarta, y hasta entonces "
                    + "sigue ocupado. 204 si se canceló; 404 si no existe o ya había terminado.")
    @DeleteMapping("/jobs/{id}")
    public ResponseEntity<?> cancel(@PathVariable String id) {
        return jobs.cancel(id) ? ResponseEntity.noContent().build()
                : ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ErrorResponse.of(ErrorCode.NOT_FOUND, "No hay un dibujo en curso con ese id."));
    }

    private ImageJobResponse toResponse(ImageJob j) {
        ApiFailure failure = null;
        if (j.error() != null) {
            ResponseEntity<ErrorResponse> translated = errors.translate(j.error());
            failure = new ApiFailure(translated.getStatusCode().value(), translated.getBody());
        }
        return new ImageJobResponse(j.id(), j.status().name(), j.elapsedMs(),
                j.image() == null ? null : ImageResponse.from(j.image(), costs), failure);
    }

    @Operation(summary = "Crear un dibujo vectorial (SVG) con el modelo local",
            description = "El modelo dibuja en SVG lo que se describe: formas simples, no fotos. Con un modelo local en CPU tarda "
                    + "de uno a dos minutos. El servidor no devuelve lo que escribió el modelo, sino un SVG reconstruido solo con "
                    + "elementos permitidos (sin scripts, enlaces ni estilos); `removed` dice cuántas piezas se descartaron. "
                    + "Solo crea el dibujo: no modifica datos.")
    @PostMapping("/create")
    public ImageResponse create(@Valid @RequestBody CreateImageRequest request) {
        var options = new AgentOptions(request.model(), false);
        return ImageResponse.from(request.style() == null ? createImage.create(request.prompt(), options)
                : createImage.create(request.prompt(), options, request.style()), costs);
    }
}
