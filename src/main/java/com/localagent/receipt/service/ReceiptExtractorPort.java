package com.localagent.receipt.service;

import com.localagent.agent.service.AgentOptions;
import com.localagent.receipt.service.ReceiptExtraction;

/** Lee el texto de una boleta con el modelo local y lo devuelve estructurado, sin darle acceso a ninguna herramienta. */
public interface ReceiptExtractorPort {

    ReceiptExtraction extract(String text, AgentOptions options);
}
