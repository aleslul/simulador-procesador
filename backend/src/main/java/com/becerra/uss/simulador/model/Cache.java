package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.model.ConfiguracionCache.PoliticaEscritura;
import com.becerra.uss.simulador.model.ConfiguracionCache.PoliticaReemplazo;

/**
 * Simulador de caché L1 configurable: mapeo directo o asociativa por conjuntos,
 * políticas LRU/FIFO y Write-Through/Write-Back (4.1).
 */
public final class Cache {

    private static final class Linea {
        boolean valido;
        boolean dirty;
        int tag;
        long ultimoUso;
        long ordenInsercion;

        Linea copiar() {
            Linea c = new Linea();
            c.valido = this.valido;
            c.dirty = this.dirty;
            c.tag = this.tag;
            c.ultimoUso = this.ultimoUso;
            c.ordenInsercion = this.ordenInsercion;
            return c;
        }
    }

    public record ResultadoAcceso(boolean hit, int ciclosPenalizacion, boolean writeBack) {}

    public record Snapshot(
            String nombre,
            boolean habilitada,
            int tamanoBytes,
            int tamanoBloqueBytes,
            int asociatividad,
            String politicaReemplazo,
            String politicaEscritura,
            int penalizacionFalloCiclos,
            int accesos,
            int aciertos,
            int fallos,
            double tasaAciertosPorcentaje,
            int writeBacks,
            int ciclosStallTotales) {}

    public record EstadoInterno(
            Linea[][] conjuntos,
            long relojUso,
            int accesos,
            int aciertos,
            int fallos,
            int writeBacks,
            int ciclosStallTotales) {}

    private final String nombre;
    private final ConfiguracionCache config;
    private final int numConjuntos;
    private final int bitsOffset;
    private final int bitsIndice;
    private final Linea[][] conjuntos;

    private long relojUso = 0;
    private int accesos = 0;
    private int aciertos = 0;
    private int fallos = 0;
    private int writeBacks = 0;
    private int ciclosStallTotales = 0;

    public Cache(String nombre, ConfiguracionCache config) {
        this.nombre = nombre;
        this.config = config != null ? config : ConfiguracionCache.deshabilitada();
        int numBloques = this.config.tamanoBytes() / this.config.tamanoBloqueBytes();
        this.numConjuntos = Math.max(1, numBloques / this.config.asociatividad());
        this.bitsOffset = Integer.numberOfTrailingZeros(this.config.tamanoBloqueBytes());
        this.bitsIndice = Integer.numberOfTrailingZeros(this.numConjuntos);
        this.conjuntos = new Linea[this.numConjuntos][this.config.asociatividad()];
        for (int s = 0; s < this.numConjuntos; s++) {
            for (int w = 0; w < this.config.asociatividad(); w++) {
                this.conjuntos[s][w] = new Linea();
            }
        }
    }

    public boolean estaHabilitada() {
        return config.habilitada();
    }

    public ResultadoAcceso acceder(int direccionBytes, boolean esEscritura) {
        if (!config.habilitada()) {
            return new ResultadoAcceso(true, 0, false);
        }
        accesos++;
        relojUso++;

        int dirBloque = direccionBytes >>> bitsOffset;
        int indice = dirBloque & (numConjuntos - 1);
        int tag = dirBloque >>> bitsIndice;
        Linea[] vias = conjuntos[indice];

        // Buscar acierto (Hit)
        for (Linea linea : vias) {
            if (linea.valido && linea.tag == tag) {
                aciertos++;
                linea.ultimoUso = relojUso;
                if (esEscritura && config.politicaEscritura() == PoliticaEscritura.WRITE_BACK) {
                    linea.dirty = true;
                }
                return new ResultadoAcceso(true, 0, false);
            }
        }

        // Fallo (Miss)
        fallos++;
        Linea victima = seleccionarVictima(vias);
        boolean wb = false;
        if (victima.valido && victima.dirty && config.politicaEscritura() == PoliticaEscritura.WRITE_BACK) {
            writeBacks++;
            wb = true;
        }
        victima.valido = true;
        victima.tag = tag;
        victima.dirty = esEscritura && config.politicaEscritura() == PoliticaEscritura.WRITE_BACK;
        victima.ultimoUso = relojUso;
        victima.ordenInsercion = relojUso;

        int pen = config.penalizacionFalloCiclos();
        ciclosStallTotales += pen;
        return new ResultadoAcceso(false, pen, wb);
    }

    private Linea seleccionarVictima(Linea[] vias) {
        for (Linea l : vias) {
            if (!l.valido) return l;
        }
        Linea mejor = vias[0];
        for (int i = 1; i < vias.length; i++) {
            if (config.politicaReemplazo() == PoliticaReemplazo.FIFO) {
                if (vias[i].ordenInsercion < mejor.ordenInsercion) {
                    mejor = vias[i];
                }
            } else {
                if (vias[i].ultimoUso < mejor.ultimoUso) {
                    mejor = vias[i];
                }
            }
        }
        return mejor;
    }

    public double tasaAciertosPorcentaje() {
        return accesos == 0 ? 100.0 : Math.round(10000.0 * aciertos / accesos) / 100.0;
    }

    public int getAccesos() { return accesos; }
    public int getAciertos() { return aciertos; }
    public int getFallos() { return fallos; }
    public int getWriteBacks() { return writeBacks; }
    public int getCiclosStallTotales() { return ciclosStallTotales; }

    public Snapshot snapshot() {
        return new Snapshot(
                nombre,
                config.habilitada(),
                config.tamanoBytes(),
                config.tamanoBloqueBytes(),
                config.asociatividad(),
                config.politicaReemplazo().name(),
                config.politicaEscritura().name(),
                config.penalizacionFalloCiclos(),
                accesos,
                aciertos,
                fallos,
                tasaAciertosPorcentaje(),
                writeBacks,
                ciclosStallTotales
        );
    }

    public EstadoInterno capturarEstado() {
        Linea[][] copia = new Linea[conjuntos.length][];
        for (int s = 0; s < conjuntos.length; s++) {
            copia[s] = new Linea[conjuntos[s].length];
            for (int w = 0; w < conjuntos[s].length; w++) {
                copia[s][w] = conjuntos[s][w].copiar();
            }
        }
        return new EstadoInterno(copia, relojUso, accesos, aciertos, fallos, writeBacks, ciclosStallTotales);
    }

    public void restaurarEstado(EstadoInterno estado) {
        if (estado == null) return;
        for (int s = 0; s < conjuntos.length; s++) {
            for (int w = 0; w < conjuntos[s].length; w++) {
                conjuntos[s][w] = estado.conjuntos()[s][w].copiar();
            }
        }
        this.relojUso = estado.relojUso();
        this.accesos = estado.accesos();
        this.aciertos = estado.aciertos();
        this.fallos = estado.fallos();
        this.writeBacks = estado.writeBacks();
        this.ciclosStallTotales = estado.ciclosStallTotales();
    }
}
