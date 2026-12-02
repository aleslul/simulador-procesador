package com.becerra.uss.simulador.model;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class BancoRegistros {

    private static final String[] NOMBRES = {
            "$zero", "$at", "$v0", "$v1", "$a0", "$a1", "$a2", "$a3",
            "$t0", "$t1", "$t2", "$t3", "$t4", "$t5", "$t6", "$t7",
            "$s0", "$s1", "$s2", "$s3", "$s4", "$s5", "$s6", "$s7",
            "$t8", "$t9", "$k0", "$k1", "$gp", "$sp", "$fp", "$ra"
    };

    private static final Map<String, Integer> INDICES = new LinkedHashMap<>();

    static {
        for (int i = 0; i < NOMBRES.length; i++) {
            INDICES.put(NOMBRES[i].toLowerCase(Locale.ROOT), i);
            INDICES.put("$" + i, i);
        }
        INDICES.put("$r0", 0);
    }

    private final int[] registros = new int[32];

    public int leer(int indice) {
        if (indice < 0 || indice >= 32) {
            throw new IllegalArgumentException("Registro inválido: " + indice);
        }
        return indice == 0 ? 0 : registros[indice];
    }

    public void escribir(int indice, int valor) {
        if (indice > 0 && indice < 32) {
            registros[indice] = valor;
        }
    }

    public int[] estadoArreglo() {
        return registros.clone();
    }

    public Map<String, Integer> estadoNombrado() {
        Map<String, Integer> mapa = new LinkedHashMap<>();
        for (int i = 0; i < 32; i++) {
            mapa.put(NOMBRES[i], registros[i]);
        }
        return mapa;
    }

    public static Integer indiceDe(String nombre) {
        if (nombre == null) return null;
        return INDICES.get(nombre.trim().toLowerCase(Locale.ROOT));
    }

    public static String nombreDe(int indice) {
        return (indice >= 0 && indice < 32) ? NOMBRES[indice] : "$" + indice;
    }
}