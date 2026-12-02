package com.becerra.uss.simulador.DTO;

public record ResultadoComparacionDTO(
        String escenario,
        String modo,
        boolean forwarding,
        boolean memoriaUnificada,
        String prediccionSaltos,
        int ciclosTotales,
        int instruccionesCompletadas,
        double cpi,
        Double speedupVsSinPipeline,
        int burbujas,
        int flushes,
        int forwardings,
        int riesgosEstructurales,
        double precisionPredictor,
        boolean completado,
        String error) {
}