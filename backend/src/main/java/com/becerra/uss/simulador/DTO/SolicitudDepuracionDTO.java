package com.becerra.uss.simulador.DTO;

import java.util.Set;

/** Configuración de breakpoints (por PC en bytes) y watchpoints (registros y direcciones de memoria) (4.3). */
public record SolicitudDepuracionDTO(
        Set<Integer> breakpointsPc,
        Set<Integer> watchpointsRegistro,
        Set<Integer> watchpointsMemoria) {
}
