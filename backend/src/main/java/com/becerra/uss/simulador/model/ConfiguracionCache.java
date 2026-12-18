package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.exception.SolicitudInvalidaException;

/**
 * Configuración de una memoria caché L1 (instrucciones o datos) (4.1).
 */
public record ConfiguracionCache(
        boolean habilitada,
        int tamanoBytes,
        int tamanoBloqueBytes,
        int asociatividad,
        PoliticaReemplazo politicaReemplazo,
        PoliticaEscritura politicaEscritura,
        int penalizacionFalloCiclos) {

    public enum PoliticaReemplazo {
        LRU,
        FIFO
    }

    public enum PoliticaEscritura {
        WRITE_THROUGH,
        WRITE_BACK
    }

    public ConfiguracionCache {
        if (tamanoBloqueBytes < 4 || (tamanoBloqueBytes & (tamanoBloqueBytes - 1)) != 0) {
            throw new SolicitudInvalidaException("CACHE_INVALIDA",
                    "tamanoBloqueBytes debe ser potencia de 2 y >= 4.");
        }
        if (tamanoBytes < tamanoBloqueBytes || (tamanoBytes & (tamanoBytes - 1)) != 0) {
            throw new SolicitudInvalidaException("CACHE_INVALIDA",
                    "tamanoBytes debe ser potencia de 2 y >= tamanoBloqueBytes.");
        }
        int numBloques = tamanoBytes / tamanoBloqueBytes;
        if (asociatividad < 1 || asociatividad > numBloques || (asociatividad & (asociatividad - 1)) != 0) {
            throw new SolicitudInvalidaException("CACHE_INVALIDA",
                    "asociatividad debe ser potencia de 2 entre 1 y " + numBloques + ".");
        }
        if (penalizacionFalloCiclos < 1 || penalizacionFalloCiclos > 100) {
            throw new SolicitudInvalidaException("CACHE_INVALIDA",
                    "penalizacionFalloCiclos debe estar entre 1 y 100.");
        }
        if (politicaReemplazo == null) politicaReemplazo = PoliticaReemplazo.LRU;
        if (politicaEscritura == null) politicaEscritura = PoliticaEscritura.WRITE_BACK;
    }

    public static ConfiguracionCache deshabilitada() {
        return new ConfiguracionCache(false, 256, 16, 1, PoliticaReemplazo.LRU, PoliticaEscritura.WRITE_BACK, 4);
    }

    public static ConfiguracionCache porDefectoHabilitada() {
        return new ConfiguracionCache(true, 256, 16, 2, PoliticaReemplazo.LRU, PoliticaEscritura.WRITE_BACK, 4);
    }
}
