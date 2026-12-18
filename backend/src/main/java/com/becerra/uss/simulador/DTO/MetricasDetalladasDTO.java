package com.becerra.uss.simulador.DTO;

import java.util.Map;

/**
 * Métricas detalladas de rendimiento y utilización del procesador (4.6).
 */
public record MetricasDetalladasDTO(
        double periodoRelojNs,
        double frecuenciaMhz,
        double tiempoEjecucionNs,
        Map<String, Double> utilizacionEtapasPorcentaje,
        Map<String, Double> stallsPorTipoPorcentaje,
        Map<String, Integer> mezclaInstrucciones) {
}
