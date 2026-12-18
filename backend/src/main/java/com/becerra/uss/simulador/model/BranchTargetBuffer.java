package com.becerra.uss.simulador.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Branch Target Buffer (BTB) finito indexado por bits bajos del PC.
 * Permite predecir en la etapa IF tanto si una dirección corresponde a un salto conocido
 * como su dirección destino sin haber decodificado todavía la instrucción.
 */
public final class BranchTargetBuffer {

    private static final class Entrada {
        boolean valido;
        int tagPc;
        int destinoPc;
    }

    private final Entrada[] entradas;
    private final int mascara;
    private int aciertos;
    private int fallos;

    public BranchTargetBuffer(int tamano) {
        int tam = ajustarPotenciaDeDos(tamano);
        this.entradas = new Entrada[tam];
        for (int i = 0; i < tam; i++) {
            this.entradas[i] = new Entrada();
        }
        this.mascara = tam - 1;
    }

    public OptionalInt buscarDestino(int pc) {
        Entrada e = entradas[indice(pc)];
        if (e.valido && e.tagPc == pc) {
            aciertos++;
            return OptionalInt.of(e.destinoPc);
        }
        fallos++;
        return OptionalInt.empty();
    }

    public void actualizar(int pc, int destinoPc) {
        Entrada e = entradas[indice(pc)];
        e.valido = true;
        e.tagPc = pc;
        e.destinoPc = destinoPc;
    }

    public int getTamano() { return entradas.length; }
    public int getAciertos() { return aciertos; }
    public int getFallos() { return fallos; }

    public Map<String, String> snapshot() {
        Map<String, String> mapa = new LinkedHashMap<>();
        for (int i = 0; i < entradas.length; i++) {
            Entrada e = entradas[i];
            if (e.valido) {
                mapa.put("[" + i + "] PC=" + String.format("0x%08X", e.tagPc),
                        String.format("0x%08X", e.destinoPc));
            }
        }
        return mapa;
    }

    private int indice(int pc) {
        return (pc >>> 2) & mascara;
    }

    static int ajustarPotenciaDeDos(int n) {
        int v = Math.max(4, Math.min(n, 1024));
        int p = 1;
        while (p < v) p <<= 1;
        return p;
    }

    public record EstadoInterno(boolean[] validos, int[] tags, int[] destinos, int aciertos, int fallos) {}

    public EstadoInterno capturarEstado() {
        boolean[] val = new boolean[entradas.length];
        int[] tags = new int[entradas.length];
        int[] dest = new int[entradas.length];
        for (int i = 0; i < entradas.length; i++) {
            val[i] = entradas[i].valido;
            tags[i] = entradas[i].tagPc;
            dest[i] = entradas[i].destinoPc;
        }
        return new EstadoInterno(val, tags, dest, aciertos, fallos);
    }

    public void restaurarEstado(EstadoInterno e) {
        if (e == null) return;
        for (int i = 0; i < entradas.length; i++) {
            entradas[i].valido = e.validos()[i];
            entradas[i].tagPc = e.tags()[i];
            entradas[i].destinoPc = e.destinos()[i];
        }
        this.aciertos = e.aciertos();
        this.fallos = e.fallos();
    }
}
