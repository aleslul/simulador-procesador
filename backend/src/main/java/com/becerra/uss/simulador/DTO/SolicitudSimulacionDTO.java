package com.becerra.uss.simulador.DTO;

import com.becerra.uss.simulador.model.ConfiguracionCache;

/**
 * Todos los campos son opcionales; cualquier parámetro omitido usa su valor por defecto.
 */
public record SolicitudSimulacionDTO(
        String modo,                      // SIN_PIPELINE | PIPELINE | MONOCICLO | MULTICICLO
        String ejemplo,                   // Clave de ProgramaPorDefecto
        String programa,                  // Código ensamblador MIPS-32 personalizado o palabras hex
        Boolean forwardingHabilitado,
        Boolean deteccionRiesgosHabilitada,
        String prediccionSaltos,          // SIEMPRE_NO_TOMADO | SIEMPRE_TOMADO | DINAMICA_1BIT | DINAMICA_2BIT | GSHARE | CORRELACIONADO | TORNEO
        Boolean resolucionSaltoEnId,
        Boolean memoriaUnificada,
        Boolean escrituraMediaCiclo,
        String tipoUnidadControl,         // CABLEADA | MICROPROGRAMADA
        Integer tamMemoriaDatosPalabras,
        Boolean delaySlotHabilitado,
        Boolean btbHabilitada,
        Integer tamanoTablaPredictor,
        Boolean mapaMemoriaEstandar,
        ConfiguracionCache cacheInstrucciones,
        ConfiguracionCache cacheDatos) {

    /** Constructor retrocompatible de 11 parámetros. */
    public SolicitudSimulacionDTO(
            String modo,
            String ejemplo,
            String programa,
            Boolean forwardingHabilitado,
            Boolean deteccionRiesgosHabilitada,
            String prediccionSaltos,
            Boolean resolucionSaltoEnId,
            Boolean memoriaUnificada,
            Boolean escrituraMediaCiclo,
            String tipoUnidadControl,
            Integer tamMemoriaDatosPalabras) {
        this(modo, ejemplo, programa, forwardingHabilitado, deteccionRiesgosHabilitada,
                prediccionSaltos, resolucionSaltoEnId, memoriaUnificada, escrituraMediaCiclo,
                tipoUnidadControl, tamMemoriaDatosPalabras, null, null, null, null, null, null);
    }
}
