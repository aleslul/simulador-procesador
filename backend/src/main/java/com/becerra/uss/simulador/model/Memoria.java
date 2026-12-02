package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.exception.FalloEjecucionException;

/** Memoria de datos MIPS-32 direccionable por bytes (alineada a palabras de 4 bytes). */
public class Memoria {

    private final String nombre;
    private final int[] palabras;

    public Memoria(String nombre, int tamanoPalabras) {
        if (tamanoPalabras < 4) {
            throw new IllegalArgumentException("El tamaño de memoria debe ser >= 4 palabras");
        }
        this.nombre = nombre;
        this.palabras = new int[tamanoPalabras];
    }

    public int leerPalabra(int direccionBytes) {
        int idx = validar(direccionBytes);
        return palabras[idx];
    }

    public void escribirPalabra(int direccionBytes, int valor) {
        int idx = validar(direccionBytes);
        palabras[idx] = valor;
    }

    public int[] estadoPalabras() {
        return palabras.clone();
    }

    public int getTamanoPalabras() {
        return palabras.length;
    }

    private int validar(int direccionBytes) {
        if (direccionBytes < 0 || direccionBytes % 4 != 0) {
            throw new FalloEjecucionException("DIRECCION_NO_ALINEADA",
                    "Dirección " + direccionBytes + " no alineada a palabra (múltiplo de 4) en " + nombre + ".");
        }
        int idx = direccionBytes / 4;
        if (idx >= palabras.length) {
            throw new FalloEjecucionException("DIRECCION_FUERA_DE_RANGO",
                    "Dirección " + direccionBytes + " fuera de rango en " + nombre
                            + " (válido: 0-" + ((palabras.length - 1) * 4) + ").");
        }
        return idx;
    }
}