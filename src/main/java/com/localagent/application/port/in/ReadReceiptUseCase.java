package com.localagent.application.port.in;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ReceiptResult;

public interface ReadReceiptUseCase {

    /** Lee el texto de una boleta y verifica lo leído contra sí mismo y contra el inventario. No modifica datos. */
    ReceiptResult read(String text, AgentOptions options);
}
