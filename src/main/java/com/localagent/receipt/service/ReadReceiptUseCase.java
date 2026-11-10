package com.localagent.receipt.service;

import com.localagent.agent.service.AgentOptions;
import com.localagent.receipt.service.ReceiptResult;

public interface ReadReceiptUseCase {

    /** Lee el texto de una boleta y verifica lo leído contra sí mismo y contra el inventario. No modifica datos. */
    ReceiptResult read(String text, AgentOptions options);
}
