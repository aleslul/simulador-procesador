package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.ModoPipeline;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.PoliticaPrediccion;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.TipoControl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas exhaustivas de realismo MIPS-32 (2.1-2.9, 2.12), ISA ampliada (3.1-3.5)
 * y contraste contra estados finales esperados de MARS/SPIM (5.4).
 */
class IsaYRealismoTest {

    private static EstadoSimulacionDTO correr(ProcesadorMips cpu, int max) {
        int c = 0;
        while (!cpu.isFinalizado() && c < max) {
            cpu.avanzarCiclo();
            c++;
        }
        return cpu.estadoActual();
    }

    @Test
    void shiftsLogicasEInmediatasCeroExtendidas_coincideConMars() {
        String src = String.join("\n",
                ".text",
                "LUI  $t0, 0x1234",
                "ORI  $t0, $t0, 0xABCD",     // $t0 = 0x1234ABCD (zero-extended ORI)
                "ANDI $t1, $t0, 0xFF00",     // $t1 = 0x0000AB00
                "XORI $t2, $t1, 0x0F00",     // $t2 = 0x0000A400
                "SLL  $t3, $t2, 4",          // $t3 = 0x000A4000
                "SRL  $t4, $t0, 16",         // $t4 = 0x00001234
                "LUI  $t5, 0x8000",          // $t5 = 0x80000000 (-2147483648)
                "SRA  $t6, $t5, 4",          // $t6 = 0xF8000000 (sign-extended shift)
                "XOR  $t7, $t4, $t4",        // $t7 = 0
                "NOR  $s0, $zero, $zero",    // $s0 = -1 (0xFFFFFFFF)
                "SLTI $s1, $s0, 0",          // $s1 = 1 (-1 < 0)
                "ADDIU $s2, $zero, -5"       // $s2 = -5
        );
        ProcesadorMips cpu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), Ensamblador.ensamblar(src));
        EstadoSimulacionDTO est = correr(cpu, 200);

        assertTrue(est.finalizado());
        assertNull(est.error());
        assertEquals(0x1234ABCD, est.bancoRegistros().get("$t0"));
        assertEquals(0x0000AB00, est.bancoRegistros().get("$t1"));
        assertEquals(0x0000A400, est.bancoRegistros().get("$t2"));
        assertEquals(0x000A4000, est.bancoRegistros().get("$t3"));
        assertEquals(0x00001234, est.bancoRegistros().get("$t4"));
        assertEquals(0xF8000000, est.bancoRegistros().get("$t6"));
        assertEquals(0, est.bancoRegistros().get("$t7"));
        assertEquals(-1, est.bancoRegistros().get("$s0"));
        assertEquals(1, est.bancoRegistros().get("$s1"));
        assertEquals(-5, est.bancoRegistros().get("$s2"));
    }

    @Test
    void memoriaSubPalabraLittleEndian_LB_LBU_LH_LHU_SB_SH_coincideConMars() {
        String src = String.join("\n",
                ".data",
                "val: .word 0x807F02FE",
                "buf: .space 8",
                ".text",
                "LA  $s0, val",
                "LB  $t0, 0($s0)",   // byte 0 = 0xFE -> -2 (con signo)
                "LBU $t1, 0($s0)",   // byte 0 = 0xFE -> 254 (sin signo)
                "LB  $t2, 3($s0)",   // byte 3 = 0x80 -> -128
                "LH  $t3, 0($s0)",   // half 0 = 0x02FE -> 766
                "LH  $t4, 2($s0)",   // half 1 = 0x807F -> -32641
                "LHU $t5, 2($s0)",   // half 1 = 0x807F -> 32895
                "LA  $s1, buf",
                "LI  $t6, 0x34",
                "SB  $t6, 0($s1)",
                "LI  $t7, 0x12",
                "SB  $t7, 1($s1)",
                "LI  $t8, 0xABCD",
                "SH  $t8, 2($s1)",
                "LW  $s2, 0($s1)"    // Little-Endian: 0xABCD1234
        );
        ProcesadorMips cpu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), Ensamblador.ensamblar(src));
        EstadoSimulacionDTO est = correr(cpu, 200);

        assertTrue(est.finalizado());
        assertNull(est.error());
        assertEquals(-2, est.bancoRegistros().get("$t0"));
        assertEquals(254, est.bancoRegistros().get("$t1"));
        assertEquals(-128, est.bancoRegistros().get("$t2"));
        assertEquals(0x02FE, est.bancoRegistros().get("$t3"));
        assertEquals((short) 0x807F, est.bancoRegistros().get("$t4"));
        assertEquals(0x807F, est.bancoRegistros().get("$t5"));
        assertEquals(0xABCD1234, est.bancoRegistros().get("$s2"));
    }

    @Test
    void funcionRecursivaConPila_JAL_JR_MULT_MFLO_SYSCALL_calculaFactorial5() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.funcionPilaFactorial());
        ProcesadorMips cpu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), prog);
        EstadoSimulacionDTO est = correr(cpu, 1000);

        assertTrue(est.finalizado());
        assertNull(est.error());
        assertEquals(120, est.bancoRegistros().get("$s0"), "5! debe ser 120");
        assertEquals(Memoria.SP_INICIAL_ESTANDAR, est.bancoRegistros().get("$sp"), "$sp debe quedar balanceado");
        assertEquals(java.util.List.of("120"), est.salidaConsola());
    }

    @Test
    void asciizYSyscall4_imprimeCadenaDesdeSegmentoData() {
        String src = String.join("\n",
                ".data",
                "msg: .asciiz \"Hola MIPS!\"",
                ".text",
                "LA $a0, msg",
                "LI $v0, 4",
                "SYSCALL",
                "LI $v0, 10",
                "SYSCALL"
        );
        ProcesadorMips cpu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), Ensamblador.ensamblar(src));
        EstadoSimulacionDTO est = correr(cpu, 200);

        assertTrue(est.finalizado());
        assertNull(est.error());
        assertEquals(java.util.List.of("Hola MIPS!"), est.salidaConsola());
    }

    @Test
    void saltosCondicionalesExtraYPseudoInstrucciones_BLEZ_BGTZ_BLTZ_BGEZ_BLT_BGE() {
        String src = String.join("\n",
                ".text",
                "LI $t0, -3",
                "LI $t1, 5",
                "LI $s0, 0",
                "BLTZ $t0, OK1",
                "ADDI $s0, $s0, 100",
                "OK1: BGTZ $t1, OK2",
                "ADDI $s0, $s0, 100",
                "OK2: BLT $t0, $t1, OK3",
                "ADDI $s0, $s0, 100",
                "OK3: BGE $t1, $t0, OK4",
                "ADDI $s0, $s0, 100",
                "OK4: ADDI $s0, $s0, 7"
        );
        ProcesadorMips cpu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), Ensamblador.ensamblar(src));
        EstadoSimulacionDTO est = correr(cpu, 200);

        assertTrue(est.finalizado());
        assertEquals(7, est.bancoRegistros().get("$s0"));
    }

    @Test
    void divYMultConLatenciaVariable_stallsYEscribenHiLo() {
        String src = String.join("\n",
                ".text",
                "LI $t0, 23",
                "LI $t1, 5",
                "DIV $t0, $t1",
                "MFLO $s0",   // cociente = 4 (debe esperar a la unidad DIV multiciclo)
                "MFHI $s1"    // resto = 3
        );
        ProcesadorMips cpu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), Ensamblador.ensamblar(src));
        EstadoSimulacionDTO est = correr(cpu, 200);

        assertTrue(est.finalizado());
        assertEquals(4, est.bancoRegistros().get("$s0"));
        assertEquals(3, est.bancoRegistros().get("$s1"));
        assertTrue(est.burbujasTotales() >= 3, "MFLO debe esperar la latencia multiciclo de DIV");
    }

    @Test
    void forwardingMemAMem_eliminaStallEnLwSeguidoDeSw() {
        String src = String.join("\n",
                ".DATO 0 99",
                "LW $t0, 0($zero)",
                "SW $t0, 4($zero)"
        );
        ProcesadorMips cpu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), Ensamblador.ensamblar(src));
        EstadoSimulacionDTO est = correr(cpu, 50);

        assertTrue(est.finalizado());
        assertEquals(0, est.burbujasTotales(), "LW seguido de SW del mismo dato no debe insertar stall con MEM->MEM");
        assertEquals(99, est.memoriaDatos()[1]);
        assertTrue(est.forwardingsTotales() >= 1);
    }

    @Test
    void delaySlotHabilitado_ejecutaInstruccionEnRanuraDeRetardoSinFlush() {
        String src = String.join("\n",
                "J FIN",
                "ADDI $t0, $zero, 42",
                "ADDI $t1, $zero, 99",
                "FIN: ADDI $t2, $zero, 7"
        );
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, false, true, TipoControl.CABLEADA, 64,
                true, false, 16, false);
        ProcesadorMips cpu = new ProcesadorMips(cfg, Ensamblador.ensamblar(src));
        EstadoSimulacionDTO est = correr(cpu, 50);

        assertTrue(est.finalizado());
        assertEquals(42, est.bancoRegistros().get("$t0"), "El delay slot tras J debe ejecutarse");
        assertEquals(0, est.bancoRegistros().get("$t1"), "La instrucción después del delay slot debe omitirse");
        assertEquals(7, est.bancoRegistros().get("$t2"));
        assertEquals(0, est.flushesTotales());
    }

    @Test
    void btbYPredictoresAvanzados_gshareCorrelacionadoTorneoFuncionanEnBucle() {
        ProgramaEnsamblado prog = Ensamblador.ensamblar(ProgramaPorDefecto.riesgoControlBucle());
        for (PoliticaPrediccion pol : new PoliticaPrediccion[]{
                PoliticaPrediccion.GSHARE, PoliticaPrediccion.CORRELACIONADO, PoliticaPrediccion.TORNEO}) {
            ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                    ModoPipeline.PIPELINE, true, true, pol,
                    false, false, true, TipoControl.CABLEADA, 64,
                    false, true, 16, false);
            ProcesadorMips cpu = new ProcesadorMips(cfg, prog);
            EstadoSimulacionDTO est = correr(cpu, 200);

            assertTrue(est.finalizado());
            assertEquals(10, est.memoriaDatos()[0]);
            assertTrue(cpu.getBtb().getAciertos() >= 1, "La BTB debe acertar en iteraciones posteriores del bucle");
        }
    }

    @Test
    void decodificacionDesdeHexPuroYMemoriaUnificadaReal() {
        // 0x2008000A = ADDI $t0, $zero, 10
        // 0x20090014 = ADDI $t1, $zero, 20
        // 0x01095020 = ADD  $t2, $t0, $t1
        String hexProg = String.join("\n",
                ".text",
                "0x2008000A",
                "0x20090014",
                "0x01095020"
        );
        ConfiguracionProcesador cfg = new ConfiguracionProcesador(
                ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO,
                false, true, true, TipoControl.CABLEADA, 64,
                false, false, 16, true);
        ProcesadorMips cpu = new ProcesadorMips(cfg, Ensamblador.ensamblar(hexProg));
        EstadoSimulacionDTO est = correr(cpu, 100);

        assertTrue(est.finalizado());
        assertEquals(10, est.bancoRegistros().get("$t0"));
        assertEquals(20, est.bancoRegistros().get("$t1"));
        assertEquals(30, est.bancoRegistros().get("$t2"));
        // En memoria unificada real, las instrucciones residen en la misma memoria en 0x00400000
        assertEquals(0x2008000A, cpu.getMemoriaDatos().leerPalabra(Memoria.BASE_TEXTO_ESTANDAR));
    }

    @Test
    void overflowEnAddGeneraExcepcionPrecisaCp0MientrasAdduNo() {
        String srcAdd = String.join("\n",
                ".REG $t0 2147483647",
                ".REG $t1 1",
                "ADD $t2, $t0, $t1"
        );
        ProcesadorMips cpuAdd = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), Ensamblador.ensamblar(srcAdd));
        EstadoSimulacionDTO estAdd = correr(cpuAdd, 50);

        assertTrue(estAdd.finalizado());
        assertNotNull(estAdd.error());
        assertTrue(estAdd.error().contains("OVERFLOW_ARITMETICO"));
        assertEquals(CoprocesadorCp0.EXC_OV, estAdd.cp0().excCode());
        assertEquals(0, estAdd.cp0().epc());

        String srcAddu = String.join("\n",
                ".REG $t0 2147483647",
                ".REG $t1 1",
                "ADDU $t2, $t0, $t1"
        );
        ProcesadorMips cpuAddu = new ProcesadorMips(ConfiguracionProcesador.porDefecto(), Ensamblador.ensamblar(srcAddu));
        EstadoSimulacionDTO estAddu = correr(cpuAddu, 50);

        assertTrue(estAddu.finalizado());
        assertNull(estAddu.error());
        assertEquals(Integer.MIN_VALUE, estAddu.bancoRegistros().get("$t2"));
    }
}
