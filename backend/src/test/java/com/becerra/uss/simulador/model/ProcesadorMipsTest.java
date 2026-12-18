package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.DTO.FilaEspacioTiempo;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.ModoPipeline;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.PoliticaPrediccion;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.TipoControl;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProcesadorMipsTest {

    private static EstadoSimulacionDTO ejecutarHastaFin(ProcesadorMips cpu, int maxCiclos) {
        int c = 0;
        while (!cpu.isFinalizado() && c < maxCiclos) {
            cpu.avanzarCiclo();
            c++;
        }
        return cpu.estadoActual();
    }

    @Test
    void basicoSinRiesgos_25CiclosSinPipelineVs9CiclosPipeline() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.basicoSinRiesgos());

        ConfiguracionProcesador cfgSeq = new ConfiguracionProcesador(
                ModoPipeline.SIN_PIPELINE, false, false, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64);
        ProcesadorMips cpuSeq = new ProcesadorMips(cfgSeq, prog);
        EstadoSimulacionDTO estSeq = ejecutarHastaFin(cpuSeq, 100);

        assertTrue(estSeq.finalizado());
        assertNull(estSeq.error());
        assertEquals(25, estSeq.ciclosReloj());
        assertEquals(5, estSeq.instruccionesCompletadas());
        assertEquals(15, estSeq.bancoRegistros().get("$t0"));
        assertEquals(17, estSeq.bancoRegistros().get("$t1"));
        assertEquals(10 & 20, estSeq.bancoRegistros().get("$t2"));
        assertEquals(5 | 3, estSeq.bancoRegistros().get("$t3"));
        assertEquals(42, estSeq.bancoRegistros().get("$t4"));

        ProcesadorMips cpuPipe = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), prog);
        EstadoSimulacionDTO estPipe = ejecutarHastaFin(cpuPipe, 100);

        assertTrue(estPipe.finalizado());
        assertNull(estPipe.error());
        assertEquals(9, estPipe.ciclosReloj());
        assertEquals(5, estPipe.instruccionesCompletadas());
        assertEquals(estSeq.bancoRegistros(), estPipe.bancoRegistros());
    }

    @Test
    void riesgoLoadUse_10CiclosYReordenado_9Ciclos() {
        ProgramaEnsamblado progLu = Ensamblador.ensamblar(ProgramaPorDefecto.riesgoLoadUse());
        ProcesadorMips cpuLu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), progLu);
        EstadoSimulacionDTO estLu = ejecutarHastaFin(cpuLu, 100);

        assertTrue(estLu.finalizado());
        assertEquals(10, estLu.ciclosReloj());
        assertEquals(1, estLu.burbujasTotales());
        assertEquals(15 + 7 - 3, estLu.memoriaDatos()[1]); // MEM[4] = 19

        ProgramaEnsamblado progReord = Ensamblador.ensamblar(ProgramaPorDefecto.loadUseReordenado());
        ProcesadorMips cpuReord = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), progReord);
        EstadoSimulacionDTO estReord = ejecutarHastaFin(cpuReord, 100);

        assertTrue(estReord.finalizado());
        assertEquals(9, estReord.ciclosReloj());
        assertEquals(0, estReord.burbujasTotales());
        assertEquals(estLu.memoriaDatos()[1], estReord.memoriaDatos()[1]);
    }

    @Test
    void riesgoControlBucle_suma10ConTodosLosPredictores() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.riesgoControlBucle());

        for (PoliticaPrediccion pol : PoliticaPrediccion.values()) {
            for (boolean saltoEnId : new boolean[]{false, true}) {
                ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                        ModoPipeline.PIPELINE, true, true, pol, saltoEnId, false, true, TipoControl.CABLEADA, 64);
                ProcesadorMips cpu = new ProcesadorMips(cfg, prog);
                EstadoSimulacionDTO est = ejecutarHastaFin(cpu, 200);

                assertTrue(est.finalizado(), "No terminó con " + pol + " saltoEnId=" + saltoEnId);
                assertNull(est.error());
                assertEquals(10, est.memoriaDatos()[0], "Suma incorrecta con " + pol + " saltoEnId=" + saltoEnId);
            }
        }
    }

    @Test
    void riesgoEstructural_insertaStallsConMemoriaUnificada() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.riesgoEstructural());
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, true, true, TipoControl.CABLEADA, 64);
        ProcesadorMips cpu = new ProcesadorMips(cfg, prog);
        EstadoSimulacionDTO est = ejecutarHastaFin(cpu, 100);

        assertTrue(est.finalizado());
        assertTrue(est.riesgosEstructurales() > 0);
        assertEquals(60, est.memoriaDatos()[3]); // MEM[12] = 10 + 20 + 30
    }

    @Test
    void error1_1_forwardingConEscrituraMediaCicloFalseLeeValorCorrectoDistancia3() {
        // Distancia 3 entre ADD $t0 y SUB $t1: cuando SUB está en ID, ADD está en WB
        String src = String.join("\n",
                ".REG $s0 10",
                ".REG $s1 5",
                ".REG $s2 3",
                ".REG $t0 999",
                "ADD $t0, $s0, $s1",
                "NOP",
                "NOP",
                "SUB $t1, $t0, $s2"
        );
        ProgramaEnsamblado prog = Ensamblador.ensamblar(src);
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, false, TipoControl.CABLEADA, 64);
        ProcesadorMips cpu = new ProcesadorMips(cfg, prog);
        EstadoSimulacionDTO est = ejecutarHastaFin(cpu, 100);

        assertTrue(est.finalizado());
        assertEquals(15, est.bancoRegistros().get("$t0"));
        assertEquals(12, est.bancoRegistros().get("$t1"), "SUB debe leer 15 por forwarding WB->ID, no el valor obsoleto 999");
        assertTrue(est.forwardingsTotales() >= 1);
    }

    @Test
    void error1_1_beqResueltoEnIdConEscrituraMediaCicloFalseLeeValorCorrecto() {
        String src = String.join("\n",
                ".REG $s0 5",
                ".REG $s1 5",
                ".REG $t0 0",
                "ADD $t0, $s0, $s1",
                "NOP",
                "NOP",
                "BEQ $t0, $s0, NO_DEBE_SALTAR",
                "ADDI $t2, $zero, 77",
                "NO_DEBE_SALTAR: ADDI $t3, $zero, 1"
        );
        ProgramaEnsamblado prog = Ensamblador.ensamblar(src);
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                true, false, false, TipoControl.CABLEADA, 64);
        ProcesadorMips cpu = new ProcesadorMips(cfg, prog);
        EstadoSimulacionDTO est = ejecutarHastaFin(cpu, 100);

        assertEquals(10, est.bancoRegistros().get("$t0"));
        assertEquals(77, est.bancoRegistros().get("$t2"), "BEQ en ID debe leer $t0=10 (no igual a 5)");
    }

    @Test
    void error1_2_forwardingExMemDesdeLwNoEnviaDireccionComoDato() {
        // Sin detección de riesgos pero con forwarding activo: LW en EX/MEM NO debe adelantar la dirección 8 como dato
        String src = String.join("\n",
                ".DATO 8 42",
                ".REG $t0 100",
                "LW $t0, 8($zero)",
                "ADD $t1, $t0, $zero"
        );
        ProgramaEnsamblado prog = Ensamblador.ensamblar(src);
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, true, false, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64);
        ProcesadorMips cpu = new ProcesadorMips(cfg, prog);
        List<String> todosEventos = new ArrayList<>();
        while (!cpu.isFinalizado()) {
            EstadoSimulacionDTO e = cpu.ejecutarCiclo();
            todosEventos.addAll(e.eventosCiclo());
        }
        EstadoSimulacionDTO est = cpu.estadoActual();

        assertNotEquals(8, est.bancoRegistros().get("$t1"), "No debe adelantarse la dirección de LW (8) como dato");
        assertEquals(100, est.bancoRegistros().get("$t1"), "Sin stall ni dato listo, debe conservar el valor previo del registro (100)");
        assertTrue(cpu.getRawNoResueltos() >= 1);
        assertTrue(todosEventos.stream().anyMatch(ev -> ev.contains("RAW no resuelto")));
    }

    @Test
    void error1_3_modoObservacionDetectaRawSinForwardingNiDeteccion() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.riesgoDatosRaw());
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, false, false, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64);
        ProcesadorMips cpu = new ProcesadorMips(cfg, prog);
        List<String> eventos = new ArrayList<>();
        while (!cpu.isFinalizado()) {
            eventos.addAll(cpu.ejecutarCiclo().eventosCiclo());
        }

        assertEquals(0, cpu.getBurbujasTotales());
        assertTrue(cpu.getRawNoResueltos() > 0);
        assertTrue(eventos.stream().anyMatch(ev -> ev.contains("RAW no resuelto")));
    }

    @Test
    void error1_5_contadorFlushesCoincideExactamenteConDiagramaEspacioTiempo() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.riesgoControlBucle());
        for (boolean saltoEnId : new boolean[]{false, true}) {
            ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                    ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                    saltoEnId, false, true, TipoControl.CABLEADA, 64);
            ProcesadorMips cpu = new ProcesadorMips(cfg, prog);
            EstadoSimulacionDTO est = ejecutarHastaFin(cpu, 200);

            long flushesEnDiagrama = 0;
            for (FilaEspacioTiempo fila : est.diagramaEspacioTiempo()) {
                for (String etapa : fila.getCiclos()) {
                    if ("FLUSH".equals(etapa)) {
                        flushesEnDiagrama++;
                    }
                }
            }
            assertEquals(est.flushesTotales(), flushesEnDiagrama,
                    "flushesTotales debe coincidir con las celdas FLUSH del diagrama (saltoEnId=" + saltoEnId + ")");
        }
    }

    @Test
    void error1_10_excepcionEnMemEsPrecisaYNoEscribeWbDelMismoCiclo() {
        // Instrucción 1 (ADDI) estará en WB el mismo ciclo en que instrucción 2 (LW con dirección 2 no alineada) está en MEM
        String src = String.join("\n",
                ".REG $t0 0",
                "ADDI $t0, $zero, 55",
                "LW $t1, 2($zero)"
        );
        ProgramaEnsamblado prog = Ensamblador.ensamblar(src);
        ProcesadorMips cpu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), prog);
        EstadoSimulacionDTO est = ejecutarHastaFin(cpu, 50);

        assertTrue(est.finalizado());
        assertNotNull(est.error());
        assertTrue(est.error().contains("DIRECCION_NO_ALINEADA"));
        assertEquals(0, est.bancoRegistros().get("$t0"), "WB del mismo ciclo que falla MEM no debe escribir $t0");
        assertEquals(0, est.instruccionesCompletadas(), "WB del mismo ciclo que falla MEM no debe contarse como completada");
    }

    @Test
    void error1_11_sinPipelineMuestraSenalesEnIdYNoUsaHackDeReloj() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar("ADDI $t0, $zero, 7");
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.SIN_PIPELINE, false, false, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64);
        ProcesadorMips cpu = new ProcesadorMips(cfg, prog);

        EstadoSimulacionDTO c1 = cpu.ejecutarCiclo(); // IF
        assertEquals(1, c1.ciclosReloj());

        EstadoSimulacionDTO c2 = cpu.ejecutarCiclo(); // ID
        assertEquals(2, c2.ciclosReloj());
        assertTrue(c2.datapath().senalesActivas().regWrite(), "En ID deben mostrarse las señales decodificadas de ADDI");
        assertTrue(c2.datapath().senalesActivas().aluSrc());

        ejecutarHastaFin(cpu, 10);
        assertEquals(5, cpu.getCiclosReloj());
        assertTrue(cpu.isFinalizado());
    }

    @Test
    void error1_9_historialDiagramaAcotadoYAvanceRapido() {
        String src = String.join("\n",
                ".REG $t0 500",
                ".REG $t1 1",
                "LOOP: SUB $t0, $t0, $t1",
                "BNE $t0, $zero, LOOP"
        );
        ProgramaEnsamblado prog = Ensamblador.ensamblar(src);
        ProcesadorMips cpu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), prog, true, 50);
        long inicio = System.nanoTime();
        ejecutarHastaFin(cpu, 5000);
        long duracionMs = (System.nanoTime() - inicio) / 1_000_000L;

        assertTrue(cpu.isFinalizado());
        assertTrue(cpu.getHistorialDiagramaSize() <= 50, "El historial del diagrama debe respetar el límite configurado");
        assertTrue(duracionMs < 2000, "La ejecución de ~2000 ciclos debe ser rápida (" + duracionMs + " ms)");
    }
}
