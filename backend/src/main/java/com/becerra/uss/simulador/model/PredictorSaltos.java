package com.becerra.uss.simulador.model;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Predictor de saltos con tabla finita indexada por bits del PC (con aliasing real).
 * Soporta políticas estáticas, dinámicas de 1 y 2 bits, gshare, correlacionado (m,2) y torneo.
 */
public class PredictorSaltos {

    public static final int TAMANO_TABLA_POR_DEFECTO = 16;

    private final ConfiguracionProcesador.PoliticaPrediccion politica;
    private final int tamanoTabla;
    private final int mascara;
    private final int[] tablaLocal;
    private final int[] tablaGlobal;
    private final int[] selectorTorneo;
    private int ghr = 0; // Global History Register

    private final Set<Integer> pcsObservados = new LinkedHashSet<>();
    private int prediccionesTotales;
    private int aciertos;
    private int fallos;

    public PredictorSaltos(ConfiguracionProcesador.PoliticaPrediccion politica) {
        this(politica, TAMANO_TABLA_POR_DEFECTO);
    }

    public PredictorSaltos(ConfiguracionProcesador.PoliticaPrediccion politica, int tamanoTabla) {
        this.politica = politica;
        this.tamanoTabla = BranchTargetBuffer.ajustarPotenciaDeDos(tamanoTabla);
        this.mascara = this.tamanoTabla - 1;
        this.tablaLocal = new int[this.tamanoTabla];
        this.tablaGlobal = new int[this.tamanoTabla];
        this.selectorTorneo = new int[this.tamanoTabla];

        if (politica == ConfiguracionProcesador.PoliticaPrediccion.DINAMICA_1BIT) {
            Arrays.fill(tablaLocal, 0);
        } else {
            // Contadores de 2 bits inicializados en 01 (Débilmente No Tomado)
            Arrays.fill(tablaLocal, 1);
            Arrays.fill(tablaGlobal, 1);
            Arrays.fill(selectorTorneo, 1); // 0,1 => local ; 2,3 => gshare
        }
    }

    public boolean predecir(int pc) {
        return switch (politica) {
            case SIEMPRE_NO_TOMADO -> false;
            case SIEMPRE_TOMADO -> true;
            case DINAMICA_1BIT -> tablaLocal[idxLocal(pc)] == 1;
            case DINAMICA_2BIT -> tablaLocal[idxLocal(pc)] >= 2;
            case GSHARE -> tablaGlobal[idxGshare(pc)] >= 2;
            case CORRELACIONADO -> tablaGlobal[idxCorrelacionado(pc)] >= 2;
            case TORNEO -> {
                boolean predLocal = tablaLocal[idxLocal(pc)] >= 2;
                boolean predGlobal = tablaGlobal[idxGshare(pc)] >= 2;
                yield selectorTorneo[idxLocal(pc)] >= 2 ? predGlobal : predLocal;
            }
        };
    }

    public void actualizar(int pc, boolean predicho, boolean realTomado) {
        pcsObservados.add(pc);
        prediccionesTotales++;
        if (predicho == realTomado) {
            aciertos++;
        } else {
            fallos++;
        }

        int iLocal = idxLocal(pc);
        int iGshare = idxGshare(pc);
        int iCorr = idxCorrelacionado(pc);

        switch (politica) {
            case DINAMICA_1BIT -> tablaLocal[iLocal] = realTomado ? 1 : 0;
            case DINAMICA_2BIT -> tablaLocal[iLocal] = saturar2Bits(tablaLocal[iLocal], realTomado);
            case GSHARE -> {
                tablaGlobal[iGshare] = saturar2Bits(tablaGlobal[iGshare], realTomado);
                actualizarGhr(realTomado);
            }
            case CORRELACIONADO -> {
                tablaGlobal[iCorr] = saturar2Bits(tablaGlobal[iCorr], realTomado);
                actualizarGhr(realTomado);
            }
            case TORNEO -> {
                boolean predLocal = tablaLocal[iLocal] >= 2;
                boolean predGlobal = tablaGlobal[iGshare] >= 2;
                if (predLocal != predGlobal) {
                    boolean globalAcertado = (predGlobal == realTomado);
                    selectorTorneo[iLocal] = saturar2Bits(selectorTorneo[iLocal], globalAcertado);
                }
                tablaLocal[iLocal] = saturar2Bits(tablaLocal[iLocal], realTomado);
                tablaGlobal[iGshare] = saturar2Bits(tablaGlobal[iGshare], realTomado);
                actualizarGhr(realTomado);
            }
            default -> { /* Estática: no cambia estado */ }
        }
    }

    private void actualizarGhr(boolean realTomado) {
        ghr = ((ghr << 1) | (realTomado ? 1 : 0)) & mascara;
    }

    private int idxLocal(int pc) {
        return (pc >>> 2) & mascara;
    }

    private int idxGshare(int pc) {
        return ((pc >>> 2) ^ ghr) & mascara;
    }

    private int idxCorrelacionado(int pc) {
        int bitsTabla = Integer.numberOfTrailingZeros(tamanoTabla);
        int bitsHistoria = Math.max(1, bitsTabla / 2);
        int bitsPc = bitsTabla - bitsHistoria;
        int mascaraHist = (1 << bitsHistoria) - 1;
        int mascaraPc = (1 << bitsPc) - 1;
        return (((ghr & mascaraHist) << bitsPc) | ((pc >>> 2) & mascaraPc)) & mascara;
    }

    private static int saturar2Bits(int estado, boolean incrementar) {
        return incrementar ? Math.min(3, estado + 1) : Math.max(0, estado - 1);
    }

    public String estadoTexto(int pc) {
        return switch (politica) {
            case SIEMPRE_NO_TOMADO -> "ESTATICO_NO_TOMADO";
            case SIEMPRE_TOMADO -> "ESTATICO_TOMADO";
            case DINAMICA_1BIT -> tablaLocal[idxLocal(pc)] == 1 ? "1 (TOMADO)" : "0 (NO_TOMADO)";
            case DINAMICA_2BIT -> describir2Bits(tablaLocal[idxLocal(pc)]);
            case GSHARE -> "GHR=" + ghr + " | " + describir2Bits(tablaGlobal[idxGshare(pc)]);
            case CORRELACIONADO -> "GHR=" + ghr + " | " + describir2Bits(tablaGlobal[idxCorrelacionado(pc)]);
            case TORNEO -> "Sel=" + (selectorTorneo[idxLocal(pc)] >= 2 ? "GSHARE" : "LOCAL")
                    + " | L:" + describir2Bits(tablaLocal[idxLocal(pc)])
                    + " | G:" + describir2Bits(tablaGlobal[idxGshare(pc)]);
        };
    }

    private static String describir2Bits(int estado) {
        return switch (estado) {
            case 0 -> "00 (Fuertemente No Tomado)";
            case 1 -> "01 (Débilmente No Tomado)";
            case 2 -> "10 (Débilmente Tomado)";
            default -> "11 (Fuertemente Tomado)";
        };
    }

    public Map<String, String> snapshotTabla() {
        Map<String, String> res = new LinkedHashMap<>();
        for (Integer pc : pcsObservados) {
            res.put("PC=" + pc + " [idx=" + idxLocal(pc) + "]", estadoTexto(pc));
        }
        return res;
    }

    public ConfiguracionProcesador.PoliticaPrediccion getPolitica() { return politica; }
    public int getTamanoTabla() { return tamanoTabla; }
    public int getGhr() { return ghr; }
    public int getPrediccionesTotales() { return prediccionesTotales; }
    public int getAciertos() { return aciertos; }
    public int getFallos() { return fallos; }

    public double precisionPorcentaje() {
        return prediccionesTotales == 0 ? 100.0 : Math.round(10000.0 * aciertos / prediccionesTotales) / 100.0;
    }

    public record EstadoInterno(
            int[] tablaLocal,
            int[] tablaGlobal,
            int[] selectorTorneo,
            int ghr,
            Set<Integer> pcsObservados,
            int prediccionesTotales,
            int aciertos,
            int fallos) {}

    public EstadoInterno capturarEstado() {
        return new EstadoInterno(
                tablaLocal.clone(),
                tablaGlobal.clone(),
                selectorTorneo.clone(),
                ghr,
                new LinkedHashSet<>(pcsObservados),
                prediccionesTotales,
                aciertos,
                fallos);
    }

    public void restaurarEstado(EstadoInterno e) {
        if (e == null) return;
        System.arraycopy(e.tablaLocal(), 0, this.tablaLocal, 0, this.tablaLocal.length);
        System.arraycopy(e.tablaGlobal(), 0, this.tablaGlobal, 0, this.tablaGlobal.length);
        System.arraycopy(e.selectorTorneo(), 0, this.selectorTorneo, 0, this.selectorTorneo.length);
        this.ghr = e.ghr();
        this.pcsObservados.clear();
        this.pcsObservados.addAll(e.pcsObservados());
        this.prediccionesTotales = e.prediccionesTotales();
        this.aciertos = e.aciertos();
        this.fallos = e.fallos();
    }
}
