package com.becerra.uss.simulador.model;

/**
 * Interfaz de la Unidad de Control MIPS-32 (permite intercambiar control cableado y microprogramado).
 */
public interface UnidadControl {

    SenalesControl decodificar(Instruccion instruccion);

    ConfiguracionProcesador.TipoControl tipo();

    String nombreComponente();

    /** Latencia adicional en ciclos en etapa de decodificación (0 para cableada). */
    default int ciclosExtraDecodificacion() {
        return 0;
    }

    /** Factor de periodo de reloj relativo (1.0 base para control cableado). */
    default double factorPeriodoReloj() {
        return 1.0;
    }
}
