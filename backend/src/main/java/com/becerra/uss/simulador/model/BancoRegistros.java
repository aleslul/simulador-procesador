package com.becerra.uss.simulador.model;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class BancoRegistros {

    public static final int REG_ZERO = 0;
    public static final int REG_AT = 1;
    public static final int REG_V0 = 2;
    public static final int REG_A0 = 4;
    public static final int REG_GP = 28;
    public static final int REG_SP = 29;
    public static final int REG_FP = 30;
    public static final int REG_RA = 31;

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
        INDICES.put("$s8", 30);
    }

    private final int[] registros = new int[32];
    private int hi = 0;
    private int lo = 0;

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

    public int leerHi() { return hi; }
    public int leerLo() { return lo; }
    public void escribirHi(int valor) { this.hi = valor; }
    public void escribirLo(int valor) { this.lo = valor; }

    public int[] estadoArreglo() {
        return registros.clone();
    }

    public void restaurarDesde(int[] valores, int hi, int lo) {
        System.arraycopy(valores, 0, this.registros, 0, Math.min(32, valores.length));
        this.registros[0] = 0;
        this.hi = hi;
        this.lo = lo;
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
