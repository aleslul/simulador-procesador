package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.model.ConfiguracionCache.PoliticaEscritura;
import com.becerra.uss.simulador.model.ConfiguracionCache.PoliticaReemplazo;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.ModoPipeline;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.PoliticaPrediccion;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.TipoControl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CacheTest {

    @Test
    void mapeoDirectoVsAsociativa2Vias_eliminaFallosPorConflicto() {
        // 32 bytes totales, bloque 16 bytes -> 2 bloques totales.
        // Mapeo directo (2 conjuntos x 1 vía): dir 0 y dir 32 mapean al mismo conjunto 0 -> thrashing!
        Cache directa = new Cache("D-Directa", new ConfiguracionCache(
                true, 32, 16, 1, PoliticaReemplazo.LRU, PoliticaEscritura.WRITE_BACK, 4));
        // Asociativa 2 vías (1 conjunto x 2 vías): dir 0 y dir 32 conviven sin conflicto!
        Cache asociativa = new Cache("D-2Vias", new ConfiguracionCache(
                true, 32, 16, 2, PoliticaReemplazo.LRU, PoliticaEscritura.WRITE_BACK, 4));

        int[] accesos = {0, 32, 0, 32, 0, 32};
        for (int dir : accesos) {
            directa.acceder(dir, false);
            asociativa.acceder(dir, false);
        }

        assertEquals(6, directa.getFallos());
        assertEquals(0, directa.getAciertos());
        assertEquals(2, asociativa.getFallos());
        assertEquals(4, asociativa.getAciertos());
    }

    @Test
    void lruVsFifoYWriteBack_contabilizaReemplazosYWriteBacks() {
        // 32 bytes, bloque 16 bytes, 2 vías (1 conjunto) -> caben 2 bloques (0 y 16)
        Cache lruWb = new Cache("LRU-WB", new ConfiguracionCache(
                true, 32, 16, 2, PoliticaReemplazo.LRU, PoliticaEscritura.WRITE_BACK, 4));
        Cache fifoWt = new Cache("FIFO-WT", new ConfiguracionCache(
                true, 32, 16, 2, PoliticaReemplazo.FIFO, PoliticaEscritura.WRITE_THROUGH, 4));

        lruWb.acceder(0, true);    // miss (dirty)
        lruWb.acceder(16, false);  // miss
        lruWb.acceder(0, false);   // hit (refresca 0 como más reciente en LRU)
        lruWb.acceder(32, false);  // miss -> desaloja 16 (no dirty) -> 0 writeBacks
        assertTrue(lruWb.acceder(0, false).hit());
        assertEquals(0, lruWb.getWriteBacks());

        // Ahora desalojamos 0 (dirty) cargando 48 y 64
        lruWb.acceder(48, false);  // desaloja 32
        Cache.ResultadoAcceso resWb = lruWb.acceder(64, false); // desaloja 0 (dirty!) -> writeBack = true
        assertTrue(resWb.writeBack());
        assertEquals(1, lruWb.getWriteBacks());

        // FIFO: acceder a 0 no cambia el orden de inserción, así que 32 desaloja 0
        fifoWt.acceder(0, true);   // miss
        fifoWt.acceder(16, false); // miss
        fifoWt.acceder(0, false);  // hit
        fifoWt.acceder(32, false); // miss -> desaloja 0 en FIFO
        assertFalse(fifoWt.acceder(0, false).hit());
        assertEquals(0, fifoWt.getWriteBacks());
    }

    @Test
    void pipelineConICacheYDCache_introduceStallsVariablesYRegistraMetricas() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.riesgoEstructural());
        ConfiguracionProcesador sinCache = ConfiguracionProcesador.porDefecto();
        ConfiguracionProcesador conCache = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64,
                false, false, 16, false,
                ConfiguracionCache.porDefectoHabilitada(),
                ConfiguracionCache.porDefectoHabilitada());

        ProcesadorMips cpuSin = new ProcesadorMips(sinCache, prog);
        while (!cpuSin.isFinalizado()) cpuSin.avanzarCiclo();

        ProcesadorMips cpuCon = new ProcesadorMips(conCache, prog);
        while (!cpuCon.isFinalizado()) cpuCon.avanzarCiclo();
        EstadoSimulacionDTO estCon = cpuCon.estadoActual();

        assertTrue(estCon.finalizado());
        assertEquals(60, estCon.memoriaDatos()[3]); // Mismo resultado funcional
        assertTrue(estCon.ciclosReloj() > cpuSin.getCiclosReloj(),
                "Los fallos fríos de I-Cache y D-Cache deben introducir ciclos de penalización");
        assertTrue(estCon.cacheInstrucciones().accesos() > 0);
        assertTrue(estCon.cacheInstrucciones().aciertos() > 0, "Localidad espacial debe producir hits en el bloque de 16 bytes");
        assertTrue(estCon.cacheDatos().accesos() >= 4);
        assertTrue(estCon.cacheDatos().aciertos() >= 2, "LW 0,4,8 y SW 12 comparten el mismo bloque de 16 bytes -> 1 miss y 3 hits");
    }
}
