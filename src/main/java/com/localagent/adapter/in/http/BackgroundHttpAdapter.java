package com.localagent.adapter.in.http;

import com.localagent.application.port.in.RemoveBackgroundUseCase;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Base64;

@RestController
@RequestMapping("/api/images")
public class BackgroundHttpAdapter {
    private final RemoveBackgroundUseCase remove;
    public BackgroundHttpAdapter(RemoveBackgroundUseCase remove) { this.remove = remove; }

    public record CutoutResponse(String pngBase64, String model, long executionTimeMs) { }

    @Operation(summary = "Quitar el fondo de una foto con un modelo local en CPU")
    @PostMapping(value = "/remove-background", consumes = {"image/png", "image/jpeg"})
    public ResponseEntity<CutoutResponse> remove(@RequestBody(required = false) byte[] image) {
        var result = remove.remove(image);
        return ResponseEntity.ok(new CutoutResponse(Base64.getEncoder().encodeToString(result.png()),
                "u2netp · CPU local", result.executionTimeMs()));
    }
}
