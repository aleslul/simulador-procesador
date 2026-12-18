package com.becerra.uss.simulador.DTO;

import com.becerra.uss.simulador.model.AluControl;
import com.becerra.uss.simulador.model.Cache;
import com.becerra.uss.simulador.model.ConfiguracionProcesador;
import com.becerra.uss.simulador.model.CoprocesadorCp0;
import com.becerra.uss.simulador.model.EstadoMultiplexores;
import com.becerra.uss.simulador.model.EventoCiclo;
import com.becerra.uss.simulador.model.OrigenForwarding;
import com.becerra.uss.simulador.model.SenalesControl;
import com.becerra.uss.simulador.model.UnidadControlMicroprogramada;

import java.util.List;
import java.util.Map;

public record EstadoSimulacionDTO(
        ConfiguracionProcesador configuracion,
        int pc,
        int ciclosReloj,
        int instruccionesCompletadas,
        double cpi,
        int burbujasTotales,
        int flushesTotales,
        int forwardingsTotales,
        int riesgosEstructurales,
        int riesgosDatos,
        int riesgosControl,
        boolean finalizado,
        String error,
        int[] bancoRegistrosArreglo,
        Map<String, Integer> bancoRegistros,
        int hi,
        int lo,
        CoprocesadorCp0.Snapshot cp0,
        UnidadControlMicroprogramada.Snapshot microControl,
        Cache.Snapshot cacheInstrucciones,
        Cache.Snapshot cacheDatos,
        MetricasDetalladasDTO metricasDetalladas,
        List<String> salidaConsola,
        int[] memoriaDatos,
        Map<String, Integer> memoriaSegmentada,
        List<InstruccionListadoDTO> memoriaInstrucciones,
        RegistroPipelineDTO ifId,
        RegistroPipelineDTO idEx,
        RegistroPipelineDTO exMem,
        RegistroPipelineDTO memWb,
        DatapathCicloDTO datapath,
        EstadisticasPredictorDTO predictor,
        List<FilaEspacioTiempo> diagramaEspacioTiempo,
        List<String> eventosCiclo,
        List<EventoCiclo> eventosTipados,
        String logCiclo) {

    public record InstruccionListadoDTO(int direccionBytes, String hex, String ensamblador, String formato) {}

    public record RegistroPipelineDTO(
            String nombre,
            boolean burbuja,
            int pc,
            String instruccion,
            SenalesControl senales,
            Integer valorPrincipal,
            Integer valorSecundario,
            Integer datoAEscribir) {}

    public record AluDetalleDTO(
            AluControl operacion,
            Integer entradaA,
            Integer entradaB,
            Integer resultado,
            boolean zero,
            boolean overflow,
            String instruccion) {}

    public record DatapathCicloDTO(
            SenalesControl senalesActivas,
            EstadoMultiplexores multiplexores,
            List<String> componentesActivos,
            OrigenForwarding forwardA,
            OrigenForwarding forwardB,
            String detalleForwarding,
            boolean stallDatosActivo,
            boolean stallEstructuralActivo,
            boolean flushActivo,
            AluDetalleDTO alu,
            String resumen) {

        public static DatapathCicloDTO inicial() {
            return new DatapathCicloDTO(
                    SenalesControl.nop(), EstadoMultiplexores.vacio(), List.of(),
                    OrigenForwarding.NINGUNO, OrigenForwarding.NINGUNO, null,
                    false, false, false, null, "Listo para iniciar");
        }
    }

    public record EstadisticasPredictorDTO(
            String politica,
            int prediccionesTotales,
            int aciertos,
            int fallos,
            double precisionPorcentaje,
            Map<String, String> tablaEstados) {}

    public EstadoSimulacionDTO conLog(String nuevoLog) {
        return new EstadoSimulacionDTO(configuracion, pc, ciclosReloj, instruccionesCompletadas, cpi,
                burbujasTotales, flushesTotales, forwardingsTotales, riesgosEstructurales, riesgosDatos,
                riesgosControl, finalizado, error, bancoRegistrosArreglo, bancoRegistros, hi, lo, cp0,
                microControl, cacheInstrucciones, cacheDatos, metricasDetalladas, salidaConsola, memoriaDatos, memoriaSegmentada, memoriaInstrucciones, ifId, idEx, exMem, memWb,
                datapath, predictor, diagramaEspacioTiempo, eventosCiclo, eventosTipados, nuevoLog);
    }
}
