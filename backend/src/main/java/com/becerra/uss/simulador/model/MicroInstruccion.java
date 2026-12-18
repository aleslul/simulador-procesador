package com.becerra.uss.simulador.model;

/**
 * Palabra de microcódigo almacenada en la Memoria de Control (ROM) de la unidad microprogramada (4.2).
 */
public record MicroInstruccion(
        int microPc,
        String etiqueta,
        String etapaDatapath,
        String operacionAlu,
        String controlRegistros,
        String controlMemoria,
        Secuenciamiento secuenciamiento,
        String descripcion) {

    public enum Secuenciamiento {
        SEQ,
        DISPATCH_1,
        DISPATCH_2,
        FETCH
    }
}
