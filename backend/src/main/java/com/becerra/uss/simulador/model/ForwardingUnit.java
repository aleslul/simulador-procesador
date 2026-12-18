package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.model.RegistrosSegmentacion.ExMem;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.IdEx;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.MemWb;

import java.util.ArrayList;
import java.util.List;

/**
 * Unidad de adelantamiento (Forwarding Unit) para EX, ID y MEM (incluyendo MEM->MEM en 2.7).
 */
public final class ForwardingUnit {

    public record ResultadoEx(
            OrigenForwarding forwardA,
            OrigenForwarding forwardB,
            int opA,
            int datoRt,
            int conteo,
            List<String> detalles) {}

    public record ResultadoId(
            int valorRs,
            int valorRt,
            int conteo,
            List<String> detalles) {}

    public record ResultadoMem(
            OrigenForwarding forwardMem,
            int datoEscribir,
            int conteo,
            String detalle) {}

    public ResultadoEx resolverParaEx(IdEx idEx, ExMem exMem, MemWb memWb, boolean forwardingHabilitado) {
        OrigenForwarding forwardA = OrigenForwarding.NINGUNO;
        OrigenForwarding forwardB = OrigenForwarding.NINGUNO;
        int opA = idEx.datoRs();
        int datoRtFwd = idEx.datoRt();
        int conteo = 0;
        List<String> detalles = new ArrayList<>();

        if (idEx.burbuja() || !forwardingHabilitado) {
            return new ResultadoEx(forwardA, forwardB, opA, datoRtFwd, 0, detalles);
        }

        // Prioridad 1: EX/MEM -> EX (excluye instrucciones de lectura de memoria cuyo dato aún no está listo)
        if (!exMem.burbuja() && exMem.senales().regWrite() && !exMem.senales().memRead() && exMem.regDestino() != 0) {
            if (idEx.instruccion().opcode().leeRs() && exMem.regDestino() == idEx.rs()) {
                forwardA = OrigenForwarding.EX_MEM;
                opA = exMem.resultadoAlu();
                conteo++;
                detalles.add("EX/MEM -> ALU.A (" + BancoRegistros.nombreDe(idEx.rs()) + "=" + opA + ")");
            }
            if (idEx.instruccion().opcode().leeRt() && exMem.regDestino() == idEx.rt()) {
                forwardB = OrigenForwarding.EX_MEM;
                datoRtFwd = exMem.resultadoAlu();
                conteo++;
                detalles.add("EX/MEM -> ALU.B (" + BancoRegistros.nombreDe(idEx.rt()) + "=" + datoRtFwd + ")");
            }
        }

        // Prioridad 2: MEM/WB -> EX
        if (!memWb.burbuja() && memWb.senales().regWrite() && memWb.regDestino() != 0) {
            int valMemWb = memWb.senales().memToReg() ? memWb.datoLeidoMem() : memWb.resultadoAlu();
            if (forwardA == OrigenForwarding.NINGUNO && idEx.instruccion().opcode().leeRs() && memWb.regDestino() == idEx.rs()) {
                forwardA = OrigenForwarding.MEM_WB;
                opA = valMemWb;
                conteo++;
                detalles.add("MEM/WB -> ALU.A (" + BancoRegistros.nombreDe(idEx.rs()) + "=" + opA + ")");
            }
            if (forwardB == OrigenForwarding.NINGUNO && idEx.instruccion().opcode().leeRt() && memWb.regDestino() == idEx.rt()) {
                forwardB = OrigenForwarding.MEM_WB;
                datoRtFwd = valMemWb;
                conteo++;
                detalles.add("MEM/WB -> ALU.B (" + BancoRegistros.nombreDe(idEx.rt()) + "=" + datoRtFwd + ")");
            }
        }

        return new ResultadoEx(forwardA, forwardB, opA, datoRtFwd, conteo, detalles);
    }

    public ResultadoId resolverParaId(Instruccion instId, SenalesControl sc, int vRsInicial, int vRtInicial,
                                      ExMem exMem, MemWb memWb, ConfiguracionProcesador config) {
        int vRs = vRsInicial;
        int vRt = vRtInicial;
        int conteo = 0;
        List<String> detalles = new ArrayList<>();

        if (!config.forwardingHabilitado()) {
            return new ResultadoId(vRs, vRt, 0, detalles);
        }

        boolean rsFwd = false;
        boolean rtFwd = false;
        boolean necesitaEnId = (sc.branch() && config.resolucionSaltoEnId()) || instId.opcode().esSaltoRegistro();

        // Prioridad 1: EX/MEM -> ID para saltos resueltos en ID y JR/JALR (excluye LW)
        if (necesitaEnId && !exMem.burbuja() && exMem.senales().regWrite() && !exMem.senales().memRead()
                && exMem.regDestino() != 0) {
            if (instId.opcode().leeRs() && exMem.regDestino() == instId.rs()) {
                vRs = exMem.resultadoAlu();
                rsFwd = true;
                conteo++;
                detalles.add("EX/MEM -> ID.Rs (" + BancoRegistros.nombreDe(instId.rs()) + "=" + vRs + ")");
            }
            if (instId.opcode().leeRt() && exMem.regDestino() == instId.rt()) {
                vRt = exMem.resultadoAlu();
                rtFwd = true;
                conteo++;
                detalles.add("EX/MEM -> ID.Rt (" + BancoRegistros.nombreDe(instId.rt()) + "=" + vRt + ")");
            }
        }

        // Prioridad 2: MEM/WB -> ID cuando el banco de registros no escribe a medio ciclo
        if (!config.escrituraMediaCiclo()
                && !memWb.burbuja() && memWb.senales().regWrite() && memWb.regDestino() != 0) {
            int valMemWb = memWb.senales().memToReg() ? memWb.datoLeidoMem() : memWb.resultadoAlu();
            if (!rsFwd && instId.opcode().leeRs() && memWb.regDestino() == instId.rs()) {
                vRs = valMemWb;
                conteo++;
                detalles.add("MEM/WB -> ID.Rs (" + BancoRegistros.nombreDe(instId.rs()) + "=" + vRs + ")");
            }
            if (!rtFwd && instId.opcode().leeRt() && memWb.regDestino() == instId.rt()) {
                vRt = valMemWb;
                conteo++;
                detalles.add("MEM/WB -> ID.Rt (" + BancoRegistros.nombreDe(instId.rt()) + "=" + vRt + ")");
            }
        }

        return new ResultadoId(vRs, vRt, conteo, detalles);
    }

    /**
     * Forwarding MEM -> MEM (2.7): cuando una carga (LW/LH/LB) en MEM/WB produce el dato
     * que una escritura (SW/SH/SB) en EX/MEM necesita guardar en memoria, evitando un stall Load-Use.
     */
    public ResultadoMem resolverParaMem(ExMem exMem, MemWb memWb, boolean forwardingHabilitado) {
        if (!forwardingHabilitado || exMem.burbuja() || !exMem.senales().memWrite()) {
            return new ResultadoMem(OrigenForwarding.NINGUNO, exMem.datoEscribirMem(), 0, null);
        }
        if (!memWb.burbuja() && memWb.senales().regWrite() && memWb.regDestino() != 0
                && memWb.regDestino() == exMem.instruccion().rt()) {
            int val = memWb.senales().memToReg() ? memWb.datoLeidoMem() : memWb.resultadoAlu();
            String det = "MEM/WB -> MEM.Dato (" + BancoRegistros.nombreDe(exMem.instruccion().rt()) + "=" + val + ")";
            return new ResultadoMem(OrigenForwarding.MEM_MEM, val, 1, det);
        }
        return new ResultadoMem(OrigenForwarding.NINGUNO, exMem.datoEscribirMem(), 0, null);
    }
}
