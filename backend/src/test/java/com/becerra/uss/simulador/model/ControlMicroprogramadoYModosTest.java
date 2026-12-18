package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.ModoPipeline;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.PoliticaPrediccion;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.TipoControl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ControlMicroprogramadoYModosTest {

    private static EstadoSimulacionDTO correr(ProcesadorMips cpu, int max) {
        int c = 0;
        while (!cpu.isFinalizado() && c < max) {
            cpu.avanzarCiclo();
            c++;
        }
        return cpu.estadoActual();
    }

    @Test
    void modoMonociclo_ejecutaUnaInstruccionPorCicloConCpi1() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.basicoSinRiesgos());
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.MONOCICLO, false, false, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64);
        ProcesadorMips cpu = new ProcesadorMips(cfg, prog);
        EstadoSimulacionDTO est = correr(cpu, 50);

        assertTrue(est.finalizado());
        assertEquals(5, est.ciclosReloj());
        assertEquals(5, est.instruccionesCompletadas());
        assertEquals(1.0, est.cpi());
        assertEquals(15, est.bancoRegistros().get("$t0"));
        assertEquals(42, est.bancoRegistros().get("$t4"));
    }

    @Test
    void modoMulticicloCableado_3CiclosSalto_4CiclosRYSw_5CiclosLw() {
        // 1 BEQ no tomado (3) + 1 ADD (4) + 1 SW (4) + 1 LW (5) = 16 ciclos exactos
        String src = String.join("\n",
                ".REG $s0 10",
                ".REG $s1 5",
                "BEQ $s0, $s1, FIN",
                "ADD $t0, $s0, $s1",
                "SW  $t0, 0($zero)",
                "LW  $t1, 0($zero)",
                "FIN: NOP"
        );
        // Nota: 4 instrucciones antes de FIN + NOP (2 ciclos: IF+ID) = 18 ciclos; probemos sin NOP final para 3+4+4+5=16
        String srcExacto = String.join("\n",
                ".REG $s0 10",
                ".REG $s1 5",
                "BEQ $s0, $s1, SALTO_NO_TOMADO",
                "ADD $t0, $s0, $s1",
                "SW  $t0, 0($zero)",
                "SALTO_NO_TOMADO: LW $t1, 0($zero)"
        );
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.MULTICICLO, false, false, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64);
        ProcesadorMips cpu = new ProcesadorMips(cfg, Ensamblador.ensamblar(srcExacto));
        EstadoSimulacionDTO est = correr(cpu, 100);

        assertTrue(est.finalizado());
        assertEquals(16, est.ciclosReloj(), "BEQ(3) + ADD(4) + SW(4) + LW(5) debe ser exactamente 16 ciclos");
        assertEquals(4, est.instruccionesCompletadas());
        assertEquals(15, est.bancoRegistros().get("$t0"));
        assertEquals(15, est.bancoRegistros().get("$t1"));
        assertEquals(15, est.memoriaDatos()[0]);
    }

    @Test
    void unidadMicroprogramada_tieneRomRealMicroPcYEfectoEnCiclos() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.riesgoLoadUse());

        ConfiguracionProcesador cfgCabPipe = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64);
        ConfiguracionProcesador cfgMicroPipe = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.MICROPROGRAMADA, 64);

        EstadoSimulacionDTO estCab = correr(new ProcesadorMips(cfgCabPipe, prog), 100);
        EstadoSimulacionDTO estMicro = correr(new ProcesadorMips(cfgMicroPipe, prog), 100);

        assertTrue(estMicro.finalizado());
        assertNull(estCab.microControl());
        assertNotNull(estMicro.microControl());
        assertEquals("MICROPROGRAMADA", estMicro.microControl().tipoControl());
        assertTrue(estMicro.microControl().microInstruccionesEjecutadas() > 0);
        assertEquals(MemoriaControlRom.todas().size(), estMicro.microControl().tamanoRom());
        assertTrue(estMicro.ciclosReloj() > estCab.ciclosReloj(),
                "La unidad microprogramada debe reflejar coste real en ciclos frente a la cableada");
        assertEquals(estCab.memoriaDatos()[1], estMicro.memoriaDatos()[1]);

        // También en modo MULTICICLO
        ConfiguracionProcesador cfgCabMulti = new ConfiguracionProcesador(
                ModoPipeline.MULTICICLO, false, false, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64);
        ConfiguracionProcesador cfgMicroMulti = new ConfiguracionProcesador(
                ModoPipeline.MULTICICLO, false, false, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.MICROPROGRAMADA, 64);

        EstadoSimulacionDTO estCabM = correr(new ProcesadorMips(cfgCabMulti, prog), 100);
        EstadoSimulacionDTO estMicroM = correr(new ProcesadorMips(cfgMicroMulti, prog), 100);

        assertTrue(estMicroM.finalizado());
        assertTrue(estMicroM.ciclosReloj() > estCabM.ciclosReloj());
        assertEquals(estCabM.memoriaDatos()[1], estMicroM.memoriaDatos()[1]);
    }
}
