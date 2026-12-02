package com.becerra.uss.simulador.DTO;

/**
 * Todos los campos son opcionales; cualquier parámetro omitido usa su valor por defecto.
 */
public record SolicitudSimulacionDTO(
        String modo,                      // SIN_PIPELINE | PIPELINE
        String ejemplo,                   // BASICO_SIN_RIESGOS | RIESGO_DATOS_RAW | RIESGO_LOAD_USE | LOAD_USE_REORDENADO | RIESGO_CONTROL_BUCLE | RIESGO_ESTRUCTURAL
        String programa,                  // Código ensamblador MIPS-32 personalizado
        Boolean forwardingHabilitado,     // true | false
        Boolean deteccionRiesgosHabilitada,
        String prediccionSaltos,          // SIEMPRE_NO_TOMADO | SIEMPRE_TOMADO | DINAMICA_1BIT | DINAMICA_2BIT
        Boolean resolucionSaltoEnId,      // false (EX) | true (ID)
        Boolean memoriaUnificada,         // false (Harvard) | true (Von Neumann - Riesgo Estructural)
        Boolean escrituraMediaCiclo,      // true | false
        String tipoUnidadControl,         // CABLEADA | MICROPROGRAMADA
        Integer tamMemoriaDatosPalabras) {
}