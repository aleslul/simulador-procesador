package com.becerra.uss.simulador.model;

import java.util.List;
import java.util.Map;

public record ProgramaEnsamblado(
        List<Instruccion> instrucciones,
        Map<Integer, Integer> datosIniciales,
        Map<Integer, Integer> registrosIniciales,
        Map<Integer, Byte> bytesIniciales,
        int baseTexto,
        boolean mapaEstandar) {

    public ProgramaEnsamblado(
            List<Instruccion> instrucciones,
            Map<Integer, Integer> datosIniciales,
            Map<Integer, Integer> registrosIniciales) {
        this(instrucciones, datosIniciales, registrosIniciales, Map.of(), 0, false);
    }
}
