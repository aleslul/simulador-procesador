package com.becerra.uss.simulador.DTO;

import java.util.List;

/**
 * Solicitud de comparativa configurable por el usuario (4.6).
 */
public record SolicitudComparacionPersonalizadaDTO(
        String ejemplo,
        String programa,
        List<EscenarioDTO> escenarios) {

    public record EscenarioDTO(
            String nombre,
            SolicitudSimulacionDTO configuracion,
            Double periodoRelojNs) {}
}
