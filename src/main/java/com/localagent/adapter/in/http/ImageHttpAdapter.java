package com.localagent.adapter.in.http;

import com.localagent.adapter.in.http.dto.request.CreateImageRequest;
import com.localagent.adapter.in.http.dto.response.ImageResponse;
import com.localagent.application.config.CostEstimator;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.port.in.CreateImageUseCase;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/images")
public class ImageHttpAdapter {

    private final CreateImageUseCase createImage;
    private final CostEstimator costs;

    public ImageHttpAdapter(CreateImageUseCase createImage, CostEstimator costs) {
        this.createImage = createImage;
        this.costs = costs;
    }

    @Operation(summary = "Crear un dibujo vectorial (SVG) con el modelo local",
            description = "El modelo dibuja en SVG lo que se describe: formas simples, no fotos. Con un modelo local en CPU tarda "
                    + "de uno a dos minutos. El servidor no devuelve lo que escribió el modelo, sino un SVG reconstruido solo con "
                    + "elementos permitidos (sin scripts, enlaces ni estilos); `removed` dice cuántas piezas se descartaron. "
                    + "Solo crea el dibujo: no modifica datos.")
    @PostMapping("/create")
    public ImageResponse create(@Valid @RequestBody CreateImageRequest request) {
        return ImageResponse.from(createImage.create(request.prompt(), new AgentOptions(request.model(), false)), costs);
    }
}
