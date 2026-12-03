package com.becerra.uss.simulador.DTO;

/**
 * Solicitud para generar y ejecutar una operación interactiva con valores del usuario.
 * - ADD / SUB / AND / OR / SLT / BEQ / BNE: usa 'a' y 'b' (int32).
 * - ADDI: usa 'a' (int32) y 'b' como inmediato (int16: -32768 a 32767).
 * - LW: usa 'a' (dato inicial en memoria, int32) y 'direccion' (múltiplo de 4).
 * - SW: usa 'a' (valor a guardar, int32) y 'direccion' (múltiplo de 4).
 */
public record SolicitudOperacionDTO(
        String operacion,
        Long a,
        Long b,
        Long direccion,
        String modo,
        Boolean forwardingHabilitado,
        Boolean deteccionRiesgosHabilitada,
        String prediccionSaltos,
        Boolean resolucionSaltoEnId,
        Boolean memoriaUnificada,
        Boolean escrituraMediaCiclo,
        String tipoUnidadControl,
        Integer tamMemoriaDatosPalabras) {
}