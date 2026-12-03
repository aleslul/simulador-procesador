package com.becerra.uss.simulador.DTO;

import com.becerra.uss.simulador.model.ConfiguracionProcesador;
import com.becerra.uss.simulador.model.SenalesControl;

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
        int[] memoriaDatos,
        List<InstruccionListadoDTO> memoriaInstrucciones,
        RegistroPipelineDTO ifId,
        RegistroPipelineDTO idEx,
        RegistroPipelineDTO exMem,
        RegistroPipelineDTO memWb,
        DatapathCicloDTO datapath,
        EstadisticasPredictorDTO predictor,
        List<FilaDiagramaDTO> diagramaEspacioTiempo,
        List<String> eventosCiclo,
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
            String operacion,
            Integer entradaA,
            Integer entradaB,
            Integer resultado,
            boolean zero,
            boolean overflow,
            String instruccion) {}

    public record DatapathCicloDTO(
            SenalesControl senalesActivas,
            Map<String, String> multiplexores,
            List<String> componentesActivos,
            String forwardA,
            String forwardB,
            String detalleForwarding,
            boolean stallDatosActivo,
            boolean stallEstructuralActivo,
            boolean flushActivo,
            AluDetalleDTO alu,
            String resumen) {

        public static DatapathCicloDTO inicial() {
            return new DatapathCicloDTO(
                    SenalesControl.nop(), Map.of(), List.of(), "00", "00", null,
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

    public record FilaDiagramaDTO(
            int idInst,
            int pc,
            String instruccion,
            Map<Integer, String> etapasPorCiclo) {}

    public EstadoSimulacionDTO conLog(String nuevoLog) {
        return new EstadoSimulacionDTO(configuracion, pc, ciclosReloj, instruccionesCompletadas, cpi,
                burbujasTotales, flushesTotales, forwardingsTotales, riesgosEstructurales, riesgosDatos,
                riesgosControl, finalizado, error, bancoRegistrosArreglo, bancoRegistros, memoriaDatos,
                memoriaInstrucciones, ifId, idEx, exMem, memWb, datapath, predictor,
                diagramaEspacioTiempo, eventosCiclo, nuevoLog);
    }
}