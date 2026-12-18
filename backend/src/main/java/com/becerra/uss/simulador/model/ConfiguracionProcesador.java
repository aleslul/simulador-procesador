package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.exception.SolicitudInvalidaException;

import java.util.Locale;

/**
 * Parámetros configurables del procesador MIPS-32 para comparar escenarios.
 */
public record ConfiguracionProcesador(
        ModoPipeline modo,
        boolean forwardingHabilitado,
        boolean deteccionRiesgosHabilitada,
        PoliticaPrediccion prediccionSaltos,
        boolean resolucionSaltoEnId,
        boolean memoriaUnificada,
        boolean escrituraMediaCiclo,
        TipoControl tipoUnidadControl,
        int tamMemoriaDatosPalabras,
        boolean delaySlotHabilitado,
        boolean btbHabilitada,
        int tamanoTablaPredictor,
        boolean mapaMemoriaEstandar,
        ConfiguracionCache cacheInstrucciones,
        ConfiguracionCache cacheDatos) {

    public static final int MAX_PALABRAS_MEMORIA = 65_536;

    public enum ModoPipeline {
        SIN_PIPELINE("Sin Pipeline (Secuencial 5 ciclos/inst)"),
        PIPELINE("Pipeline 5 Etapas (IF-ID-EX-MEM-WB)"),
        MONOCICLO("Monociclo (1 ciclo largo/inst)"),
        MULTICICLO("Multiciclo (3-5 ciclos según instrucción)");

        private final String descripcion;
        ModoPipeline(String descripcion) { this.descripcion = descripcion; }
        public String getDescripcion() { return descripcion; }

        public static ModoPipeline desdeTexto(String texto) {
            if (texto == null || texto.isBlank()) return PIPELINE;
            String n = texto.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z]+", "_");
            for (ModoPipeline m : values()) {
                if (m.name().equals(n)) return m;
            }
            throw new SolicitudInvalidaException("MODO_INVALIDO",
                    "Modo desconocido: '" + texto + "'. Valores válidos: SIN_PIPELINE, PIPELINE, MONOCICLO, MULTICICLO.");
        }
    }

    public enum PoliticaPrediccion {
        SIEMPRE_NO_TOMADO("Estática: Siempre No Tomado"),
        SIEMPRE_TOMADO("Estática: Siempre Tomado"),
        DINAMICA_1BIT("Dinámica: Predictor de 1 bit"),
        DINAMICA_2BIT("Dinámica: Contador saturado de 2 bits"),
        GSHARE("Dinámica: gshare (GHR XOR PC)"),
        CORRELACIONADO("Dinámica: Predictor correlacionado (m,2)"),
        TORNEO("Dinámica: Predictor de torneo (Local vs gshare)");

        private final String descripcion;
        PoliticaPrediccion(String descripcion) { this.descripcion = descripcion; }
        public String getDescripcion() { return descripcion; }

        public static PoliticaPrediccion desdeTexto(String texto) {
            if (texto == null || texto.isBlank()) return SIEMPRE_NO_TOMADO;
            String n = texto.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
            for (PoliticaPrediccion p : values()) {
                if (p.name().equals(n)) return p;
            }
            throw new SolicitudInvalidaException("PREDICCION_INVALIDA",
                    "Política desconocida: '" + texto + "'. Valores: SIEMPRE_NO_TOMADO, SIEMPRE_TOMADO, DINAMICA_1BIT, DINAMICA_2BIT, GSHARE, CORRELACIONADO, TORNEO.");
        }
    }

    public enum TipoControl {
        CABLEADA("Cableada (Hardwired - Lógica combinacional rápida)"),
        MICROPROGRAMADA("Microprogramada (Memoria de control ROM - Secuenciador)");

        private final String descripcion;
        TipoControl(String descripcion) { this.descripcion = descripcion; }
        public String getDescripcion() { return descripcion; }

        public static TipoControl desdeTexto(String texto) {
            if (texto == null || texto.isBlank()) return CABLEADA;
            String n = texto.trim().toUpperCase(Locale.ROOT);
            for (TipoControl t : values()) {
                if (t.name().equals(n)) return t;
            }
            throw new SolicitudInvalidaException("CONTROL_INVALIDO",
                    "Tipo de control desconocido: '" + texto + "'. Valores: CABLEADA, MICROPROGRAMADA.");
        }
    }

    public ConfiguracionProcesador {
        if (tamMemoriaDatosPalabras < 8 || tamMemoriaDatosPalabras > MAX_PALABRAS_MEMORIA) {
            throw new SolicitudInvalidaException("CONFIGURACION_INVALIDA",
                    "tamMemoriaDatosPalabras debe estar entre 8 y " + MAX_PALABRAS_MEMORIA + ".");
        }
        if (tamanoTablaPredictor < 4 || tamanoTablaPredictor > 1024) {
            throw new SolicitudInvalidaException("CONFIGURACION_INVALIDA",
                    "tamanoTablaPredictor debe estar entre 4 y 1024.");
        }
        if (cacheInstrucciones == null) cacheInstrucciones = ConfiguracionCache.deshabilitada();
        if (cacheDatos == null) cacheDatos = ConfiguracionCache.deshabilitada();
    }

    /** Constructor retrocompatible de 13 parámetros. */
    public ConfiguracionProcesador(
            ModoPipeline modo,
            boolean forwardingHabilitado,
            boolean deteccionRiesgosHabilitada,
            PoliticaPrediccion prediccionSaltos,
            boolean resolucionSaltoEnId,
            boolean memoriaUnificada,
            boolean escrituraMediaCiclo,
            TipoControl tipoUnidadControl,
            int tamMemoriaDatosPalabras,
            boolean delaySlotHabilitado,
            boolean btbHabilitada,
            int tamanoTablaPredictor,
            boolean mapaMemoriaEstandar) {
        this(modo, forwardingHabilitado, deteccionRiesgosHabilitada, prediccionSaltos,
                resolucionSaltoEnId, memoriaUnificada, escrituraMediaCiclo, tipoUnidadControl,
                tamMemoriaDatosPalabras, delaySlotHabilitado, btbHabilitada, tamanoTablaPredictor,
                mapaMemoriaEstandar, ConfiguracionCache.deshabilitada(), ConfiguracionCache.deshabilitada());
    }

    /** Constructor retrocompatible de 9 parámetros. */
    public ConfiguracionProcesador(
            ModoPipeline modo,
            boolean forwardingHabilitado,
            boolean deteccionRiesgosHabilitada,
            PoliticaPrediccion prediccionSaltos,
            boolean resolucionSaltoEnId,
            boolean memoriaUnificada,
            boolean escrituraMediaCiclo,
            TipoControl tipoUnidadControl,
            int tamMemoriaDatosPalabras) {
        this(modo, forwardingHabilitado, deteccionRiesgosHabilitada, prediccionSaltos,
                resolucionSaltoEnId, memoriaUnificada, escrituraMediaCiclo, tipoUnidadControl,
                tamMemoriaDatosPalabras, false, false, PredictorSaltos.TAMANO_TABLA_POR_DEFECTO, false);
    }

    public static ConfiguracionProcesador porDefecto() {
        return new ConfiguracionProcesador(
                ModoPipeline.PIPELINE,
                true,
                true,
                PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false,
                false,
                true,
                TipoControl.CABLEADA,
                64,
                false,
                false,
                PredictorSaltos.TAMANO_TABLA_POR_DEFECTO,
                false
        );
    }
}
