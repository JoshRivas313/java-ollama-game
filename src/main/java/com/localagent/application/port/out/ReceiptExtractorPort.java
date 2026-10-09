package com.localagent.application.port.out;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ReceiptExtraction;

/** Lee el texto de una boleta con el modelo local y lo devuelve estructurado, sin darle acceso a ninguna herramienta. */
public interface ReceiptExtractorPort {

    ReceiptExtraction extract(String text, AgentOptions options);
}
