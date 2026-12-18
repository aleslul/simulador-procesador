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
        String error,
        double periodoRelojNs,
        double tiempoEjecucionNs,
        Double tasaAciertosICache,
        Double tasaAciertosDCache) {

    /** Constructor retrocompatible de 16 parámetros. */
    public ResultadoComparacionDTO(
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
        this(escenario, modo, forwarding, memoriaUnificada, prediccionSaltos, ciclosTotales,
                instruccionesCompletadas, cpi, speedupVsSinPipeline, burbujas, flushes, forwardings,
                riesgosEstructurales, precisionPredictor, completado, error, 2.0,
                Math.round(ciclosTotales * 200.0) / 100.0, null, null);
    }
}
