package com.localagent.adapter.in.http;

import com.localagent.adapter.in.http.dto.request.ReadReceiptRequest;
import com.localagent.adapter.in.http.dto.response.ReceiptResponse;
import com.localagent.application.config.CostEstimator;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.port.in.ReadReceiptUseCase;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/receipts")
public class ReceiptHttpAdapter {

    private final ReadReceiptUseCase readReceipt;
    private final CostEstimator costs;

    public ReceiptHttpAdapter(ReadReceiptUseCase readReceipt, CostEstimator costs) {
        this.readReceipt = readReceipt;
        this.costs = costs;
    }

    @Operation(summary = "Leer una boleta con el modelo local y verificarla",
            description = "El modelo extrae productos, cantidades y precios del texto; el servidor recalcula los importes, "
                    + "compara la suma con el total declarado y busca cada línea en el inventario. Un modelo pequeño puede "
                    + "equivocarse en un número, por eso `warnings` dice qué no cuadra. Solo lee: no registra ventas ni "
                    + "cambia el stock. Con un modelo local puede tardar de segundos a un minuto.")
    @PostMapping("/read")
    public ReceiptResponse read(@Valid @RequestBody ReadReceiptRequest request) {
        return ReceiptResponse.from(readReceipt.read(request.text(), new AgentOptions(request.model(), false)), costs);
    }
}
