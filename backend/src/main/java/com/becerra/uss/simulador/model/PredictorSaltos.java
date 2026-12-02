package com.becerra.uss.simulador.model;

import java.util.LinkedHashMap;
import java.util.Map;

public class PredictorSaltos {

    private final ConfiguracionProcesador.PoliticaPrediccion politica;
    private final Map<Integer, Integer> tablaEstados = new LinkedHashMap<>();
    private int prediccionesTotales;
    private int aciertos;
    private int fallos;

    public PredictorSaltos(ConfiguracionProcesador.PoliticaPrediccion politica) {
        this.politica = politica;
    }

    public boolean predecir(int pc) {
        return switch (politica) {
            case SIEMPRE_NO_TOMADO -> false;
            case SIEMPRE_TOMADO -> true;
            case DINAMICA_1BIT -> tablaEstados.getOrDefault(pc, 0) == 1;
            case DINAMICA_2BIT -> tablaEstados.getOrDefault(pc, 1) >= 2;
        };
    }

    public void actualizar(int pc, boolean predicho, boolean realTomado) {
        prediccionesTotales++;
        if (predicho == realTomado) {
            aciertos++;
        } else {
            fallos++;
        }

        switch (politica) {
            case DINAMICA_1BIT -> tablaEstados.put(pc, realTomado ? 1 : 0);
            case DINAMICA_2BIT -> {
                int estado = tablaEstados.getOrDefault(pc, 1);
                estado = realTomado ? Math.min(3, estado + 1) : Math.max(0, estado - 1);
                tablaEstados.put(pc, estado);
            }
            default -> { /* Estática: no cambia estado */ }
        }
    }

    public String estadoTexto(int pc) {
        return switch (politica) {
            case SIEMPRE_NO_TOMADO -> "ESTATICO_NO_TOMADO";
            case SIEMPRE_TOMADO -> "ESTATICO_TOMADO";
            case DINAMICA_1BIT -> tablaEstados.getOrDefault(pc, 0) == 1 ? "1 (TOMADO)" : "0 (NO_TOMADO)";
            case DINAMICA_2BIT -> switch (tablaEstados.getOrDefault(pc, 1)) {
                case 0 -> "00 (Fuertemente No Tomado)";
                case 1 -> "01 (Débilmente No Tomado)";
                case 2 -> "10 (Débilmente Tomado)";
                default -> "11 (Fuertemente Tomado)";
            };
        };
    }

    public Map<String, String> snapshotTabla() {
        Map<String, String> res = new LinkedHashMap<>();
        for (Integer pc : tablaEstados.keySet()) {
            res.put("PC=" + pc, estadoTexto(pc));
        }
        return res;
    }

    public ConfiguracionProcesador.PoliticaPrediccion getPolitica() { return politica; }
    public int getPrediccionesTotales() { return prediccionesTotales; }
    public int getAciertos() { return aciertos; }
    public int getFallos() { return fallos; }

    public double precisionPorcentaje() {
        return prediccionesTotales == 0 ? 100.0 : Math.round(10000.0 * aciertos / prediccionesTotales) / 100.0;
    }
}