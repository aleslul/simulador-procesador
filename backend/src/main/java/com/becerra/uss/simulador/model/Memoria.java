package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.exception.FalloEjecucionException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Memoria MIPS-32 direccionable por bytes en formato Little-Endian.
 * Soporta modo plano (direcciones 0 .. tamanoPalabras*4 - 1) y modo segmentado estándar MIPS-32
 * (.text en 0x00400000, .data en 0x10010000, pila desde $sp = 0x7FFFEFFC).
 */
public class Memoria {

    public static final int BASE_TEXTO_ESTANDAR = 0x0040_0000;
    public static final int BASE_DATOS_ESTANDAR = 0x1001_0000;
    public static final int GP_INICIAL_ESTANDAR = 0x1000_8000;
    public static final int SP_INICIAL_ESTANDAR = 0x7FFF_EFFC;
    private static final int LIMITE_PILA_INFERIOR = 0x7F00_0000;
    private static final int LIMITE_TEXTO_SUPERIOR = 0x0FFF_FFFC;
    private static final int LIMITE_DATOS_SUPERIOR = 0x1FFF_FFFC;

    private final String nombre;
    private final int[] palabrasBase;
    private final boolean modoSegmentado;
    private final Map<Integer, Integer> palabrasDispersas = new TreeMap<>();

    public Memoria(String nombre, int tamanoPalabras) {
        this(nombre, tamanoPalabras, false);
    }

    public Memoria(String nombre, int tamanoPalabras, boolean modoSegmentado) {
        if (tamanoPalabras < 4) {
            throw new IllegalArgumentException("El tamaño de memoria debe ser >= 4 palabras");
        }
        this.nombre = nombre;
        this.palabrasBase = new int[tamanoPalabras];
        this.modoSegmentado = modoSegmentado;
    }

    public boolean isModoSegmentado() { return modoSegmentado; }

    public int leerPalabra(int direccionBytes) {
        validarDireccionPalabra(direccionBytes);
        return leerPalabraInterna(direccionBytes);
    }

    public void escribirPalabra(int direccionBytes, int valor) {
        validarDireccionPalabra(direccionBytes);
        escribirPalabraInterna(direccionBytes, valor);
    }

    /** Lectura de byte con signo (LB) en Little-Endian. */
    public int leerByteConSigno(int direccionBytes) {
        validarDireccionByte(direccionBytes);
        int palabra = leerPalabraInterna(direccionBytes & ~3);
        int shift = (direccionBytes & 3) * 8;
        return (byte) ((palabra >>> shift) & 0xFF);
    }

    /** Lectura de byte sin signo (LBU) en Little-Endian. */
    public int leerByteSinSigno(int direccionBytes) {
        validarDireccionByte(direccionBytes);
        int palabra = leerPalabraInterna(direccionBytes & ~3);
        int shift = (direccionBytes & 3) * 8;
        return (palabra >>> shift) & 0xFF;
    }

    /** Escritura de byte (SB) en Little-Endian. */
    public void escribirByte(int direccionBytes, int valor) {
        validarDireccionByte(direccionBytes);
        int base = direccionBytes & ~3;
        int shift = (direccionBytes & 3) * 8;
        int mascara = ~(0xFF << shift);
        int palabra = leerPalabraInterna(base);
        int nueva = (palabra & mascara) | ((valor & 0xFF) << shift);
        escribirPalabraInterna(base, nueva);
    }

    /** Lectura de media palabra con signo (LH) en Little-Endian. */
    public int leerMediaPalabraConSigno(int direccionBytes) {
        validarDireccionMediaPalabra(direccionBytes);
        int palabra = leerPalabraInterna(direccionBytes & ~3);
        int shift = (direccionBytes & 2) * 8;
        return (short) ((palabra >>> shift) & 0xFFFF);
    }

    /** Lectura de media palabra sin signo (LHU) en Little-Endian. */
    public int leerMediaPalabraSinSigno(int direccionBytes) {
        validarDireccionMediaPalabra(direccionBytes);
        int palabra = leerPalabraInterna(direccionBytes & ~3);
        int shift = (direccionBytes & 2) * 8;
        return (palabra >>> shift) & 0xFFFF;
    }

    /** Escritura de media palabra (SH) en Little-Endian. */
    public void escribirMediaPalabra(int direccionBytes, int valor) {
        validarDireccionMediaPalabra(direccionBytes);
        int base = direccionBytes & ~3;
        int shift = (direccionBytes & 2) * 8;
        int mascara = ~(0xFFFF << shift);
        int palabra = leerPalabraInterna(base);
        int nueva = (palabra & mascara) | ((valor & 0xFFFF) << shift);
        escribirPalabraInterna(base, nueva);
    }

    public void validarAcceso(Opcode op, int direccionBytes) {
        switch (op) {
            case LW, SW -> validarDireccionPalabra(direccionBytes);
            case LH, LHU, SH -> validarDireccionMediaPalabra(direccionBytes);
            case LB, LBU, SB -> validarDireccionByte(direccionBytes);
            default -> validarDireccionPalabra(direccionBytes);
        }
    }

    public void validarDireccionPalabra(int direccionBytes) {
        if ((direccionBytes & 3) != 0) {
            throw new FalloEjecucionException("DIRECCION_NO_ALINEADA",
                    "Dirección " + formatearDir(direccionBytes) + " no alineada a palabra (múltiplo de 4) en " + nombre + ".");
        }
        validarRango(direccionBytes);
    }

    public void validarDireccionMediaPalabra(int direccionBytes) {
        if ((direccionBytes & 1) != 0) {
            throw new FalloEjecucionException("DIRECCION_NO_ALINEADA",
                    "Dirección " + formatearDir(direccionBytes) + " no alineada a media palabra (múltiplo de 2) en " + nombre + ".");
        }
        validarRango(direccionBytes);
    }

    public void validarDireccionByte(int direccionBytes) {
        validarRango(direccionBytes);
    }

    private void validarRango(int dir) {
        if (!modoSegmentado) {
            if (dir < 0) {
                throw new FalloEjecucionException("DIRECCION_FUERA_DE_RANGO",
                        "Dirección negativa " + dir + " fuera de rango en " + nombre + ".");
            }
            int idx = dir >>> 2;
            if (idx >= palabrasBase.length) {
                throw new FalloEjecucionException("DIRECCION_FUERA_DE_RANGO",
                        "Dirección " + dir + " fuera de rango en " + nombre
                                + " (válido: 0-" + ((palabrasBase.length - 1) * 4) + ").");
            }
            return;
        }
        // En modo segmentado se admiten región base [0..tam), .text, .data y pila ($sp)
        boolean enBase = dir >= 0 && (dir >>> 2) < palabrasBase.length;
        boolean enTexto = dir >= BASE_TEXTO_ESTANDAR && dir <= LIMITE_TEXTO_SUPERIOR;
        boolean enDatos = dir >= GP_INICIAL_ESTANDAR && dir <= LIMITE_DATOS_SUPERIOR;
        boolean enPila = dir >= LIMITE_PILA_INFERIOR && dir <= SP_INICIAL_ESTANDAR + 4;
        if (!enBase && !enTexto && !enDatos && !enPila) {
            throw new FalloEjecucionException("DIRECCION_FUERA_DE_RANGO",
                    "Dirección " + formatearDir(dir) + " fuera de los segmentos válidos (.text/.data/pila) en " + nombre + ".");
        }
    }

    private int leerPalabraInterna(int dirAlineada) {
        if (dirAlineada >= 0 && (dirAlineada >>> 2) < palabrasBase.length) {
            return palabrasBase[dirAlineada >>> 2];
        }
        return palabrasDispersas.getOrDefault(dirAlineada, 0);
    }

    private void escribirPalabraInterna(int dirAlineada, int valor) {
        if (dirAlineada >= 0 && (dirAlineada >>> 2) < palabrasBase.length) {
            palabrasBase[dirAlineada >>> 2] = valor;
        } else if (valor == 0) {
            palabrasDispersas.remove(dirAlineada);
        } else {
            palabrasDispersas.put(dirAlineada, valor);
        }
    }

    /** Lee una cadena ASCII terminada en '\0' (para SYSCALL 4). */
    public String leerCadenaC(int direccionBytes, int maxLongitud) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < maxLongitud; i++) {
            int ch = leerByteSinSigno(direccionBytes + i);
            if (ch == 0) break;
            sb.append((char) ch);
        }
        return sb.toString();
    }

    public int[] estadoPalabras() {
        return palabrasBase.clone();
    }

    /** Snapshot disperso de direcciones activas (incluyendo segmentos .data y pila). */
    public Map<Integer, Integer> snapshotPalabrasDispersas() {
        return new LinkedHashMap<>(palabrasDispersas);
    }

    public void restaurarDesde(int[] base, Map<Integer, Integer> dispersas) {
        System.arraycopy(base, 0, this.palabrasBase, 0, Math.min(this.palabrasBase.length, base.length));
        this.palabrasDispersas.clear();
        if (dispersas != null) {
            this.palabrasDispersas.putAll(dispersas);
        }
    }

    public int getTamanoPalabras() {
        return palabrasBase.length;
    }

    private static String formatearDir(int dir) {
        return dir >= 0x1000 ? String.format("0x%08X (%d)", dir, dir) : String.valueOf(dir);
    }
}
