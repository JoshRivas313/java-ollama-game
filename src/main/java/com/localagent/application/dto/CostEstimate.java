package com.localagent.application.dto;

/**
 * Costo ESTIMADO de una consulta con las tarifas que configuró quien despliega la aplicación; nunca es un cobro real.
 *
 * @param currency moneda de las tarifas
 * @param local    costo de la electricidad que gastó el equipo; null si no se configuró la potencia o la tarifa
 * @param cloud    costo equivalente si los mismos tokens se hubieran enviado a un servicio de pago; null si no se configuró
 */
public record CostEstimate(String currency, Double local, Double cloud) {
}
