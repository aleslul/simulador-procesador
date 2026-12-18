package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.model.RegistrosSegmentacion.ExMem;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.IdEx;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.MemWb;

import java.util.ArrayList;
import java.util.List;

/**
 * Unidad de detección de riesgos (Hazard Detection Unit):
 * Load-Use (con excepción MEM->MEM para LW+SW en 2.7), RAW sin forwarding,
 * saltos/JR resueltos en ID, SYSCALL, Mul/Div multiciclo, observación RAW y riesgos estructurales.
 */
public final class HazardDetectionUnit {

    public boolean detectarRiesgoDatos(Instruccion instId, IdEx idEx, ExMem exMem, MemWb memWb,
                                       ConfiguracionProcesador config) {
        return detectarRiesgoDatos(instId, idEx, exMem, memWb, config, null);
    }

    public boolean detectarRiesgoDatos(Instruccion instId, IdEx idEx, ExMem exMem, MemWb memWb,
                                       ConfiguracionProcesador config, UnidadMulDiv mulDiv) {
        Opcode op = instId.opcode();

        // SYSCALL lee $v0/$a0 y puede leer memoria; espera a que las instrucciones anteriores drenen
        if (op == Opcode.SYSCALL) {
            return !idEx.burbuja() || !exMem.burbuja() || !memWb.burbuja()
                    || (mulDiv != null && mulDiv.estaOcupada());
        }

        // Riesgos estructurales y de datos con la unidad Mul/Div multiciclo (3.5)
        if (op.esMulDiv()) {
            if (mulDiv != null && mulDiv.estaOcupada()) return true;
            if (!idEx.burbuja() && idEx.instruccion().opcode().esMulDiv()) return true;
        }
        if (op.leeHiLo()) {
            if (mulDiv != null && mulDiv.estaOcupada()) return true;
            if (!idEx.burbuja() && idEx.instruccion().opcode().esMulDiv()) return true;
        }

        boolean usaRs = op.leeRs() && instId.rs() != 0;
        boolean usaRt = op.leeRt() && instId.rt() != 0;
        if (!usaRs && !usaRt) return false;

        if (config.forwardingHabilitado()) {
            // Load-Use: si el consumidor es SW/SH/SB y SOLO coincide rt (dato a guardar), MEM->MEM evita el stall (2.7)
            if (!idEx.burbuja() && idEx.senales().memRead() && idEx.rt() != 0) {
                boolean conflictoRs = usaRs && idEx.rt() == instId.rs();
                boolean conflictoRt = usaRt && idEx.rt() == instId.rt();
                if (op.esEscrituraMemoria()) {
                    if (conflictoRs) return true;
                    // Si solo hay conflictoRt, se resuelve por MEM -> MEM sin burbuja
                } else if (conflictoRs || conflictoRt) {
                    return true;
                }
            }
            // Saltos resueltos en ID o JR/JALR (siempre se resuelven en ID)
            boolean necesitaEnId = (config.resolucionSaltoEnId() && op.esSaltoCondicional()) || op.esSaltoRegistro();
            if (necesitaEnId) {
                if (!idEx.burbuja() && idEx.senales().regWrite()) {
                    int destEx = destinoEnIdEx(idEx);
                    if (destEx != 0 && ((usaRs && destEx == instId.rs()) || (usaRt && destEx == instId.rt()))) {
                        return true;
                    }
                }
                if (!exMem.burbuja() && exMem.senales().memRead() && exMem.regDestino() != 0) {
                    if ((usaRs && exMem.regDestino() == instId.rs()) || (usaRt && exMem.regDestino() == instId.rt())) {
                        return true;
                    }
                }
            }
            return false;
        }

        if (!idEx.burbuja() && idEx.senales().regWrite()) {
            int destEx = destinoEnIdEx(idEx);
            if (destEx != 0 && ((usaRs && destEx == instId.rs()) || (usaRt && destEx == instId.rt()))) {
                return true;
            }
        }
        if (!exMem.burbuja() && exMem.senales().regWrite() && exMem.regDestino() != 0) {
            if ((usaRs && exMem.regDestino() == instId.rs()) || (usaRt && exMem.regDestino() == instId.rt())) {
                return true;
            }
        }
        if (!config.escrituraMediaCiclo() && !memWb.burbuja() && memWb.senales().regWrite() && memWb.regDestino() != 0) {
            if ((usaRs && memWb.regDestino() == instId.rs()) || (usaRt && memWb.regDestino() == instId.rt())) {
                return true;
            }
        }
        return false;
    }

    public List<String> detectarRawEnObservacion(Instruccion instId, IdEx idEx, ExMem exMem, MemWb memWb,
                                                 ConfiguracionProcesador config) {
        List<String> avisos = new ArrayList<>();
        Opcode op = instId.opcode();
        boolean usaRs = op.leeRs() && instId.rs() != 0;
        boolean usaRt = op.leeRt() && instId.rt() != 0;
        if (!usaRs && !usaRt) return avisos;

        if (config.forwardingHabilitado()) {
            if (!idEx.burbuja() && idEx.senales().memRead() && idEx.rt() != 0) {
                boolean conflictoRs = usaRs && idEx.rt() == instId.rs();
                boolean conflictoRt = usaRt && idEx.rt() == instId.rt();
                boolean riesgoReal = op.esEscrituraMemoria() ? conflictoRs : (conflictoRs || conflictoRt);
                if (riesgoReal) {
                    avisos.add("RAW no resuelto: se leyó un valor obsoleto de "
                            + BancoRegistros.nombreDe(idEx.rt()) + " en " + instId.texto()
                            + " (Load-Use sin detección de riesgos)");
                }
            }
            boolean necesitaEnId = (config.resolucionSaltoEnId() && op.esSaltoCondicional()) || op.esSaltoRegistro();
            if (necesitaEnId) {
                if (!idEx.burbuja() && idEx.senales().regWrite()) {
                    int destEx = destinoEnIdEx(idEx);
                    if (destEx != 0 && ((usaRs && destEx == instId.rs()) || (usaRt && destEx == instId.rt()))) {
                        avisos.add("RAW no resuelto: se leyó un valor obsoleto de "
                                + BancoRegistros.nombreDe(destEx) + " en salto " + instId.texto() + " (productor en EX)");
                    }
                }
                if (!exMem.burbuja() && exMem.senales().memRead() && exMem.regDestino() != 0) {
                    if ((usaRs && exMem.regDestino() == instId.rs()) || (usaRt && exMem.regDestino() == instId.rt())) {
                        avisos.add("RAW no resuelto: se leyó un valor obsoleto de "
                                + BancoRegistros.nombreDe(exMem.regDestino()) + " en salto " + instId.texto() + " (LW en MEM)");
                    }
                }
            }
            return avisos;
        }

        if (!idEx.burbuja() && idEx.senales().regWrite()) {
            int destEx = destinoEnIdEx(idEx);
            if (destEx != 0 && ((usaRs && destEx == instId.rs()) || (usaRt && destEx == instId.rt()))) {
                avisos.add("RAW no resuelto: se leyó un valor obsoleto de "
                        + BancoRegistros.nombreDe(destEx) + " en " + instId.texto() + " (productor en EX)");
            }
        }
        if (!exMem.burbuja() && exMem.senales().regWrite() && exMem.regDestino() != 0) {
            if ((usaRs && exMem.regDestino() == instId.rs()) || (usaRt && exMem.regDestino() == instId.rt())) {
                avisos.add("RAW no resuelto: se leyó un valor obsoleto de "
                        + BancoRegistros.nombreDe(exMem.regDestino()) + " en " + instId.texto() + " (productor en MEM)");
            }
        }
        if (!config.escrituraMediaCiclo() && !memWb.burbuja() && memWb.senales().regWrite() && memWb.regDestino() != 0) {
            if ((usaRs && memWb.regDestino() == instId.rs()) || (usaRt && memWb.regDestino() == instId.rt())) {
                avisos.add("RAW no resuelto: se leyó un valor obsoleto de "
                        + BancoRegistros.nombreDe(memWb.regDestino()) + " en " + instId.texto() + " (productor en WB)");
            }
        }
        return avisos;
    }

    public static int destinoEnIdEx(IdEx idEx) {
        if (idEx.instruccion().opcode() == Opcode.JAL) {
            return BancoRegistros.REG_RA;
        }
        return idEx.senales().regDst() ? idEx.rd() : idEx.rt();
    }

    public boolean detectarRiesgoEstructural(boolean memUsaBus, boolean hayMasInstrucciones,
                                             ConfiguracionProcesador config) {
        return config.memoriaUnificada() && memUsaBus && hayMasInstrucciones;
    }
}
