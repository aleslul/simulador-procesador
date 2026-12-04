package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.AluDetalleDTO;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.DatapathCicloDTO;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.EstadisticasPredictorDTO;
import com.becerra.uss.simulador.DTO.FilaEspacioTiempo;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.InstruccionListadoDTO;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.RegistroPipelineDTO;
import com.becerra.uss.simulador.exception.FalloEjecucionException;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.ExMem;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.IdEx;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.IfId;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.MemWb;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Motor de simulación ciclo a ciclo de un procesador MIPS-32 de 5 etapas (IF, ID, EX, MEM, WB).
 */
public class ProcesadorMips {

    private final ConfiguracionProcesador config;
    private final List<Instruccion> memoriaInstrucciones;
    private final Memoria memoriaDatos;
    private final BancoRegistros registros = new BancoRegistros();
    private final PredictorSaltos predictor;

    private int pc = 0;
    private int ciclosReloj = 0;
    private int instruccionesCompletadas = 0;
    private int secuenciaInst = 0;

    // Contadores de riesgos y optimizaciones
    private int burbujasTotales = 0;
    private int flushesTotales = 0;
    private int forwardingsTotales = 0;
    private int riesgosEstructurales = 0;
    private int riesgosDatos = 0;
    private int riesgosControl = 0;

    // Registros de segmentación
    private IfId ifId = IfId.crearBurbuja();
    private IdEx idEx = IdEx.crearBurbuja();
    private ExMem exMem = ExMem.crearBurbuja();
    private MemWb memWb = MemWb.crearBurbuja();

    // Estado para modo SIN_PIPELINE (0=IF, 1=ID, 2=EX, 3=MEM, 4=WB)
    private int etapaSinPipeline = 0;
    private Instruccion instActualSinPipeline = Instruccion.nop();
    private int idInstSinPipeline = 0;
    private int pcActualSinPipeline = 0;
    private SenalesControl senalesSinPipeline = SenalesControl.nop();
    private int valRsSp, valRtSp, resAluSp, datoMemSp, regDestSp;

    // Historial para diagrama espacio-tiempo: idInst -> Fila interna
    private final Map<Integer, FilaInterna> historialDiagrama = new LinkedHashMap<>();

    private boolean finalizado = false;
    private String error = null;
    private DatapathCicloDTO ultimoDatapath = DatapathCicloDTO.inicial();
    private List<String> ultimosEventos = List.of("Simulador inicializado y listo.");

    private static final class FilaInterna {
        final int idInst;
        final int pc;
        final String texto;
        final Map<Integer, String> etapasPorCiclo = new LinkedHashMap<>();
        int ultimoCiclo = 0;

        FilaInterna(int idInst, int pc, String texto) {
            this.idInst = idInst;
            this.pc = pc;
            this.texto = texto;
        }
    }

    public ProcesadorMips(ConfiguracionProcesador config, ProgramaEnsamblado programa) {
        this.config = config;
        this.memoriaInstrucciones = List.copyOf(programa.instrucciones());
        this.memoriaDatos = new Memoria("Memoria de Datos", config.tamMemoriaDatosPalabras());
        this.predictor = new PredictorSaltos(config.prediccionSaltos());

        for (Map.Entry<Integer, Integer> e : programa.datosIniciales().entrySet()) {
            this.memoriaDatos.escribirPalabra(e.getKey(), e.getValue());
        }
        for (Map.Entry<Integer, Integer> e : programa.registrosIniciales().entrySet()) {
            this.registros.escribir(e.getKey(), e.getValue());
        }
    }

    public EstadoSimulacionDTO ejecutarCiclo() {
        if (finalizado) {
            return construirEstado(error != null ? "Detenido por fallo: " + error : "Programa finalizado.");
        }
        try {
            if (config.modo() == ConfiguracionProcesador.ModoPipeline.SIN_PIPELINE) {
                return ejecutarCicloSinPipeline();
            }
            return ejecutarCicloPipeline();
        } catch (FalloEjecucionException e) {
            finalizado = true;
            error = e.getCodigo() + ": " + e.getMessage();
            ultimosEventos = List.of("FALLO [" + e.getCodigo() + "]: " + e.getMessage());
            return construirEstado(ultimosEventos.get(0));
        }
    }

    // =========================================================================
    // MODO 1: SIN PIPELINE (5 ciclos secuenciales por instrucción)
    // =========================================================================
    private EstadoSimulacionDTO ejecutarCicloSinPipeline() {
        ciclosReloj++;
        List<String> eventos = new ArrayList<>();
        List<String> componentes = new ArrayList<>();
        Map<String, String> mux = new LinkedHashMap<>();
        String etapaNombre = "";
        SenalesControl senalesCiclo = SenalesControl.nop();
        AluDetalleDTO aluDetalle = null;

        switch (etapaSinPipeline) {
            case 0 -> { // IF
                if (pc >= memoriaInstrucciones.size() * 4) {
                    finalizado = true;
                    ciclosReloj--;
                    return construirEstado("Programa finalizado.");
                }
                etapaNombre = "IF";
                senalesSinPipeline = SenalesControl.nop();
                pcActualSinPipeline = pc;
                instActualSinPipeline = memoriaInstrucciones.get(pc / 4);
                idInstSinPipeline = ++secuenciaInst;
                pc = pcActualSinPipeline + 4;
                registrarDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "IF");
                componentes.addAll(List.of("PC", "Sumador PC+4", "Memoria Instrucciones"));
                mux.put("PCSrc", "0 (PC+4)");
                eventos.add("IF: Busca " + instActualSinPipeline.texto() + " en PC=" + pcActualSinPipeline);
            }
            case 1 -> { // ID
                etapaNombre = "ID";
                senalesSinPipeline = SenalesControl.para(instActualSinPipeline.opcode());
                senalesCiclo = SenalesControl.nop();
                valRsSp = registros.leer(instActualSinPipeline.rs());
                valRtSp = registros.leer(instActualSinPipeline.rt());
                registrarDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "ID");
                componentes.addAll(List.of("Unidad Control", "Banco Registros", "Extensión Signo"));
                eventos.add("ID: Decodifica " + instActualSinPipeline.texto()
                        + " | " + BancoRegistros.nombreDe(instActualSinPipeline.rs()) + "=" + valRsSp
                        + ", " + BancoRegistros.nombreDe(instActualSinPipeline.rt()) + "=" + valRtSp);
            }
            case 2 -> { // EX
                etapaNombre = "EX";
                senalesCiclo = senalesSinPipeline.soloEtapaEx();
                int opB = senalesSinPipeline.aluSrc() ? instActualSinPipeline.inmediato() : valRtSp;
                String aluCtrl = senalesSinPipeline.aluControl();
                resAluSp = ejecutarAlu(aluCtrl, valRsSp, opB);
                regDestSp = senalesSinPipeline.regDst() ? instActualSinPipeline.rd() : instActualSinPipeline.rt();

                if (!"NOP".equals(aluCtrl)) {
                    aluDetalle = new AluDetalleDTO(
                            aluCtrl,
                            valRsSp,
                            opB,
                            resAluSp,
                            resAluSp == 0,
                            detectarOverflow(instActualSinPipeline.opcode(), valRsSp, opB),
                            instActualSinPipeline.texto());
                }

                mux.put("ALUSrc", senalesSinPipeline.aluSrc() ? "1 (Inmediato=" + opB + ")" : "0 (Registro Rt=" + opB + ")");
                mux.put("RegDst", senalesSinPipeline.regDst() ? "1 (Rd=" + BancoRegistros.nombreDe(regDestSp) + ")" : "0 (Rt=" + BancoRegistros.nombreDe(regDestSp) + ")");
                componentes.addAll(List.of("ALU", "Control ALU"));
                if (senalesSinPipeline.branch()) {
                    boolean tomado = evaluarSalto(instActualSinPipeline.opcode(), valRsSp, valRtSp);
                    if (tomado) {
                        pc = pcActualSinPipeline + 4 + (instActualSinPipeline.inmediato() << 2);
                        mux.put("PCSrc", "1 (Salto tomado -> PC=" + pc + ")");
                    } else {
                        mux.put("PCSrc", "0 (Salto NO tomado)");
                    }
                    eventos.add("EX: Evalúa salto " + instActualSinPipeline.opcode() + " -> " + (tomado ? "TOMADO (PC=" + pc + ")" : "NO TOMADO"));
                } else if (senalesSinPipeline.jump()) {
                    pc = instActualSinPipeline.destinoSalto();
                    mux.put("PCSrc", "Jump -> PC=" + pc);
                    eventos.add("EX: Salto incondicional J -> PC=" + pc);
                } else {
                    eventos.add("EX: ALU (" + aluCtrl + ") = " + resAluSp);
                }
                registrarDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "EX");
            }
            case 3 -> { // MEM
                etapaNombre = "MEM";
                senalesCiclo = senalesSinPipeline.soloEtapaMem();
                datoMemSp = 0;
                if (senalesSinPipeline.memRead()) {
                    datoMemSp = memoriaDatos.leerPalabra(resAluSp);
                    componentes.add("Memoria Datos (Lectura)");
                    eventos.add("MEM: Lee MEM[" + resAluSp + "] = " + datoMemSp);
                } else if (senalesSinPipeline.memWrite()) {
                    memoriaDatos.escribirPalabra(resAluSp, valRtSp);
                    componentes.add("Memoria Datos (Escritura)");
                    eventos.add("MEM: Escribe MEM[" + resAluSp + "] <- " + valRtSp);
                } else {
                    eventos.add("MEM: Sin acceso a memoria de datos");
                }
                registrarDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "MEM");
            }
            case 4 -> { // WB
                etapaNombre = "WB";
                senalesCiclo = senalesSinPipeline.soloEtapaWb();
                if (senalesSinPipeline.regWrite() && regDestSp != 0) {
                    int valorEscribir = senalesSinPipeline.memToReg() ? datoMemSp : resAluSp;
                    registros.escribir(regDestSp, valorEscribir);
                    componentes.add("Banco Registros (Escritura)");
                    mux.put("MemtoReg", senalesSinPipeline.memToReg() ? "1 (Memoria=" + valorEscribir + ")" : "0 (ALU=" + valorEscribir + ")");
                    eventos.add("WB: Escribe " + BancoRegistros.nombreDe(regDestSp) + " <- " + valorEscribir);
                } else {
                    eventos.add("WB: Sin escritura en banco de registros");
                }
                instruccionesCompletadas++;
                registrarDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "WB");
                if (pc >= memoriaInstrucciones.size() * 4) {
                    finalizado = true;
                }
            }
        }

        etapaSinPipeline = (etapaSinPipeline + 1) % 5;
        ultimoDatapath = new DatapathCicloDTO(
                senalesCiclo, mux, componentes, "00", "00", null,
                false, false, false, aluDetalle, "Sin Pipeline - Etapa activa: " + etapaNombre);
        ultimosEventos = eventos;
        return construirEstado("Ciclo " + ciclosReloj + " [" + etapaNombre + "]: " + String.join(" | ", eventos));
    }

    // =========================================================================
    // MODO 2: PIPELINE 5 ETAPAS (IF, ID, EX, MEM, WB en paralelo)
    // =========================================================================
    private EstadoSimulacionDTO ejecutarCicloPipeline() {
        ciclosReloj++;
        List<String> eventos = new ArrayList<>();
        List<String> componentes = new ArrayList<>();
        Map<String, String> mux = new LinkedHashMap<>();

        // 1. Etapa WB (procesa memWb del ciclo anterior)
        int valorWb = 0;
        boolean escrituraWbDiferida = false;
        if (!memWb.burbuja()) {
            registrarDiagrama(memWb.idInst(), memWb.pc(), memWb.instruccion().texto(), ciclosReloj, "WB");
            if (memWb.senales().regWrite() && memWb.regDestino() != 0) {
                valorWb = memWb.senales().memToReg() ? memWb.datoLeidoMem() : memWb.resultadoAlu();
                mux.put("MemtoReg", memWb.senales().memToReg() ? "1 (MEM=" + valorWb + ")" : "0 (ALU=" + valorWb + ")");
                componentes.add("Banco Registros (WB)");
                if (config.escrituraMediaCiclo()) {
                    registros.escribir(memWb.regDestino(), valorWb);
                } else {
                    escrituraWbDiferida = true;
                }
                eventos.add("WB: " + memWb.instruccion().texto() + " escribe "
                        + BancoRegistros.nombreDe(memWb.regDestino()) + " <- " + valorWb);
            } else {
                eventos.add("WB: Completa " + memWb.instruccion().texto());
            }
            instruccionesCompletadas++;
        }

        // 2. Unidad de Forwarding (para idEx en EX)
        String forwardA = "00";
        String forwardB = "00";
        String detalleForwarding = null;
        int opA = idEx.datoRs();
        int datoRtFwd = idEx.datoRt();

        if (!idEx.burbuja() && config.forwardingHabilitado()) {
            List<String> fwds = new ArrayList<>();
            // Prioridad 1: EX/MEM -> EX
            if (!exMem.burbuja() && exMem.senales().regWrite() && exMem.regDestino() != 0) {
                if (idEx.instruccion().opcode().leeRs() && exMem.regDestino() == idEx.rs()) {
                    forwardA = "10";
                    opA = exMem.resultadoAlu();
                    forwardingsTotales++;
                    fwds.add("EX/MEM -> ALU.A (" + BancoRegistros.nombreDe(idEx.rs()) + "=" + opA + ")");
                }
                if (idEx.instruccion().opcode().leeRt() && exMem.regDestino() == idEx.rt()) {
                    forwardB = "10";
                    datoRtFwd = exMem.resultadoAlu();
                    forwardingsTotales++;
                    fwds.add("EX/MEM -> ALU.B (" + BancoRegistros.nombreDe(idEx.rt()) + "=" + datoRtFwd + ")");
                }
            }
            // Prioridad 2: MEM/WB -> EX
            if (!memWb.burbuja() && memWb.senales().regWrite() && memWb.regDestino() != 0) {
                int valMemWb = memWb.senales().memToReg() ? memWb.datoLeidoMem() : memWb.resultadoAlu();
                if (forwardA.equals("00") && idEx.instruccion().opcode().leeRs() && memWb.regDestino() == idEx.rs()) {
                    forwardA = "01";
                    opA = valMemWb;
                    forwardingsTotales++;
                    fwds.add("MEM/WB -> ALU.A (" + BancoRegistros.nombreDe(idEx.rs()) + "=" + opA + ")");
                }
                if (forwardB.equals("00") && idEx.instruccion().opcode().leeRt() && memWb.regDestino() == idEx.rt()) {
                    forwardB = "01";
                    datoRtFwd = valMemWb;
                    forwardingsTotales++;
                    fwds.add("MEM/WB -> ALU.B (" + BancoRegistros.nombreDe(idEx.rt()) + "=" + datoRtFwd + ")");
                }
            }
            if (!fwds.isEmpty()) {
                detalleForwarding = String.join(" ; ", fwds);
                componentes.add("Unidad Forwarding");
                eventos.add("FORWARDING: " + detalleForwarding);
            }
        }
        mux.put("ForwardA", forwardA);
        mux.put("ForwardB", forwardB);

        // 3. Etapa MEM (procesa exMem)
        MemWb nextMemWb = MemWb.crearBurbuja();
        boolean memUsaBus = false;
        if (!exMem.burbuja()) {
            registrarDiagrama(exMem.idInst(), exMem.pc(), exMem.instruccion().texto(), ciclosReloj, "MEM");
            int datoLeido = 0;
            if (exMem.senales().memRead()) {
                memUsaBus = true;
                datoLeido = memoriaDatos.leerPalabra(exMem.resultadoAlu());
                componentes.add("Memoria Datos (Lectura)");
                eventos.add("MEM: " + exMem.instruccion().texto() + " lee MEM[" + exMem.resultadoAlu() + "] = " + datoLeido);
            } else if (exMem.senales().memWrite()) {
                memUsaBus = true;
                memoriaDatos.escribirPalabra(exMem.resultadoAlu(), exMem.datoEscribirMem());
                componentes.add("Memoria Datos (Escritura)");
                eventos.add("MEM: " + exMem.instruccion().texto() + " escribe MEM[" + exMem.resultadoAlu() + "] <- " + exMem.datoEscribirMem());
            } else {
                eventos.add("MEM: " + exMem.instruccion().texto() + " pasa sin acceso a memoria");
            }
            nextMemWb = new MemWb(
                    exMem.idInst(), exMem.pc(), exMem.instruccion(), exMem.senales(),
                    datoLeido, exMem.resultadoAlu(), exMem.regDestino(), false);
        }

        // 4. Etapa EX (procesa idEx)
        ExMem nextExMem = ExMem.crearBurbuja();
        AluDetalleDTO aluDetalle = null;
        boolean falloPrediccionEx = false;
        int pcCorreccionEx = 0;
        if (!idEx.burbuja()) {
            registrarDiagrama(idEx.idInst(), idEx.pc(), idEx.instruccion().texto(), ciclosReloj, "EX");
            int opB = idEx.senales().aluSrc() ? idEx.inmediatoExtendido() : datoRtFwd;
            String aluCtrl = idEx.senales().aluControl();
            int resAlu = ejecutarAlu(aluCtrl, opA, opB);
            int regDest = idEx.senales().regDst() ? idEx.rd() : idEx.rt();
            int dirSalto = idEx.pcMas4() + (idEx.inmediatoExtendido() << 2);
            boolean saltoTomado = false;

            if (!"NOP".equals(aluCtrl)) {
                aluDetalle = new AluDetalleDTO(
                        aluCtrl,
                        opA,
                        opB,
                        resAlu,
                        resAlu == 0,
                        detectarOverflow(idEx.instruccion().opcode(), opA, opB),
                        idEx.instruccion().texto());
            }

            componentes.addAll(List.of("ALU", "Control ALU"));
            mux.put("ALUSrc", idEx.senales().aluSrc() ? "1 (Imm=" + opB + ")" : "0 (Rt=" + opB + ")");
            mux.put("RegDst", idEx.senales().regDst() ? "1 (" + BancoRegistros.nombreDe(regDest) + ")" : "0 (" + BancoRegistros.nombreDe(regDest) + ")");

            if (idEx.senales().branch() && !config.resolucionSaltoEnId()) {
                saltoTomado = evaluarSalto(idEx.instruccion().opcode(), opA, datoRtFwd);
                predictor.actualizar(idEx.pc(), idEx.predichoTomado(), saltoTomado);
                if (saltoTomado != idEx.predichoTomado()) {
                    falloPrediccionEx = true;
                    riesgosControl++;
                    pcCorreccionEx = saltoTomado ? dirSalto : idEx.pcMas4();
                    mux.put("PCSrc", "FLUSH -> PC=" + pcCorreccionEx);
                    eventos.add("RIESGO CONTROL (EX): Fallo de predicción en " + idEx.instruccion().texto()
                            + " (real=" + (saltoTomado ? "TOMADO" : "NO_TOMADO") + "). Vaciado (FLUSH) -> PC=" + pcCorreccionEx);
                } else {
                    eventos.add("EX: Predicción correcta en " + idEx.instruccion().texto());
                }
            } else {
                eventos.add("EX: " + idEx.instruccion().texto() + " -> ALU(" + aluCtrl + ") = " + resAlu);
            }

            nextExMem = new ExMem(
                    idEx.idInst(), idEx.pc(), idEx.instruccion(), idEx.senales(),
                    resAlu, datoRtFwd, regDest, resAlu == 0, dirSalto, saltoTomado, false);
        }

        // 5. Detección de riesgos (Datos y Estructurales)
        boolean stallDatos = false;
        boolean stallEstructural = false;
        boolean flushControl = false;

        if (!falloPrediccionEx && !ifId.burbuja() && config.deteccionRiesgosHabilitada()) {
            stallDatos = detectarRiesgoDatos(ifId.instruccion(), idEx, exMem, memWb);
            if (stallDatos) {
                riesgosDatos++;
                burbujasTotales++;
                componentes.add("Unidad Detección Riesgos (STALL)");
                eventos.add("RIESGO DATOS (STALL): Burbuja insertada antes de " + ifId.instruccion().texto());
            }
        }

        if (!falloPrediccionEx && !stallDatos && config.memoriaUnificada() && memUsaBus
                && pc < memoriaInstrucciones.size() * 4) {
            stallEstructural = true;
            riesgosEstructurales++;
            burbujasTotales++;
            componentes.add("Riesgo Estructural (Bus Memoria Unificada)");
            eventos.add("RIESGO ESTRUCTURAL: IF espera porque MEM usa la memoria unificada");
        }

        // 6. Etapa ID (procesa ifId)
        IdEx nextIdEx = IdEx.crearBurbuja();
        boolean falloPrediccionId = false;
        boolean saltoIncondicionalId = false;
        int pcDestinoId = 0;

        if (falloPrediccionEx) {
            flushControl = true;
            if (!ifId.burbuja()) {
                flushesTotales++;
                registrarDiagrama(ifId.idInst(), ifId.pc(), ifId.instruccion().texto(), ciclosReloj, "FLUSH");
            }
        } else if (stallDatos) {
            if (!ifId.burbuja()) {
                registrarDiagrama(ifId.idInst(), ifId.pc(), ifId.instruccion().texto(), ciclosReloj, "STALL");
            }
        } else if (!ifId.burbuja()) {
            Instruccion instId = ifId.instruccion();
            SenalesControl sc = SenalesControl.para(instId.opcode());
            int vRs = registros.leer(instId.rs());
            int vRt = registros.leer(instId.rt());
            componentes.addAll(List.of("Unidad Control (" + config.tipoUnidadControl().name() + ")", "Banco Registros (ID)", "Extensión Signo"));
            registrarDiagrama(ifId.idInst(), ifId.pc(), instId.texto(), ciclosReloj, "ID");

            if (sc.jump()) {
                saltoIncondicionalId = true;
                pcDestinoId = instId.destinoSalto();
                riesgosControl++;
                eventos.add("ID: Salto incondicional " + instId.texto() + " -> PC=" + pcDestinoId);
            } else if (sc.branch() && config.resolucionSaltoEnId()) {
                if (config.forwardingHabilitado() && !exMem.burbuja() && exMem.senales().regWrite() && exMem.regDestino() != 0) {
                    if (exMem.regDestino() == instId.rs()) vRs = exMem.resultadoAlu();
                    if (exMem.regDestino() == instId.rt()) vRt = exMem.resultadoAlu();
                }
                boolean tomado = evaluarSalto(instId.opcode(), vRs, vRt);
                predictor.actualizar(ifId.pc(), ifId.predichoTomado(), tomado);
                int dirSalto = ifId.pcMas4() + (instId.inmediato() << 2);
                if (tomado != ifId.predichoTomado()) {
                    falloPrediccionId = true;
                    riesgosControl++;
                    pcDestinoId = tomado ? dirSalto : ifId.pcMas4();
                    eventos.add("RIESGO CONTROL (ID): Fallo predicción en " + instId.texto() + " -> FLUSH hacia PC=" + pcDestinoId);
                } else {
                    eventos.add("ID: Predicción correcta en " + instId.texto());
                }
            } else {
                eventos.add("ID: Decodifica " + instId.texto());
            }

            nextIdEx = new IdEx(
                    ifId.idInst(), ifId.pc(), ifId.pcMas4(), instId, sc,
                    vRs, vRt, instId.inmediato(), instId.rs(), instId.rt(), instId.rd(),
                    ifId.predichoTomado(), false);
        }

        // 7. Etapa IF
        IfId nextIfId;
        if (falloPrediccionEx) {
            flushesTotales++;
            nextIfId = IfId.crearBurbuja();
            pc = pcCorreccionEx;
        } else if (falloPrediccionId || saltoIncondicionalId) {
            flushControl = true;
            flushesTotales++;
            nextIfId = IfId.crearBurbuja();
            pc = pcDestinoId;
            mux.put("PCSrc", "FLUSH/JUMP -> PC=" + pc);
        } else if (stallDatos) {
            nextIfId = ifId; // Congela IF/ID y PC
        } else if (stallEstructural) {
            nextIfId = IfId.crearBurbuja(); // Burbuja en IF/ID, congela PC
        } else if (pc < memoriaInstrucciones.size() * 4) {
            Instruccion instIf = memoriaInstrucciones.get(pc / 4);
            int idNuevo = ++secuenciaInst;
            boolean pred = false;
            int pcMas4 = pc + 4;
            int siguientePc = pcMas4;
            if (instIf.opcode().esSaltoCondicional()) {
                pred = predictor.predecir(pc);
                if (pred) {
                    siguientePc = pcMas4 + (instIf.inmediato() << 2);
                }
            }
            registrarDiagrama(idNuevo, pc, instIf.texto(), ciclosReloj, "IF");
            componentes.addAll(List.of("PC", "Sumador PC+4", "Memoria Instrucciones"));
            mux.putIfAbsent("PCSrc", pred ? "1 (Predicho Tomado -> PC=" + siguientePc + ")" : "0 (PC+4=" + pcMas4 + ")");
            eventos.add("IF: Busca " + instIf.texto() + " en PC=" + pc
                    + (instIf.opcode().esSaltoCondicional() ? " [Predicción: " + (pred ? "TOMADO" : "NO_TOMADO") + "]" : ""));
            nextIfId = new IfId(idNuevo, pc, pcMas4, instIf, pred, false);
            pc = siguientePc;
        } else {
            nextIfId = IfId.crearBurbuja();
        }

        // 8. Escritura diferida de WB si escrituraMediaCiclo == false
        if (escrituraWbDiferida) {
            registros.escribir(memWb.regDestino(), valorWb);
        }

        // 9. Avanzar registros de segmentación
        ifId = nextIfId;
        idEx = nextIdEx;
        exMem = nextExMem;
        memWb = nextMemWb;

        // 10. Verificar fin de programa
        if (pc >= memoriaInstrucciones.size() * 4
                && ifId.burbuja() && idEx.burbuja() && exMem.burbuja() && memWb.burbuja()) {
            finalizado = true;
        }

        SenalesControl senalesActivas = !idEx.burbuja() ? idEx.senales() : SenalesControl.nop();
        ultimoDatapath = new DatapathCicloDTO(
                senalesActivas, mux, componentes, forwardA, forwardB, detalleForwarding,
                stallDatos, stallEstructural, flushControl, aluDetalle,
                "Pipeline 5 Etapas - Ciclo " + ciclosReloj);
        ultimosEventos = eventos;
        return construirEstado("Ciclo " + ciclosReloj + ": " + String.join(" | ", eventos));
    }

    private boolean detectarRiesgoDatos(Instruccion instId, IdEx idEx, ExMem exMem, MemWb memWb) {
        Opcode op = instId.opcode();
        boolean usaRs = op.leeRs() && instId.rs() != 0;
        boolean usaRt = op.leeRt() && instId.rt() != 0;
        if (!usaRs && !usaRt) return false;

        if (config.forwardingHabilitado()) {
            if (!idEx.burbuja() && idEx.senales().memRead() && idEx.rt() != 0) {
                if ((usaRs && idEx.rt() == instId.rs()) || (usaRt && idEx.rt() == instId.rt())) {
                    return true;
                }
            }
            if (config.resolucionSaltoEnId() && op.esSaltoCondicional()) {
                if (!idEx.burbuja() && idEx.senales().regWrite()) {
                    int destEx = idEx.senales().regDst() ? idEx.rd() : idEx.rt();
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
            int destEx = idEx.senales().regDst() ? idEx.rd() : idEx.rt();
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

    private int ejecutarAlu(String aluControl, int a, int b) {
        return switch (aluControl) {
            case "ADD" -> a + b;
            case "SUB" -> a - b;
            case "AND" -> a & b;
            case "OR" -> a | b;
            case "SLT" -> a < b ? 1 : 0;
            default -> 0;
        };
    }

    private boolean detectarOverflow(Opcode opcode, int a, int b) {
        try {
            if (opcode == Opcode.ADD || opcode == Opcode.ADDI) {
                Math.addExact(a, b);
            } else if (opcode == Opcode.SUB) {
                Math.subtractExact(a, b);
            }
            return false;
        } catch (ArithmeticException e) {
            return true;
        }
    }

    private boolean evaluarSalto(Opcode op, int a, int b) {
        return op == Opcode.BEQ ? (a == b) : (a != b);
    }

    private void registrarDiagrama(int idInst, int pcInst, String texto, int ciclo, String etapa) {
        FilaInterna fila = historialDiagrama.computeIfAbsent(idInst, k -> new FilaInterna(idInst, pcInst, texto));
        fila.etapasPorCiclo.put(ciclo, etapa);
        if (ciclo > fila.ultimoCiclo) {
            fila.ultimoCiclo = ciclo;
        }
    }

    public EstadoSimulacionDTO estadoActual() {
        return construirEstado(finalizado
                ? (error != null ? "Detenido por fallo: " + error : "Programa finalizado.")
                : "Estado actual (Ciclo " + ciclosReloj + ").");
    }

    private EstadoSimulacionDTO construirEstado(String log) {
        List<InstruccionListadoDTO> listado = new ArrayList<>();
        for (int i = 0; i < memoriaInstrucciones.size(); i++) {
            Instruccion ins = memoriaInstrucciones.get(i);
            listado.add(new InstruccionListadoDTO(i * 4, ins.hex(), ins.texto(), ins.opcode().getFormato().name()));
        }

        List<FilaEspacioTiempo> diagrama = new ArrayList<>();
        for (FilaInterna f : historialDiagrama.values()) {
            List<String> ciclos = new ArrayList<>(f.ultimoCiclo);
            for (int c = 1; c <= f.ultimoCiclo; c++) {
                ciclos.add(f.etapasPorCiclo.getOrDefault(c, ""));
            }
            diagrama.add(new FilaEspacioTiempo(f.texto, ciclos));
        }

        Integer datoAEscribirMemWb = (!memWb.burbuja() && memWb.senales().regWrite() && memWb.regDestino() != 0)
                ? (memWb.senales().memToReg() ? memWb.datoLeidoMem() : memWb.resultadoAlu())
                : null;

        return new EstadoSimulacionDTO(
                config,
                pc,
                ciclosReloj,
                instruccionesCompletadas,
                cpi(),
                burbujasTotales,
                flushesTotales,
                forwardingsTotales,
                riesgosEstructurales,
                riesgosDatos,
                riesgosControl,
                finalizado,
                error,
                registros.estadoArreglo(),
                registros.estadoNombrado(),
                memoriaDatos.estadoPalabras(),
                listado,
                new RegistroPipelineDTO("IF/ID", ifId.burbuja(), ifId.pc(), ifId.instruccion().texto(), null, null, null, null),
                new RegistroPipelineDTO("ID/EX", idEx.burbuja(), idEx.pc(), idEx.instruccion().texto(), idEx.senales(), idEx.datoRs(), idEx.datoRt(), null),
                new RegistroPipelineDTO("EX/MEM", exMem.burbuja(), exMem.pc(), exMem.instruccion().texto(), exMem.senales(), exMem.resultadoAlu(), exMem.regDestino(), null),
                new RegistroPipelineDTO("MEM/WB", memWb.burbuja(), memWb.pc(), memWb.instruccion().texto(), memWb.senales(), memWb.datoLeidoMem(), memWb.regDestino(), datoAEscribirMemWb),
                ultimoDatapath,
                new EstadisticasPredictorDTO(
                        predictor.getPolitica().name(),
                        predictor.getPrediccionesTotales(),
                        predictor.getAciertos(),
                        predictor.getFallos(),
                        predictor.precisionPorcentaje(),
                        predictor.snapshotTabla()),
                diagrama,
                ultimosEventos,
                log
        );
    }

    public boolean isFinalizado() { return finalizado; }
    public String getError() { return error; }
    public int getCiclosReloj() { return ciclosReloj; }
    public int getInstruccionesCompletadas() { return instruccionesCompletadas; }
    public int getBurbujasTotales() { return burbujasTotales; }
    public int getFlushesTotales() { return flushesTotales; }
    public int getForwardingsTotales() { return forwardingsTotales; }
    public int getRiesgosEstructurales() { return riesgosEstructurales; }
    public int getRiesgosDatos() { return riesgosDatos; }
    public int getRiesgosControl() { return riesgosControl; }
    public PredictorSaltos getPredictor() { return predictor; }

    public double cpi() {
        return instruccionesCompletadas == 0 ? 0.0
                : Math.round(100.0 * ciclosReloj / instruccionesCompletadas) / 100.0;
    }
}