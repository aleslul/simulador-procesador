package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.AluDetalleDTO;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.DatapathCicloDTO;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.EstadisticasPredictorDTO;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.InstruccionListadoDTO;
import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO.RegistroPipelineDTO;
import com.becerra.uss.simulador.DTO.FilaEspacioTiempo;
import com.becerra.uss.simulador.DTO.MetricasDetalladasDTO;
import com.becerra.uss.simulador.exception.FalloEjecucionException;
import com.becerra.uss.simulador.model.EventoCiclo.Etapa;
import com.becerra.uss.simulador.model.EventoCiclo.TipoEvento;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.ExMem;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.IdEx;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.IfId;
import com.becerra.uss.simulador.model.RegistrosSegmentacion.MemWb;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Motor de simulación ciclo a ciclo de un procesador MIPS-32.
 * Delega ALU, Control, Forwarding, Detección de Riesgos, Predictor/BTB, Mul/Div y CP0.
 */
public class ProcesadorMips {

    public static final int MAX_FILAS_DIAGRAMA_POR_DEFECTO = 2000;
    public static final int MAX_SNAPSHOTS_PASO_ATRAS = 500;

    private final ConfiguracionProcesador config;
    private final List<Instruccion> memoriaInstrucciones;
    private final List<InstruccionListadoDTO> listadoInstrucciones;
    private final int baseTexto;
    private final int limiteTextoExclusivo;
    private final boolean modoSegmentado;
    private final Memoria memoriaDatos;
    private final Cache cacheInstrucciones;
    private final Cache cacheDatos;
    private final PredictorSaltos predictor;
    private final BranchTargetBuffer btb;
    private final BancoRegistros registros = new BancoRegistros();
    private final Alu alu = new Alu();
    private final UnidadControl unidadControl;
    private final ForwardingUnit forwardingUnit = new ForwardingUnit();
    private final HazardDetectionUnit hazardUnit = new HazardDetectionUnit();
    private final UnidadMulDiv mulDiv = new UnidadMulDiv();
    private final CoprocesadorCp0 cp0 = new CoprocesadorCp0();
    private final boolean registrarDiagrama;
    private final int maxFilasDiagrama;

    private int pc;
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
    private int rawNoResueltos = 0;

    // Contadores de métricas detalladas (4.6)
    private int ciclosActivosIf = 0;
    private int ciclosActivosId = 0;
    private int ciclosActivosEx = 0;
    private int ciclosActivosMem = 0;
    private int ciclosActivosWb = 0;
    private int stallsDatosCiclos = 0;
    private int stallsEstructuralesCiclos = 0;
    private int stallsCacheCiclos = 0;
    private int stallsMicroControlCiclos = 0;
    private final Map<String, Integer> mezclaInstrucciones = crearMezclaInicial();

    // Pila acotada de snapshots para paso atrás (4.3)
    private final Deque<SnapshotCiclo> snapshots = new ArrayDeque<>();

    // Estado de stalls por fallo de caché (4.1)
    private int stallCacheDatosRestantes = 0;
    private int idExMemCacheAtendido = -1;
    private int stallCacheInstRestantes = 0;
    private int pcCacheInstAtendido = Integer.MIN_VALUE;

    // Registros de segmentación
    private IfId ifId = IfId.crearBurbuja();
    private IdEx idEx = IdEx.crearBurbuja();
    private ExMem exMem = ExMem.crearBurbuja();
    private MemWb memWb = MemWb.crearBurbuja();

    // Estado para modo SIN_PIPELINE y MULTICICLO
    private int etapaSinPipeline = 0;
    private int microPcMulti = MemoriaControlRom.UPC_FETCH;
    private boolean microExtraMultiPendiente = false;
    private int idInstMicroDecodificada = -1;
    private Instruccion instActualSinPipeline = Instruccion.nop();
    private int idInstSinPipeline = 0;
    private int pcActualSinPipeline = 0;
    private SenalesControl senalesSinPipeline = SenalesControl.nop();
    private int valRsSp, valRtSp, resAluSp, datoMemSp, regDestSp;

    // Historial acotado para diagrama espacio-tiempo y salida de consola SYSCALL
    private final Map<Integer, FilaInterna> historialDiagrama = new LinkedHashMap<>();
    private final List<String> salidaConsola = new ArrayList<>();

    private boolean finalizado = false;
    private String error = null;
    private DatapathCicloDTO ultimoDatapath = DatapathCicloDTO.inicial();
    private List<EventoCiclo> ultimosEventosTipados = List.of(EventoCiclo.info(Etapa.SISTEMA, "Simulador inicializado y listo."));
    private String ultimoLog = "Estado inicial (Ciclo 0).";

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

        FilaInterna copiar() {
            FilaInterna c = new FilaInterna(idInst, pc, texto);
            c.etapasPorCiclo.putAll(this.etapasPorCiclo);
            c.ultimoCiclo = this.ultimoCiclo;
            return c;
        }
    }

    private record SnapshotCiclo(
            int pc, int ciclosReloj, int instruccionesCompletadas, int secuenciaInst,
            int burbujasTotales, int flushesTotales, int forwardingsTotales,
            int riesgosEstructurales, int riesgosDatos, int riesgosControl, int rawNoResueltos,
            int ciclosActivosIf, int ciclosActivosId, int ciclosActivosEx, int ciclosActivosMem, int ciclosActivosWb,
            int stallsDatosCiclos, int stallsEstructuralesCiclos, int stallsCacheCiclos, int stallsMicroControlCiclos,
            Map<String, Integer> mezclaInstrucciones,
            int stallCacheDatosRestantes, int idExMemCacheAtendido, int stallCacheInstRestantes, int pcCacheInstAtendido,
            IfId ifId, IdEx idEx, ExMem exMem, MemWb memWb,
            int etapaSinPipeline, int microPcMulti, boolean microExtraMultiPendiente, int idInstMicroDecodificada,
            Instruccion instActualSinPipeline, int idInstSinPipeline, int pcActualSinPipeline,
            SenalesControl senalesSinPipeline, int valRsSp, int valRtSp, int resAluSp, int datoMemSp, int regDestSp,
            int[] registros, int hi, int lo,
            int[] memBase, Map<Integer, Integer> memDispersa,
            PredictorSaltos.EstadoInterno predictorEstado,
            BranchTargetBuffer.EstadoInterno btbEstado,
            Cache.EstadoInterno iCacheEstado,
            Cache.EstadoInterno dCacheEstado,
            CoprocesadorCp0.Snapshot cp0Estado,
            UnidadMulDiv.Snapshot mulDivEstado,
            UnidadControlMicroprogramada.Snapshot microEstado,
            Map<Integer, FilaInterna> diagramaCopia,
            List<String> salidaConsolaCopia,
            boolean finalizado, String error,
            DatapathCicloDTO ultimoDatapath, List<EventoCiclo> ultimosEventosTipados, String ultimoLog) {}

    private static Map<String, Integer> crearMezclaInicial() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("ALU", 0);
        m.put("LOAD", 0);
        m.put("STORE", 0);
        m.put("BRANCH", 0);
        m.put("JUMP", 0);
        m.put("MULDIV", 0);
        m.put("SYSCALL", 0);
        m.put("NOP", 0);
        return m;
    }

    public ProcesadorMips(ConfiguracionProcesador config, ProgramaEnsamblado programa) {
        this(config, programa, true, MAX_FILAS_DIAGRAMA_POR_DEFECTO);
    }

    public ProcesadorMips(ConfiguracionProcesador config, ProgramaEnsamblado programa, boolean registrarDiagrama) {
        this(config, programa, registrarDiagrama, MAX_FILAS_DIAGRAMA_POR_DEFECTO);
    }

    public ProcesadorMips(ConfiguracionProcesador config, ProgramaEnsamblado programa,
                          boolean registrarDiagrama, int maxFilasDiagrama) {
        this.config = config;
        this.modoSegmentado = config.mapaMemoriaEstandar() || programa.mapaEstandar();
        this.baseTexto = this.modoSegmentado && programa.baseTexto() == 0
                ? Memoria.BASE_TEXTO_ESTANDAR
                : programa.baseTexto();
        this.memoriaInstrucciones = List.copyOf(programa.instrucciones());
        this.limiteTextoExclusivo = this.baseTexto + this.memoriaInstrucciones.size() * 4;
        this.pc = this.baseTexto;
        this.memoriaDatos = new Memoria(
                config.memoriaUnificada() ? "Memoria Unificada" : "Memoria de Datos",
                config.tamMemoriaDatosPalabras(),
                this.modoSegmentado);
        this.cacheInstrucciones = new Cache("I-Cache L1", config.cacheInstrucciones());
        this.cacheDatos = new Cache("D-Cache L1", config.cacheDatos());
        this.predictor = new PredictorSaltos(config.prediccionSaltos(), config.tamanoTablaPredictor());
        this.btb = new BranchTargetBuffer(config.tamanoTablaPredictor());
        this.unidadControl = crearUnidadControl(config);
        this.registrarDiagrama = registrarDiagrama;
        this.maxFilasDiagrama = Math.max(1, maxFilasDiagrama);

        List<InstruccionListadoDTO> listado = new ArrayList<>(memoriaInstrucciones.size());
        for (int i = 0; i < memoriaInstrucciones.size(); i++) {
            Instruccion ins = memoriaInstrucciones.get(i);
            int dirInst = this.baseTexto + i * 4;
            listado.add(new InstruccionListadoDTO(dirInst, ins.hex(), ins.texto(), ins.opcode().getFormato().name()));
            // En memoria unificada con mapa estándar, .text reside físicamente en la misma RAM (Von Neumann real: 2.8)
            if (config.memoriaUnificada() && this.modoSegmentado) {
                this.memoriaDatos.escribirPalabra(dirInst, ins.palabraBinaria());
            }
        }
        this.listadoInstrucciones = List.copyOf(listado);

        if (this.modoSegmentado) {
            this.registros.escribir(BancoRegistros.REG_GP, Memoria.GP_INICIAL_ESTANDAR);
            this.registros.escribir(BancoRegistros.REG_SP, Memoria.SP_INICIAL_ESTANDAR);
        }

        for (Map.Entry<Integer, Integer> e : programa.datosIniciales().entrySet()) {
            this.memoriaDatos.escribirPalabra(e.getKey(), e.getValue());
        }
        for (Map.Entry<Integer, Byte> e : programa.bytesIniciales().entrySet()) {
            this.memoriaDatos.escribirByte(e.getKey(), e.getValue());
        }
        for (Map.Entry<Integer, Integer> e : programa.registrosIniciales().entrySet()) {
            this.registros.escribir(e.getKey(), e.getValue());
        }
    }

    private static UnidadControl crearUnidadControl(ConfiguracionProcesador config) {
        if (config.tipoUnidadControl() == ConfiguracionProcesador.TipoControl.MICROPROGRAMADA) {
            return new UnidadControlMicroprogramada();
        }
        return new UnidadControlCableada();
    }

    public void avanzarCiclo() {
        if (finalizado) {
            ultimoLog = error != null ? "Detenido por fallo: " + error : "Programa finalizado.";
            return;
        }
        if (registrarDiagrama) {
            guardarSnapshot();
        }
        try {
            switch (config.modo()) {
                case SIN_PIPELINE -> avanzarCicloSinPipeline();
                case MONOCICLO -> avanzarCicloMonociclo();
                case MULTICICLO -> avanzarCicloMulticiclo();
                case PIPELINE -> avanzarCicloPipeline();
            }
        } catch (FalloEjecucionException e) {
            finalizado = true;
            error = e.getCodigo() + ": " + e.getMessage();
            String msg = "FALLO [" + e.getCodigo() + "]: " + e.getMessage();
            ultimosEventosTipados = List.of(new EventoCiclo(TipoEvento.EXCEPCION, Etapa.SISTEMA, msg));
            ultimoLog = msg;
        }
    }

    public boolean puedeRetroceder() {
        return !snapshots.isEmpty();
    }

    public EstadoSimulacionDTO retrocederCiclo() {
        if (snapshots.isEmpty()) {
            return construirEstado("Ya estás en el ciclo inicial (no hay pasos anteriores).");
        }
        restaurarSnapshot(snapshots.pop());
        return construirEstado("Paso atrás aplicado -> Ciclo " + ciclosReloj + ".");
    }

    private void guardarSnapshot() {
        if (snapshots.size() >= MAX_SNAPSHOTS_PASO_ATRAS) {
            snapshots.removeLast();
        }
        Map<Integer, FilaInterna> diagCopia = new LinkedHashMap<>(historialDiagrama.size());
        for (Map.Entry<Integer, FilaInterna> e : historialDiagrama.entrySet()) {
            diagCopia.put(e.getKey(), e.getValue().copiar());
        }
        UnidadControlMicroprogramada.Snapshot microSnap = (unidadControl instanceof UnidadControlMicroprogramada uc)
                ? uc.snapshot() : null;
        snapshots.push(new SnapshotCiclo(
                pc, ciclosReloj, instruccionesCompletadas, secuenciaInst,
                burbujasTotales, flushesTotales, forwardingsTotales,
                riesgosEstructurales, riesgosDatos, riesgosControl, rawNoResueltos,
                ciclosActivosIf, ciclosActivosId, ciclosActivosEx, ciclosActivosMem, ciclosActivosWb,
                stallsDatosCiclos, stallsEstructuralesCiclos, stallsCacheCiclos, stallsMicroControlCiclos,
                new LinkedHashMap<>(mezclaInstrucciones),
                stallCacheDatosRestantes, idExMemCacheAtendido, stallCacheInstRestantes, pcCacheInstAtendido,
                ifId, idEx, exMem, memWb,
                etapaSinPipeline, microPcMulti, microExtraMultiPendiente, idInstMicroDecodificada,
                instActualSinPipeline, idInstSinPipeline, pcActualSinPipeline,
                senalesSinPipeline, valRsSp, valRtSp, resAluSp, datoMemSp, regDestSp,
                registros.estadoArreglo(), registros.leerHi(), registros.leerLo(),
                memoriaDatos.estadoPalabras(), memoriaDatos.snapshotPalabrasDispersas(),
                predictor.capturarEstado(),
                btb.capturarEstado(),
                cacheInstrucciones.capturarEstado(),
                cacheDatos.capturarEstado(),
                cp0.snapshot(),
                mulDiv.snapshot(),
                microSnap,
                diagCopia,
                new ArrayList<>(salidaConsola),
                finalizado, error,
                ultimoDatapath, List.copyOf(ultimosEventosTipados), ultimoLog
        ));
    }

    private void restaurarSnapshot(SnapshotCiclo s) {
        this.pc = s.pc();
        this.ciclosReloj = s.ciclosReloj();
        this.instruccionesCompletadas = s.instruccionesCompletadas();
        this.secuenciaInst = s.secuenciaInst();
        this.burbujasTotales = s.burbujasTotales();
        this.flushesTotales = s.flushesTotales();
        this.forwardingsTotales = s.forwardingsTotales();
        this.riesgosEstructurales = s.riesgosEstructurales();
        this.riesgosDatos = s.riesgosDatos();
        this.riesgosControl = s.riesgosControl();
        this.rawNoResueltos = s.rawNoResueltos();
        this.ciclosActivosIf = s.ciclosActivosIf();
        this.ciclosActivosId = s.ciclosActivosId();
        this.ciclosActivosEx = s.ciclosActivosEx();
        this.ciclosActivosMem = s.ciclosActivosMem();
        this.ciclosActivosWb = s.ciclosActivosWb();
        this.stallsDatosCiclos = s.stallsDatosCiclos();
        this.stallsEstructuralesCiclos = s.stallsEstructuralesCiclos();
        this.stallsCacheCiclos = s.stallsCacheCiclos();
        this.stallsMicroControlCiclos = s.stallsMicroControlCiclos();
        this.mezclaInstrucciones.clear();
        this.mezclaInstrucciones.putAll(s.mezclaInstrucciones());
        this.stallCacheDatosRestantes = s.stallCacheDatosRestantes();
        this.idExMemCacheAtendido = s.idExMemCacheAtendido();
        this.stallCacheInstRestantes = s.stallCacheInstRestantes();
        this.pcCacheInstAtendido = s.pcCacheInstAtendido();
        this.ifId = s.ifId();
        this.idEx = s.idEx();
        this.exMem = s.exMem();
        this.memWb = s.memWb();
        this.etapaSinPipeline = s.etapaSinPipeline();
        this.microPcMulti = s.microPcMulti();
        this.microExtraMultiPendiente = s.microExtraMultiPendiente();
        this.idInstMicroDecodificada = s.idInstMicroDecodificada();
        this.instActualSinPipeline = s.instActualSinPipeline();
        this.idInstSinPipeline = s.idInstSinPipeline();
        this.pcActualSinPipeline = s.pcActualSinPipeline();
        this.senalesSinPipeline = s.senalesSinPipeline();
        this.valRsSp = s.valRsSp();
        this.valRtSp = s.valRtSp();
        this.resAluSp = s.resAluSp();
        this.datoMemSp = s.datoMemSp();
        this.regDestSp = s.regDestSp();
        this.registros.restaurarDesde(s.registros(), s.hi(), s.lo());
        this.memoriaDatos.restaurarDesde(s.memBase(), s.memDispersa());
        this.predictor.restaurarEstado(s.predictorEstado());
        this.btb.restaurarEstado(s.btbEstado());
        this.cacheInstrucciones.restaurarEstado(s.iCacheEstado());
        this.cacheDatos.restaurarEstado(s.dCacheEstado());
        this.cp0.restaurar(s.cp0Estado());
        this.mulDiv.restaurar(s.mulDivEstado());
        if (this.unidadControl instanceof UnidadControlMicroprogramada uc) {
            uc.restaurar(s.microEstado());
        }
        this.historialDiagrama.clear();
        this.historialDiagrama.putAll(s.diagramaCopia());
        this.salidaConsola.clear();
        this.salidaConsola.addAll(s.salidaConsolaCopia());
        this.finalizado = s.finalizado();
        this.error = s.error();
        this.ultimoDatapath = s.ultimoDatapath();
        this.ultimosEventosTipados = s.ultimosEventosTipados();
        this.ultimoLog = s.ultimoLog();
    }

    public EstadoSimulacionDTO ejecutarCiclo() {
        avanzarCiclo();
        return construirEstado(ultimoLog);
    }

    private boolean hayInstruccionEnPc(int dirPc) {
        return dirPc >= baseTexto && dirPc < limiteTextoExclusivo && ((dirPc - baseTexto) & 3) == 0;
    }

    private Instruccion buscarInstruccion(int dirPc) {
        int idx = (dirPc - baseTexto) >>> 2;
        Instruccion ensamblada = memoriaInstrucciones.get(idx);
        if (config.memoriaUnificada() && modoSegmentado) {
            int palabra = memoriaDatos.leerPalabra(dirPc);
            if (palabra == ensamblada.palabraBinaria()) {
                return ensamblada;
            }
            return DecodificadorMips.decodificar(palabra, dirPc);
        }
        return ensamblada;
    }

    private int calcularDestinoSaltoJ(Instruccion inst, int pcMas4) {
        return (pcMas4 & 0xF000_0000) | ((inst.palabraBinaria() & 0x03FF_FFFF) << 2);
    }

    private int leerMemoriaSegunOpcode(Opcode op, int dir) {
        return switch (op) {
            case LW -> memoriaDatos.leerPalabra(dir);
            case LH -> memoriaDatos.leerMediaPalabraConSigno(dir);
            case LHU -> memoriaDatos.leerMediaPalabraSinSigno(dir);
            case LB -> memoriaDatos.leerByteConSigno(dir);
            case LBU -> memoriaDatos.leerByteSinSigno(dir);
            default -> memoriaDatos.leerPalabra(dir);
        };
    }

    private void escribirMemoriaSegunOpcode(Opcode op, int dir, int valor) {
        switch (op) {
            case SW -> memoriaDatos.escribirPalabra(dir, valor);
            case SH -> memoriaDatos.escribirMediaPalabra(dir, valor);
            case SB -> memoriaDatos.escribirByte(dir, valor);
            default -> memoriaDatos.escribirPalabra(dir, valor);
        }
    }

    private void validarMemoriaConCp0(Opcode op, int dir, int pcInst) {
        try {
            memoriaDatos.validarAcceso(op, dir);
        } catch (FalloEjecucionException e) {
            int codigo = op.esEscrituraMemoria() ? CoprocesadorCp0.EXC_ADES : CoprocesadorCp0.EXC_ADEL;
            cp0.registrarExcepcion(codigo, pcInst, dir, e.getMessage());
            throw e;
        }
    }

    private void verificarOverflowConCp0(Opcode op, int a, int b, int pcInst) {
        if (op.atrapaOverflow() && alu.detectarOverflow(op, a, b)) {
            String msg = "Overflow aritmético en " + op + " (" + a + ", " + b + ") en PC=" + pcInst;
            cp0.registrarExcepcion(CoprocesadorCp0.EXC_OV, pcInst, null, msg);
            throw new FalloEjecucionException("OVERFLOW_ARITMETICO", msg);
        }
    }

    private boolean ejecutarSyscall(List<EventoCiclo> eventos) {
        int codigo = registros.leer(BancoRegistros.REG_V0);
        int arg0 = registros.leer(BancoRegistros.REG_A0);
        switch (codigo) {
            case 1 -> {
                String txt = String.valueOf(arg0);
                salidaConsola.add(txt);
                eventos.add(new EventoCiclo(TipoEvento.SYSCALL, Etapa.EX, "SYSCALL(1) imprime entero: " + txt));
                return false;
            }
            case 4 -> {
                String cadena = memoriaDatos.leerCadenaC(arg0, 1024);
                salidaConsola.add(cadena);
                eventos.add(new EventoCiclo(TipoEvento.SYSCALL, Etapa.EX, "SYSCALL(4) imprime cadena: \"" + cadena + "\""));
                return false;
            }
            case 11 -> {
                String ch = String.valueOf((char) (arg0 & 0xFF));
                salidaConsola.add(ch);
                eventos.add(new EventoCiclo(TipoEvento.SYSCALL, Etapa.EX, "SYSCALL(11) imprime carácter: '" + ch + "'"));
                return false;
            }
            case 10, 17 -> {
                eventos.add(new EventoCiclo(TipoEvento.SYSCALL, Etapa.EX, "SYSCALL(" + codigo + "): fin limpio del programa"));
                return true;
            }
            default -> {
                eventos.add(new EventoCiclo(TipoEvento.SYSCALL, Etapa.EX, "SYSCALL(" + codigo + "): servicio sin efecto"));
                return false;
            }
        }
    }

    // =========================================================================
    // MODO 1: SIN PIPELINE (5 ciclos secuenciales por instrucción)
    // =========================================================================
    private void avanzarCicloSinPipeline() {
        if (etapaSinPipeline == 0 && !hayInstruccionEnPc(pc)) {
            finalizado = true;
            ultimosEventosTipados = List.of(EventoCiclo.info(Etapa.SISTEMA, "Programa finalizado."));
            ultimoLog = "Programa finalizado.";
            return;
        }

        // Validaciones previas para excepciones precisas
        if (etapaSinPipeline == 2) {
            int opB = senalesSinPipeline.aluSrc() ? instActualSinPipeline.inmediato() : valRtSp;
            verificarOverflowConCp0(instActualSinPipeline.opcode(), valRsSp, opB, pcActualSinPipeline);
        }
        if (etapaSinPipeline == 3 && (senalesSinPipeline.memRead() || senalesSinPipeline.memWrite())) {
            validarMemoriaConCp0(instActualSinPipeline.opcode(), resAluSp, pcActualSinPipeline);
        }

        ciclosReloj++;
        List<EventoCiclo> eventos = new ArrayList<>();
        List<String> componentes = new ArrayList<>();
        EstadoMultiplexores.Builder mux = new EstadoMultiplexores.Builder();
        String etapaNombre = "";
        SenalesControl senalesCiclo = SenalesControl.nop();
        AluDetalleDTO aluDetalle = null;
        boolean syscallExit = false;

        switch (etapaSinPipeline) {
            case 0 -> { // IF
                etapaNombre = "IF";
                senalesSinPipeline = SenalesControl.nop();
                pcActualSinPipeline = pc;
                instActualSinPipeline = buscarInstruccion(pc);
                idInstSinPipeline = ++secuenciaInst;
                pc = pcActualSinPipeline + 4;
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "IF");
                componentes.addAll(List.of("PC", "Sumador PC+4", "Memoria Instrucciones"));
                mux.pcSrc("0 (PC+4)");
                eventos.add(EventoCiclo.info(Etapa.IF, "IF: Busca " + instActualSinPipeline.texto() + " en PC=" + pcActualSinPipeline));
            }
            case 1 -> { // ID
                etapaNombre = "ID";
                senalesSinPipeline = unidadControl.decodificar(instActualSinPipeline);
                senalesCiclo = senalesSinPipeline;
                valRsSp = registros.leer(instActualSinPipeline.rs());
                valRtSp = registros.leer(instActualSinPipeline.rt());
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "ID");
                componentes.addAll(List.of(unidadControl.nombreComponente(), "Banco Registros", "Extensión Signo"));
                eventos.add(EventoCiclo.info(Etapa.ID, "ID: Decodifica " + instActualSinPipeline.texto()
                        + " | " + BancoRegistros.nombreDe(instActualSinPipeline.rs()) + "=" + valRsSp
                        + ", " + BancoRegistros.nombreDe(instActualSinPipeline.rt()) + "=" + valRtSp));
            }
            case 2 -> { // EX
                etapaNombre = "EX";
                senalesCiclo = senalesSinPipeline.soloEtapaEx();
                Opcode op = instActualSinPipeline.opcode();
                int opB = senalesSinPipeline.aluSrc() ? instActualSinPipeline.inmediato() : valRtSp;
                AluControl aluCtrl = senalesSinPipeline.aluControl();
                regDestSp = op == Opcode.JAL
                        ? BancoRegistros.REG_RA
                        : (senalesSinPipeline.regDst() ? instActualSinPipeline.rd() : instActualSinPipeline.rt());

                if (op == Opcode.SYSCALL) {
                    syscallExit = ejecutarSyscall(eventos);
                    resAluSp = 0;
                } else if (op == Opcode.MULT) {
                    long prod = (long) valRsSp * (long) valRtSp;
                    registros.escribirHi((int) (prod >>> 32));
                    registros.escribirLo((int) prod);
                    resAluSp = 0;
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX: MULT -> HI=" + registros.leerHi() + ", LO=" + registros.leerLo()));
                } else if (op == Opcode.DIV) {
                    if (valRtSp != 0) {
                        registros.escribirLo(valRsSp / valRtSp);
                        registros.escribirHi(valRsSp % valRtSp);
                    }
                    resAluSp = 0;
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX: DIV -> LO=" + registros.leerLo() + ", HI=" + registros.leerHi()));
                } else if (op == Opcode.MFHI) {
                    resAluSp = registros.leerHi();
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX: MFHI -> " + resAluSp));
                } else if (op == Opcode.MFLO) {
                    resAluSp = registros.leerLo();
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX: MFLO -> " + resAluSp));
                } else if (op.escribeLink()) {
                    resAluSp = pcActualSinPipeline + 4;
                    pc = op == Opcode.JAL ? calcularDestinoSaltoJ(instActualSinPipeline, pcActualSinPipeline + 4) : valRsSp;
                    mux.pcSrc("Jump/Link -> PC=" + pc);
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX: " + op + " -> PC=" + pc + ", enlace=" + resAluSp));
                } else {
                    resAluSp = alu.ejecutar(aluCtrl, valRsSp, opB, instActualSinPipeline.shamt());
                    if (aluCtrl != AluControl.NOP) {
                        aluDetalle = new AluDetalleDTO(
                                aluCtrl, valRsSp, opB, resAluSp, resAluSp == 0,
                                alu.detectarOverflow(op, valRsSp, opB),
                                instActualSinPipeline.texto());
                    }
                    if (senalesSinPipeline.branch()) {
                        boolean tomado = alu.evaluarSalto(op, valRsSp, valRtSp);
                        if (tomado) {
                            pc = pcActualSinPipeline + 4 + (instActualSinPipeline.inmediato() << 2);
                            mux.pcSrc("1 (Salto tomado -> PC=" + pc + ")");
                        } else {
                            mux.pcSrc("0 (Salto NO tomado)");
                        }
                        eventos.add(EventoCiclo.info(Etapa.EX, "EX: Evalúa salto " + op + " -> " + (tomado ? "TOMADO (PC=" + pc + ")" : "NO TOMADO")));
                    } else if (senalesSinPipeline.jump()) {
                        pc = op == Opcode.JR ? valRsSp : calcularDestinoSaltoJ(instActualSinPipeline, pcActualSinPipeline + 4);
                        mux.pcSrc("Jump -> PC=" + pc);
                        eventos.add(EventoCiclo.info(Etapa.EX, "EX: Salto incondicional " + op + " -> PC=" + pc));
                    } else {
                        eventos.add(EventoCiclo.info(Etapa.EX, "EX: ALU (" + aluCtrl + ") = " + resAluSp));
                    }
                }

                mux.aluSrc(senalesSinPipeline.aluSrc() ? "1 (Inmediato=" + opB + ")" : "0 (Registro Rt=" + opB + ")");
                mux.regDst(senalesSinPipeline.regDst() ? "1 (Rd=" + BancoRegistros.nombreDe(regDestSp) + ")" : "0 (Rt=" + BancoRegistros.nombreDe(regDestSp) + ")");
                componentes.addAll(List.of("ALU", "Control ALU"));
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "EX");
                if (syscallExit) {
                    instruccionesCompletadas++;
                    finalizado = true;
                }
            }
            case 3 -> { // MEM
                etapaNombre = "MEM";
                senalesCiclo = senalesSinPipeline.soloEtapaMem();
                datoMemSp = 0;
                if (senalesSinPipeline.memRead()) {
                    datoMemSp = leerMemoriaSegunOpcode(instActualSinPipeline.opcode(), resAluSp);
                    componentes.add("Memoria Datos (Lectura)");
                    eventos.add(EventoCiclo.info(Etapa.MEM, "MEM: Lee MEM[" + resAluSp + "] = " + datoMemSp));
                } else if (senalesSinPipeline.memWrite()) {
                    escribirMemoriaSegunOpcode(instActualSinPipeline.opcode(), resAluSp, valRtSp);
                    componentes.add("Memoria Datos (Escritura)");
                    eventos.add(EventoCiclo.info(Etapa.MEM, "MEM: Escribe MEM[" + resAluSp + "] <- " + valRtSp));
                } else {
                    eventos.add(EventoCiclo.info(Etapa.MEM, "MEM: Sin acceso a memoria de datos"));
                }
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "MEM");
            }
            case 4 -> { // WB
                etapaNombre = "WB";
                senalesCiclo = senalesSinPipeline.soloEtapaWb();
                if (senalesSinPipeline.regWrite() && regDestSp != 0) {
                    int valorEscribir = senalesSinPipeline.memToReg() ? datoMemSp : resAluSp;
                    registros.escribir(regDestSp, valorEscribir);
                    componentes.add("Banco Registros (Escritura)");
                    mux.memToReg(senalesSinPipeline.memToReg() ? "1 (Memoria=" + valorEscribir + ")" : "0 (ALU=" + valorEscribir + ")");
                    eventos.add(EventoCiclo.info(Etapa.WB, "WB: Escribe " + BancoRegistros.nombreDe(regDestSp) + " <- " + valorEscribir));
                } else {
                    eventos.add(EventoCiclo.info(Etapa.WB, "WB: Sin escritura en banco de registros"));
                }
                instruccionesCompletadas++;
                contabilizarInstruccion(instActualSinPipeline.opcode());
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "WB");
                if (!hayInstruccionEnPc(pc)) {
                    finalizado = true;
                }
            }
        }

        etapaSinPipeline = (etapaSinPipeline + 1) % 5;
        ultimoDatapath = new DatapathCicloDTO(
                senalesCiclo, mux.build(), componentes, OrigenForwarding.NINGUNO, OrigenForwarding.NINGUNO, null,
                false, false, false, aluDetalle, "Sin Pipeline - Etapa activa: " + etapaNombre);
        ultimosEventosTipados = eventos;
        ultimoLog = "Ciclo " + ciclosReloj + " [" + etapaNombre + "]: " + unirMensajes(eventos);
    }

    // =========================================================================
    // MODO 3: MONOCICLO (2.11: 1 ciclo largo por instrucción, CPI = 1.0)
    // =========================================================================
    private void avanzarCicloMonociclo() {
        if (!hayInstruccionEnPc(pc)) {
            finalizado = true;
            ultimosEventosTipados = List.of(EventoCiclo.info(Etapa.SISTEMA, "Programa finalizado."));
            ultimoLog = "Programa finalizado.";
            return;
        }

        int pcActual = pc;
        Instruccion inst = buscarInstruccion(pcActual);
        Opcode op = inst.opcode();
        SenalesControl sc = unidadControl.decodificar(inst);
        int vRs = registros.leer(inst.rs());
        int vRt = registros.leer(inst.rt());
        int opB = sc.aluSrc() ? inst.inmediato() : vRt;

        // Validaciones previas para excepciones precisas
        verificarOverflowConCp0(op, vRs, opB, pcActual);
        int dirMem = alu.ejecutar(sc.aluControl(), vRs, opB, inst.shamt());
        if (sc.memRead() || sc.memWrite()) {
            validarMemoriaConCp0(op, dirMem, pcActual);
        }

        ciclosReloj++;
        int idInst = ++secuenciaInst;
        List<EventoCiclo> eventos = new ArrayList<>();
        List<String> componentes = new ArrayList<>(List.of("PC", "Memoria Instrucciones", unidadControl.nombreComponente(), "Banco Registros", "ALU"));
        EstadoMultiplexores.Builder mux = new EstadoMultiplexores.Builder();
        AluDetalleDTO aluDetalle = null;
        int pcSiguiente = pcActual + 4;
        boolean syscallExit = false;
        int regDest = op == Opcode.JAL ? BancoRegistros.REG_RA : (sc.regDst() ? inst.rd() : inst.rt());
        int resAlu = dirMem;

        if (op == Opcode.SYSCALL) {
            syscallExit = ejecutarSyscall(eventos);
        } else if (op == Opcode.MULT) {
            long prod = (long) vRs * (long) vRt;
            registros.escribirHi((int) (prod >>> 32));
            registros.escribirLo((int) prod);
            eventos.add(EventoCiclo.info(Etapa.EX, "MONOCICLO: MULT -> HI=" + registros.leerHi() + ", LO=" + registros.leerLo()));
        } else if (op == Opcode.DIV) {
            if (vRt != 0) {
                registros.escribirLo(vRs / vRt);
                registros.escribirHi(vRs % vRt);
            }
            eventos.add(EventoCiclo.info(Etapa.EX, "MONOCICLO: DIV -> LO=" + registros.leerLo() + ", HI=" + registros.leerHi()));
        } else if (op == Opcode.MFHI) {
            resAlu = registros.leerHi();
            if (regDest != 0) registros.escribir(regDest, resAlu);
            eventos.add(EventoCiclo.info(Etapa.WB, "MONOCICLO: MFHI " + BancoRegistros.nombreDe(regDest) + " <- " + resAlu));
        } else if (op == Opcode.MFLO) {
            resAlu = registros.leerLo();
            if (regDest != 0) registros.escribir(regDest, resAlu);
            eventos.add(EventoCiclo.info(Etapa.WB, "MONOCICLO: MFLO " + BancoRegistros.nombreDe(regDest) + " <- " + resAlu));
        } else {
            if (sc.aluControl() != AluControl.NOP) {
                aluDetalle = new AluDetalleDTO(sc.aluControl(), vRs, opB, resAlu, resAlu == 0,
                        alu.detectarOverflow(op, vRs, opB), inst.texto());
            }
            int datoMem = 0;
            if (sc.memRead()) {
                datoMem = leerMemoriaSegunOpcode(op, resAlu);
                componentes.add("Memoria Datos (Lectura)");
            } else if (sc.memWrite()) {
                escribirMemoriaSegunOpcode(op, resAlu, vRt);
                componentes.add("Memoria Datos (Escritura)");
            }
            if (sc.branch()) {
                boolean tomado = alu.evaluarSalto(op, vRs, vRt);
                if (tomado) {
                    pcSiguiente = (pcActual + 4) + (inst.inmediato() << 2);
                }
                mux.pcSrc(tomado ? "1 (Tomado -> PC=" + pcSiguiente + ")" : "0 (No tomado)");
            } else if (sc.jump()) {
                if (op.escribeLink()) {
                    resAlu = pcActual + 4;
                }
                pcSiguiente = op.esSaltoRegistro() ? vRs : calcularDestinoSaltoJ(inst, pcActual + 4);
                mux.pcSrc("Jump -> PC=" + pcSiguiente);
            } else {
                mux.pcSrc("0 (PC+4)");
            }
            if (sc.regWrite() && regDest != 0) {
                int val = sc.memToReg() ? datoMem : resAlu;
                registros.escribir(regDest, val);
                mux.memToReg(sc.memToReg() ? "1 (MEM=" + val + ")" : "0 (ALU=" + val + ")");
            }
            eventos.add(EventoCiclo.info(Etapa.EX, "MONOCICLO: Ejecuta " + inst.texto() + " en 1 ciclo largo"));
        }

        pc = pcSiguiente;
        instruccionesCompletadas++;
        contabilizarInstruccion(op);
        registrarEnDiagrama(idInst, pcActual, inst.texto(), ciclosReloj, "SC");
        if (syscallExit || !hayInstruccionEnPc(pc)) {
            finalizado = true;
        }
        ultimoDatapath = new DatapathCicloDTO(
                sc, mux.build(), componentes, OrigenForwarding.NINGUNO, OrigenForwarding.NINGUNO, null,
                false, false, false, aluDetalle, "Monociclo - Ciclo " + ciclosReloj + " (" + inst.texto() + ")");
        ultimosEventosTipados = eventos;
        ultimoLog = "Ciclo " + ciclosReloj + " [MONOCICLO]: " + unirMensajes(eventos);
    }

    // =========================================================================
    // MODO 4: MULTICICLO REAL (2.10: Branch/Jump=3, R/Imm/SW=4, LW=5) + ROM MICROPROGRAMADA (4.2)
    // =========================================================================
    private void avanzarCicloMulticiclo() {
        if (microPcMulti == MemoriaControlRom.UPC_FETCH && !hayInstruccionEnPc(pc)) {
            finalizado = true;
            ultimosEventosTipados = List.of(EventoCiclo.info(Etapa.SISTEMA, "Programa finalizado."));
            ultimoLog = "Programa finalizado.";
            return;
        }

        // Validaciones previas para excepciones precisas
        if (microPcMulti == MemoriaControlRom.UPC_R_EXEC || microPcMulti == MemoriaControlRom.UPC_IMM_EXEC) {
            int opB = senalesSinPipeline.aluSrc() ? instActualSinPipeline.inmediato() : valRtSp;
            verificarOverflowConCp0(instActualSinPipeline.opcode(), valRsSp, opB, pcActualSinPipeline);
        }
        if (microPcMulti == MemoriaControlRom.UPC_MEM_READ || microPcMulti == MemoriaControlRom.UPC_MEM_WRITE) {
            validarMemoriaConCp0(instActualSinPipeline.opcode(), resAluSp, pcActualSinPipeline);
        }

        ciclosReloj++;
        List<EventoCiclo> eventos = new ArrayList<>();
        List<String> componentes = new ArrayList<>();
        EstadoMultiplexores.Builder mux = new EstadoMultiplexores.Builder();
        AluDetalleDTO aluDetalle = null;
        SenalesControl senalesCiclo = SenalesControl.nop();
        UnidadControlMicroprogramada ucMicro = (unidadControl instanceof UnidadControlMicroprogramada u) ? u : null;
        MicroInstruccion microActual = MemoriaControlRom.leer(microPcMulti);
        if (ucMicro != null) {
            ucMicro.establecerMicroPc(microPcMulti);
        }

        Opcode op = instActualSinPipeline.opcode();
        int siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
        boolean finInstruccion = false;
        boolean syscallExit = false;

        switch (microPcMulti) {
            case MemoriaControlRom.UPC_FETCH -> {
                senalesSinPipeline = SenalesControl.nop();
                pcActualSinPipeline = pc;
                instActualSinPipeline = buscarInstruccion(pc);
                idInstSinPipeline = ++secuenciaInst;
                pc = pcActualSinPipeline + 4;
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "IF");
                componentes.addAll(List.of("PC", "Memoria Instrucciones", "IR"));
                mux.pcSrc("0 (PC+4)");
                eventos.add(EventoCiclo.info(Etapa.IF, "IF [uPC=0 FETCH]: Busca " + instActualSinPipeline.texto() + " en PC=" + pcActualSinPipeline));
                siguienteMicroPc = MemoriaControlRom.UPC_DECODE;
            }
            case MemoriaControlRom.UPC_DECODE -> {
                senalesSinPipeline = unidadControl.decodificar(instActualSinPipeline);
                senalesCiclo = senalesSinPipeline;
                valRsSp = registros.leer(instActualSinPipeline.rs());
                valRtSp = registros.leer(instActualSinPipeline.rt());
                op = instActualSinPipeline.opcode();
                regDestSp = op == Opcode.JAL ? BancoRegistros.REG_RA
                        : (senalesSinPipeline.regDst() ? instActualSinPipeline.rd() : instActualSinPipeline.rt());
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "ID");
                componentes.addAll(List.of(unidadControl.nombreComponente(), "Banco Registros", "Extensión Signo"));
                eventos.add(EventoCiclo.info(Etapa.ID, "ID [uPC=1 DECODE]: Decodifica " + instActualSinPipeline.texto()));
                if (op == Opcode.NOP) {
                    finInstruccion = true;
                    siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
                } else if (ucMicro != null && ucMicro.requiereCicloExtraPipeline(op)) {
                    microExtraMultiPendiente = true;
                    siguienteMicroPc = MemoriaControlRom.UPC_ROM_DISPATCH_EXTRA;
                } else {
                    siguienteMicroPc = MemoriaControlRom.dispatch1(op);
                }
            }
            case MemoriaControlRom.UPC_ROM_DISPATCH_EXTRA -> {
                microExtraMultiPendiente = false;
                senalesCiclo = senalesSinPipeline;
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "uROM");
                componentes.add("ROM Control (Dispatch microprogramado)");
                eventos.add(new EventoCiclo(TipoEvento.MICRO_CONTROL, Etapa.CTRL,
                        "uROM [uPC=11 MICRO_DEC]: Ciclo de búsqueda en Memoria de Control para " + instActualSinPipeline.texto()));
                siguienteMicroPc = MemoriaControlRom.dispatch1(op);
            }
            case MemoriaControlRom.UPC_MEM_ADDR -> {
                senalesCiclo = senalesSinPipeline.soloEtapaEx();
                resAluSp = alu.ejecutar(AluControl.ADD, valRsSp, instActualSinPipeline.inmediato(), 0);
                aluDetalle = new AluDetalleDTO(AluControl.ADD, valRsSp, instActualSinPipeline.inmediato(), resAluSp,
                        resAluSp == 0, false, instActualSinPipeline.texto());
                componentes.addAll(List.of("ALU", "ALUOut"));
                mux.aluSrc("1 (Offset=" + instActualSinPipeline.inmediato() + ")");
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "EX");
                eventos.add(EventoCiclo.info(Etapa.EX, "EX [uPC=2 MEM_ADDR]: Dirección = " + resAluSp));
                siguienteMicroPc = MemoriaControlRom.dispatch2(op);
            }
            case MemoriaControlRom.UPC_MEM_READ -> {
                senalesCiclo = senalesSinPipeline.soloEtapaMem();
                datoMemSp = leerMemoriaSegunOpcode(op, resAluSp);
                componentes.addAll(List.of("Memoria Datos (Lectura)", "MDR"));
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "MEM");
                eventos.add(EventoCiclo.info(Etapa.MEM, "MEM [uPC=3 MEM_READ]: MDR <- MEM[" + resAluSp + "] = " + datoMemSp));
                siguienteMicroPc = MemoriaControlRom.UPC_MEM_WB;
            }
            case MemoriaControlRom.UPC_MEM_WB -> {
                senalesCiclo = senalesSinPipeline.soloEtapaWb();
                if (regDestSp != 0) {
                    registros.escribir(regDestSp, datoMemSp);
                }
                componentes.add("Banco Registros (Escritura)");
                mux.memToReg("1 (MDR=" + datoMemSp + ")");
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "WB");
                eventos.add(EventoCiclo.info(Etapa.WB, "WB [uPC=4 MEM_WB]: " + BancoRegistros.nombreDe(regDestSp) + " <- " + datoMemSp));
                finInstruccion = true;
                siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
            }
            case MemoriaControlRom.UPC_MEM_WRITE -> {
                senalesCiclo = senalesSinPipeline.soloEtapaMem();
                escribirMemoriaSegunOpcode(op, resAluSp, valRtSp);
                componentes.add("Memoria Datos (Escritura)");
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "MEM");
                eventos.add(EventoCiclo.info(Etapa.MEM, "MEM [uPC=5 MEM_WRITE]: MEM[" + resAluSp + "] <- " + valRtSp));
                finInstruccion = true;
                siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
            }
            case MemoriaControlRom.UPC_R_EXEC -> {
                senalesCiclo = senalesSinPipeline.soloEtapaEx();
                componentes.addAll(List.of("ALU", "Control ALU", "ALUOut"));
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "EX");
                if (op == Opcode.SYSCALL) {
                    syscallExit = ejecutarSyscall(eventos);
                    finInstruccion = true;
                    siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
                } else if (op == Opcode.MULT) {
                    long prod = (long) valRsSp * (long) valRtSp;
                    registros.escribirHi((int) (prod >>> 32));
                    registros.escribirLo((int) prod);
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX [uPC=6 R_EXEC]: MULT HI=" + registros.leerHi() + ", LO=" + registros.leerLo()));
                    finInstruccion = true;
                    siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
                } else if (op == Opcode.DIV) {
                    if (valRtSp != 0) {
                        registros.escribirLo(valRsSp / valRtSp);
                        registros.escribirHi(valRsSp % valRtSp);
                    }
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX [uPC=6 R_EXEC]: DIV LO=" + registros.leerLo() + ", HI=" + registros.leerHi()));
                    finInstruccion = true;
                    siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
                } else if (op == Opcode.MFHI || op == Opcode.MFLO) {
                    resAluSp = (op == Opcode.MFHI) ? registros.leerHi() : registros.leerLo();
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX [uPC=6 R_EXEC]: " + op + " -> " + resAluSp));
                    siguienteMicroPc = MemoriaControlRom.UPC_R_WB;
                } else {
                    resAluSp = alu.ejecutar(senalesSinPipeline.aluControl(), valRsSp, valRtSp, instActualSinPipeline.shamt());
                    aluDetalle = new AluDetalleDTO(senalesSinPipeline.aluControl(), valRsSp, valRtSp, resAluSp,
                            resAluSp == 0, alu.detectarOverflow(op, valRsSp, valRtSp), instActualSinPipeline.texto());
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX [uPC=6 R_EXEC]: ALU(" + senalesSinPipeline.aluControl() + ") = " + resAluSp));
                    siguienteMicroPc = MemoriaControlRom.UPC_R_WB;
                }
            }
            case MemoriaControlRom.UPC_IMM_EXEC -> {
                senalesCiclo = senalesSinPipeline.soloEtapaEx();
                int imm = instActualSinPipeline.inmediato();
                resAluSp = alu.ejecutar(senalesSinPipeline.aluControl(), valRsSp, imm, 0);
                aluDetalle = new AluDetalleDTO(senalesSinPipeline.aluControl(), valRsSp, imm, resAluSp,
                        resAluSp == 0, alu.detectarOverflow(op, valRsSp, imm), instActualSinPipeline.texto());
                componentes.addAll(List.of("ALU", "ALUOut"));
                mux.aluSrc("1 (Imm=" + imm + ")");
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "EX");
                eventos.add(EventoCiclo.info(Etapa.EX, "EX [uPC=10 IMM_EXEC]: ALU(" + senalesSinPipeline.aluControl() + ") = " + resAluSp));
                siguienteMicroPc = MemoriaControlRom.UPC_R_WB;
            }
            case MemoriaControlRom.UPC_R_WB -> {
                senalesCiclo = senalesSinPipeline.soloEtapaWb();
                if (senalesSinPipeline.regWrite() && regDestSp != 0) {
                    registros.escribir(regDestSp, resAluSp);
                }
                componentes.add("Banco Registros (Escritura)");
                mux.memToReg("0 (ALUOut=" + resAluSp + ")");
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "WB");
                eventos.add(EventoCiclo.info(Etapa.WB, "WB [uPC=7 R_WB]: " + BancoRegistros.nombreDe(regDestSp) + " <- " + resAluSp));
                finInstruccion = true;
                siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
            }
            case MemoriaControlRom.UPC_BRANCH -> {
                senalesCiclo = senalesSinPipeline.soloEtapaEx();
                boolean tomado = alu.evaluarSalto(op, valRsSp, valRtSp);
                if (tomado) {
                    pc = pcActualSinPipeline + 4 + (instActualSinPipeline.inmediato() << 2);
                    mux.pcSrc("1 (Salto tomado -> PC=" + pc + ")");
                } else {
                    mux.pcSrc("0 (Salto NO tomado)");
                }
                componentes.addAll(List.of("ALU", "Control Salto"));
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "EX");
                eventos.add(EventoCiclo.info(Etapa.EX, "EX [uPC=8 BRANCH]: " + op + " -> " + (tomado ? "TOMADO (PC=" + pc + ")" : "NO TOMADO")));
                finInstruccion = true;
                siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
            }
            case MemoriaControlRom.UPC_JUMP -> {
                senalesCiclo = senalesSinPipeline.soloEtapaEx();
                if (op.escribeLink() && regDestSp != 0) {
                    registros.escribir(regDestSp, pcActualSinPipeline + 4);
                }
                pc = op.esSaltoRegistro() ? valRsSp : calcularDestinoSaltoJ(instActualSinPipeline, pcActualSinPipeline + 4);
                mux.pcSrc("Jump -> PC=" + pc);
                componentes.add("Control Salto Incondicional");
                registrarEnDiagrama(idInstSinPipeline, pcActualSinPipeline, instActualSinPipeline.texto(), ciclosReloj, "EX");
                eventos.add(EventoCiclo.info(Etapa.EX, "EX [uPC=9 JUMP]: " + op + " -> PC=" + pc));
                finInstruccion = true;
                siguienteMicroPc = MemoriaControlRom.UPC_FETCH;
            }
        }

        if (ucMicro != null) {
            ucMicro.avanzarMicroSecuenciador(op);
            ucMicro.establecerMicroPc(siguienteMicroPc);
            eventos.add(new EventoCiclo(TipoEvento.MICRO_CONTROL, Etapa.CTRL,
                    "ROM[" + microActual.microPc() + ":" + microActual.etiqueta() + "] -> " + microActual.descripcion()
                            + " | sig uPC=" + siguienteMicroPc));
        }

        microPcMulti = siguienteMicroPc;
        if (finInstruccion) {
            instruccionesCompletadas++;
            contabilizarInstruccion(op);
            if (syscallExit || !hayInstruccionEnPc(pc)) {
                finalizado = true;
            }
        }

        ultimoDatapath = new DatapathCicloDTO(
                senalesCiclo, mux.build(), componentes, OrigenForwarding.NINGUNO, OrigenForwarding.NINGUNO, null,
                false, false, false, aluDetalle,
                "Multiciclo [" + microActual.etiqueta() + " uPC=" + microActual.microPc() + "] - Ciclo " + ciclosReloj);
        ultimosEventosTipados = eventos;
        ultimoLog = "Ciclo " + ciclosReloj + " [" + microActual.etiqueta() + "]: " + unirMensajes(eventos);
    }

    // =========================================================================
    // MODO 2: PIPELINE 5 ETAPAS (IF, ID, EX, MEM, WB en paralelo)
    // =========================================================================
    private void avanzarCicloPipeline() {
        // 0. Pre-cálculo de forwarding EX y validaciones previas (excepciones precisas: 1.10, 2.6, 2.12)
        ForwardingUnit.ResultadoEx fwdEx = forwardingUnit.resolverParaEx(idEx, exMem, memWb, config.forwardingHabilitado());
        if (!exMem.burbuja() && (exMem.senales().memRead() || exMem.senales().memWrite())) {
            validarMemoriaConCp0(exMem.instruccion().opcode(), exMem.resultadoAlu(), exMem.pc());
        }
        if (!idEx.burbuja()) {
            int opBPre = idEx.senales().aluSrc() ? idEx.inmediatoExtendido() : fwdEx.datoRt();
            verificarOverflowConCp0(idEx.instruccion().opcode(), fwdEx.opA(), opBPre, idEx.pc());
        }

        // 0.5. Gestión de caché de datos (D-Cache L1) con penalización por fallo (4.1)
        if (stallCacheDatosRestantes > 0) {
            ciclosReloj++;
            burbujasTotales++;
            stallsCacheCiclos++;
            stallCacheDatosRestantes--;
            if (!exMem.burbuja()) {
                registrarEnDiagrama(exMem.idInst(), exMem.pc(), exMem.instruccion().texto(), ciclosReloj, "CACHE");
            }
            EventoCiclo ev = new EventoCiclo(TipoEvento.STALL_CACHE, Etapa.MEM,
                    "CACHE STALL (D-Cache): esperando recarga de bloque (" + stallCacheDatosRestantes + " ciclos restantes)");
            ultimoDatapath = new DatapathCicloDTO(
                    !idEx.burbuja() ? idEx.senales() : SenalesControl.nop(),
                    EstadoMultiplexores.vacio(), List.of("D-Cache L1 (Miss Stall)"),
                    OrigenForwarding.NINGUNO, OrigenForwarding.NINGUNO, null,
                    false, true, false, null, "Pipeline - D-Cache Stall Ciclo " + ciclosReloj);
            ultimosEventosTipados = List.of(ev);
            ultimoLog = "Ciclo " + ciclosReloj + ": " + ev.mensaje();
            return;
        }
        if (cacheDatos.estaHabilitada() && !exMem.burbuja()
                && (exMem.senales().memRead() || exMem.senales().memWrite())
                && idExMemCacheAtendido != exMem.idInst()) {
            Cache.ResultadoAcceso accD = cacheDatos.acceder(exMem.resultadoAlu(), exMem.senales().memWrite());
            idExMemCacheAtendido = exMem.idInst();
            if (!accD.hit()) {
                ciclosReloj++;
                burbujasTotales++;
                stallsCacheCiclos++;
                stallCacheDatosRestantes = Math.max(0, accD.ciclosPenalizacion() - 1);
                registrarEnDiagrama(exMem.idInst(), exMem.pc(), exMem.instruccion().texto(), ciclosReloj, "CACHE");
                EventoCiclo ev = new EventoCiclo(TipoEvento.STALL_CACHE, Etapa.MEM,
                        "CACHE MISS (D-Cache): fallo en MEM[" + exMem.resultadoAlu() + "] -> penalización "
                                + accD.ciclosPenalizacion() + " ciclos" + (accD.writeBack() ? " [Write-Back]" : ""));
                ultimoDatapath = new DatapathCicloDTO(
                        !idEx.burbuja() ? idEx.senales() : SenalesControl.nop(),
                        EstadoMultiplexores.vacio(), List.of("D-Cache L1 (Miss)"),
                        OrigenForwarding.NINGUNO, OrigenForwarding.NINGUNO, null,
                        false, true, false, null, "Pipeline - D-Cache Miss Ciclo " + ciclosReloj);
                ultimosEventosTipados = List.of(ev);
                ultimoLog = "Ciclo " + ciclosReloj + ": " + ev.mensaje();
                return;
            }
        }

        ciclosReloj++;
        List<EventoCiclo> eventos = new ArrayList<>();
        List<String> componentes = new ArrayList<>();
        EstadoMultiplexores.Builder mux = new EstadoMultiplexores.Builder();

        // Avanzar unidad Mul/Div multiciclo (3.5)
        if (mulDiv.avanzarCiclo(registros)) {
            componentes.add("Unidad Mul/Div (Fin)");
            eventos.add(EventoCiclo.info(Etapa.EX, "MUL/DIV completada -> HI=" + registros.leerHi() + ", LO=" + registros.leerLo()));
        }

        // 1. Etapa WB
        int valorWb = 0;
        boolean escrituraWbDiferida = false;
        if (!memWb.burbuja()) {
            registrarEnDiagrama(memWb.idInst(), memWb.pc(), memWb.instruccion().texto(), ciclosReloj, "WB");
            if (memWb.senales().regWrite() && memWb.regDestino() != 0) {
                valorWb = memWb.senales().memToReg() ? memWb.datoLeidoMem() : memWb.resultadoAlu();
                mux.memToReg(memWb.senales().memToReg() ? "1 (MEM=" + valorWb + ")" : "0 (ALU=" + valorWb + ")");
                componentes.add("Banco Registros (WB)");
                if (config.escrituraMediaCiclo()) {
                    registros.escribir(memWb.regDestino(), valorWb);
                } else {
                    escrituraWbDiferida = true;
                }
                eventos.add(EventoCiclo.info(Etapa.WB, "WB: " + memWb.instruccion().texto() + " escribe "
                        + BancoRegistros.nombreDe(memWb.regDestino()) + " <- " + valorWb));
            } else {
                eventos.add(EventoCiclo.info(Etapa.WB, "WB: Completa " + memWb.instruccion().texto()));
            }
            instruccionesCompletadas++;
            contabilizarInstruccion(memWb.instruccion().opcode());
        }

        // 2. Forwarding para EX y MEM
        forwardingsTotales += fwdEx.conteo();
        List<String> fwds = new ArrayList<>(fwdEx.detalles());
        mux.forwardA(fwdEx.forwardA()).forwardB(fwdEx.forwardB());

        ForwardingUnit.ResultadoMem fwdMem = forwardingUnit.resolverParaMem(exMem, memWb, config.forwardingHabilitado());
        if (fwdMem.conteo() > 0) {
            forwardingsTotales += fwdMem.conteo();
            fwds.add(fwdMem.detalle());
            mux.forwardMem(fwdMem.forwardMem());
        }

        // 3. Etapa MEM
        MemWb nextMemWb = MemWb.crearBurbuja();
        boolean memUsaBus = false;
        if (!exMem.burbuja()) {
            registrarEnDiagrama(exMem.idInst(), exMem.pc(), exMem.instruccion().texto(), ciclosReloj, "MEM");
            int datoLeido = 0;
            if (exMem.senales().memRead()) {
                memUsaBus = true;
                datoLeido = leerMemoriaSegunOpcode(exMem.instruccion().opcode(), exMem.resultadoAlu());
                componentes.add("Memoria Datos (Lectura)");
                eventos.add(EventoCiclo.info(Etapa.MEM, "MEM: " + exMem.instruccion().texto() + " lee MEM[" + exMem.resultadoAlu() + "] = " + datoLeido));
            } else if (exMem.senales().memWrite()) {
                memUsaBus = true;
                int datoAGuardar = fwdMem.datoEscribir();
                escribirMemoriaSegunOpcode(exMem.instruccion().opcode(), exMem.resultadoAlu(), datoAGuardar);
                componentes.add("Memoria Datos (Escritura)");
                eventos.add(EventoCiclo.info(Etapa.MEM, "MEM: " + exMem.instruccion().texto() + " escribe MEM[" + exMem.resultadoAlu() + "] <- " + datoAGuardar));
            } else {
                eventos.add(EventoCiclo.info(Etapa.MEM, "MEM: " + exMem.instruccion().texto() + " pasa sin acceso a memoria"));
            }
            nextMemWb = new MemWb(
                    exMem.idInst(), exMem.pc(), exMem.instruccion(), exMem.senales(),
                    datoLeido, exMem.resultadoAlu(), exMem.regDestino(), false);
        }

        // 4. Etapa EX
        ExMem nextExMem = ExMem.crearBurbuja();
        AluDetalleDTO aluDetalle = null;
        boolean falloPrediccionEx = false;
        int pcCorreccionEx = 0;
        boolean syscallExit = false;
        if (!idEx.burbuja()) {
            registrarEnDiagrama(idEx.idInst(), idEx.pc(), idEx.instruccion().texto(), ciclosReloj, "EX");
            Opcode opEx = idEx.instruccion().opcode();
            int opB = idEx.senales().aluSrc() ? idEx.inmediatoExtendido() : fwdEx.datoRt();
            AluControl aluCtrl = idEx.senales().aluControl();
            int regDest = HazardDetectionUnit.destinoEnIdEx(idEx);
            int dirSalto = idEx.pcMas4() + (idEx.inmediatoExtendido() << 2);
            boolean saltoTomado = false;
            int resAlu;

            if (opEx == Opcode.SYSCALL) {
                syscallExit = ejecutarSyscall(eventos);
                resAlu = 0;
            } else if (opEx.esMulDiv()) {
                mulDiv.iniciar(opEx, fwdEx.opA(), fwdEx.datoRt());
                resAlu = 0;
                componentes.add("Unidad Mul/Div (" + opEx + ")");
                eventos.add(EventoCiclo.info(Etapa.EX, "EX: Inicia " + opEx + " (" + mulDiv.getCiclosRestantes() + " ciclos)"));
            } else if (opEx == Opcode.MFHI) {
                resAlu = registros.leerHi();
                eventos.add(EventoCiclo.info(Etapa.EX, "EX: MFHI -> " + resAlu));
            } else if (opEx == Opcode.MFLO) {
                resAlu = registros.leerLo();
                eventos.add(EventoCiclo.info(Etapa.EX, "EX: MFLO -> " + resAlu));
            } else if (opEx.escribeLink()) {
                resAlu = config.delaySlotHabilitado() ? idEx.pcMas4() + 4 : idEx.pcMas4();
                eventos.add(EventoCiclo.info(Etapa.EX, "EX: " + opEx + " calcula retorno -> " + resAlu));
            } else {
                resAlu = alu.ejecutar(aluCtrl, fwdEx.opA(), opB, idEx.instruccion().shamt());
                if (aluCtrl != AluControl.NOP) {
                    aluDetalle = new AluDetalleDTO(
                            aluCtrl, fwdEx.opA(), opB, resAlu, resAlu == 0,
                            alu.detectarOverflow(opEx, fwdEx.opA(), opB),
                            idEx.instruccion().texto());
                }
                if (idEx.senales().branch() && !config.resolucionSaltoEnId()) {
                    saltoTomado = alu.evaluarSalto(opEx, fwdEx.opA(), fwdEx.datoRt());
                    predictor.actualizar(idEx.pc(), idEx.predichoTomado(), saltoTomado);
                    if (saltoTomado) {
                        btb.actualizar(idEx.pc(), dirSalto);
                    }
                    int destinoEsperado = saltoTomado ? dirSalto : (config.delaySlotHabilitado() ? idEx.pcMas4() + 4 : idEx.pcMas4());
                    boolean aciertoDestino = (!saltoTomado && !idEx.predichoTomado())
                            || (saltoTomado && idEx.predichoTomado() && idEx.destinoPredicho() == dirSalto);
                    if (!aciertoDestino) {
                        falloPrediccionEx = true;
                        riesgosControl++;
                        pcCorreccionEx = destinoEsperado;
                        mux.pcSrc("FLUSH -> PC=" + pcCorreccionEx);
                        eventos.add(new EventoCiclo(TipoEvento.FLUSH_CONTROL, Etapa.EX,
                                "RIESGO CONTROL (EX): Fallo de predicción en " + idEx.instruccion().texto()
                                        + " (real=" + (saltoTomado ? "TOMADO" : "NO_TOMADO") + "). Vaciado (FLUSH) -> PC=" + pcCorreccionEx));
                    } else {
                        eventos.add(new EventoCiclo(TipoEvento.PREDICCION_OK, Etapa.EX,
                                "EX: Predicción correcta en " + idEx.instruccion().texto()));
                    }
                } else {
                    eventos.add(EventoCiclo.info(Etapa.EX, "EX: " + idEx.instruccion().texto() + " -> ALU(" + aluCtrl + ") = " + resAlu));
                }
            }

            componentes.addAll(List.of("ALU", "Control ALU"));
            mux.aluSrc(idEx.senales().aluSrc() ? "1 (Imm=" + opB + ")" : "0 (Rt=" + opB + ")");
            mux.regDst(idEx.senales().regDst() ? "1 (" + BancoRegistros.nombreDe(regDest) + ")" : "0 (" + BancoRegistros.nombreDe(regDest) + ")");

            nextExMem = new ExMem(
                    idEx.idInst(), idEx.pc(), idEx.instruccion(), idEx.senales(),
                    resAlu, fwdEx.datoRt(), regDest, resAlu == 0, dirSalto, saltoTomado, false);
        }

        // Si SYSCALL 10/17 ordena salir, finalizamos limpiamente
        if (syscallExit) {
            instruccionesCompletadas++;
            contabilizarInstruccion(Opcode.SYSCALL);
            if (escrituraWbDiferida) {
                registros.escribir(memWb.regDestino(), valorWb);
            }
            ifId = IfId.crearBurbuja();
            idEx = IdEx.crearBurbuja();
            exMem = ExMem.crearBurbuja();
            memWb = nextMemWb;
            finalizado = true;
            ultimoDatapath = new DatapathCicloDTO(
                    SenalesControl.nop(), mux.build(), componentes, fwdEx.forwardA(), fwdEx.forwardB(), null,
                    false, false, false, aluDetalle, "SYSCALL Exit - Ciclo " + ciclosReloj);
            ultimosEventosTipados = eventos;
            ultimoLog = "Ciclo " + ciclosReloj + ": " + unirMensajes(eventos);
            return;
        }

        // 5. Detección de riesgos (incluyendo ciclo extra de ROM en control microprogramado 1.4/4.2)
        boolean stallDatos = false;
        boolean stallEstructural = false;
        boolean flushControl = false;
        boolean flushIfIdPorEx = falloPrediccionEx && !config.delaySlotHabilitado();

        if (!flushIfIdPorEx && !ifId.burbuja()) {
            if (config.deteccionRiesgosHabilitada()) {
                stallDatos = hazardUnit.detectarRiesgoDatos(ifId.instruccion(), idEx, exMem, memWb, config, mulDiv);
                if (stallDatos) {
                    riesgosDatos++;
                    burbujasTotales++;
                    stallsDatosCiclos++;
                    componentes.add("Unidad Detección Riesgos (STALL)");
                    eventos.add(new EventoCiclo(TipoEvento.STALL_DATOS, Etapa.ID,
                            "RIESGO DATOS (STALL): Burbuja insertada antes de " + ifId.instruccion().texto()));
                }
            } else {
                List<String> avisosRaw = hazardUnit.detectarRawEnObservacion(ifId.instruccion(), idEx, exMem, memWb, config);
                for (String aviso : avisosRaw) {
                    rawNoResueltos++;
                    riesgosDatos++;
                    eventos.add(new EventoCiclo(TipoEvento.RAW_NO_RESUELTO, Etapa.ID, aviso));
                }
            }

            // Unidad Microprogramada en Pipeline: 1 ciclo extra de lectura de ROM para instrucciones complejas
            if (!stallDatos && unidadControl instanceof UnidadControlMicroprogramada ucMicro
                    && ucMicro.requiereCicloExtraPipeline(ifId.instruccion().opcode())
                    && idInstMicroDecodificada != ifId.idInst()) {
                stallDatos = true;
                idInstMicroDecodificada = ifId.idInst();
                burbujasTotales++;
                stallsMicroControlCiclos++;
                ucMicro.establecerMicroPc(MemoriaControlRom.UPC_ROM_DISPATCH_EXTRA);
                ucMicro.decodificar(ifId.instruccion());
                componentes.add("ROM Control (Micro-decodificación)");
                eventos.add(new EventoCiclo(TipoEvento.MICRO_CONTROL, Etapa.ID,
                        "MICRO-CONTROL: Ciclo extra de búsqueda en ROM (uPC=11) para " + ifId.instruccion().texto()));
            }
        }

        if (!falloPrediccionEx && !stallDatos
                && hazardUnit.detectarRiesgoEstructural(memUsaBus, hayInstruccionEnPc(pc), config)) {
            stallEstructural = true;
            riesgosEstructurales++;
            burbujasTotales++;
            stallsEstructuralesCiclos++;
            componentes.add("Riesgo Estructural (Bus Memoria Unificada)");
            eventos.add(new EventoCiclo(TipoEvento.STALL_ESTRUCTURAL, Etapa.IF,
                    "RIESGO ESTRUCTURAL: IF espera porque MEM usa la memoria unificada"));
        }

        // 6. Etapa ID
        IdEx nextIdEx = IdEx.crearBurbuja();
        boolean falloPrediccionId = false;
        boolean saltoIncondicionalId = false;
        int pcDestinoId = 0;

        if (flushIfIdPorEx) {
            flushControl = true;
            if (!ifId.burbuja()) {
                flushesTotales++;
                registrarEnDiagrama(ifId.idInst(), ifId.pc(), ifId.instruccion().texto(), ciclosReloj, "FLUSH");
            }
        } else if (stallDatos) {
            if (!ifId.burbuja()) {
                registrarEnDiagrama(ifId.idInst(), ifId.pc(), ifId.instruccion().texto(), ciclosReloj, "STALL");
            }
        } else if (!ifId.burbuja()) {
            Instruccion instId = ifId.instruccion();
            if (unidadControl instanceof UnidadControlMicroprogramada ucMicro) {
                ucMicro.establecerMicroPc(MemoriaControlRom.dispatch1(instId.opcode()));
            }
            SenalesControl sc = unidadControl.decodificar(instId);
            ForwardingUnit.ResultadoId fwdId = forwardingUnit.resolverParaId(
                    instId, sc, registros.leer(instId.rs()), registros.leer(instId.rt()), exMem, memWb, config);
            int vRs = fwdId.valorRs();
            int vRt = fwdId.valorRt();
            forwardingsTotales += fwdId.conteo();
            fwds.addAll(fwdId.detalles());

            componentes.addAll(List.of(unidadControl.nombreComponente(), "Banco Registros (ID)", "Extensión Signo"));
            registrarEnDiagrama(ifId.idInst(), ifId.pc(), instId.texto(), ciclosReloj, "ID");

            if (sc.jump()) {
                saltoIncondicionalId = true;
                pcDestinoId = instId.opcode().esSaltoRegistro()
                        ? vRs
                        : calcularDestinoSaltoJ(instId, ifId.pcMas4());
                riesgosControl++;
                eventos.add(new EventoCiclo(TipoEvento.FLUSH_CONTROL, Etapa.ID,
                        "ID: Salto incondicional " + instId.texto() + " -> PC=" + pcDestinoId));
            } else if (sc.branch() && config.resolucionSaltoEnId()) {
                boolean tomado = alu.evaluarSalto(instId.opcode(), vRs, vRt);
                predictor.actualizar(ifId.pc(), ifId.predichoTomado(), tomado);
                int dirSalto = ifId.pcMas4() + (instId.inmediato() << 2);
                if (tomado) {
                    btb.actualizar(ifId.pc(), dirSalto);
                }
                int destinoEsperado = tomado ? dirSalto : (config.delaySlotHabilitado() ? ifId.pcMas4() + 4 : ifId.pcMas4());
                boolean aciertoDestino = (!tomado && !ifId.predichoTomado())
                        || (tomado && ifId.predichoTomado() && ifId.destinoPredicho() == dirSalto);
                if (!aciertoDestino) {
                    falloPrediccionId = true;
                    riesgosControl++;
                    pcDestinoId = destinoEsperado;
                    eventos.add(new EventoCiclo(TipoEvento.FLUSH_CONTROL, Etapa.ID,
                            "RIESGO CONTROL (ID): Fallo predicción en " + instId.texto() + " -> PC=" + pcDestinoId));
                } else {
                    eventos.add(new EventoCiclo(TipoEvento.PREDICCION_OK, Etapa.ID,
                            "ID: Predicción correcta en " + instId.texto()));
                }
            } else {
                eventos.add(EventoCiclo.info(Etapa.ID, "ID: Decodifica " + instId.texto()));
            }

            nextIdEx = new IdEx(
                    ifId.idInst(), ifId.pc(), ifId.pcMas4(), instId, sc,
                    vRs, vRt, instId.inmediato(), instId.rs(), instId.rt(), instId.rd(),
                    ifId.predichoTomado(), ifId.destinoPredicho(), false);
        }

        String detalleForwarding = null;
        if (!fwds.isEmpty()) {
            detalleForwarding = String.join(" ; ", fwds);
            componentes.add("Unidad Forwarding");
            eventos.add(new EventoCiclo(TipoEvento.FORWARDING, Etapa.CTRL, "FORWARDING: " + detalleForwarding));
        }

        // 7. Etapa IF (respeta BTB en 2.2, Delay Slot en 2.1 e I-Cache en 4.1)
        IfId nextIfId;
        if (falloPrediccionEx) {
            flushControl = true;
            registrarFlushEnIfSiExiste();
            nextIfId = IfId.crearBurbuja();
            pc = pcCorreccionEx;
            stallCacheInstRestantes = 0;
            pcCacheInstAtendido = Integer.MIN_VALUE;
        } else if (falloPrediccionId || saltoIncondicionalId) {
            stallCacheInstRestantes = 0;
            pcCacheInstAtendido = Integer.MIN_VALUE;
            if (config.delaySlotHabilitado()) {
                // Con delay slot activo, la instrucción en PC (delay slot) se busca y ejecuta normalmente antes de saltar
                if (hayInstruccionEnPc(pc)) {
                    Instruccion instSlot = buscarInstruccion(pc);
                    int idSlot = ++secuenciaInst;
                    registrarEnDiagrama(idSlot, pc, instSlot.texto(), ciclosReloj, "IF");
                    componentes.addAll(List.of("PC", "Memoria Instrucciones", "Delay Slot"));
                    eventos.add(EventoCiclo.info(Etapa.IF, "IF (Delay Slot): Busca " + instSlot.texto() + " en PC=" + pc));
                    nextIfId = new IfId(idSlot, pc, pc + 4, instSlot, false, pc + 4, false);
                } else {
                    nextIfId = IfId.crearBurbuja();
                }
                pc = pcDestinoId;
                mux.pcSrc("DelaySlot -> PC=" + pc);
            } else {
                flushControl = true;
                registrarFlushEnIfSiExiste();
                nextIfId = IfId.crearBurbuja();
                pc = pcDestinoId;
                mux.pcSrc("FLUSH/JUMP -> PC=" + pc);
            }
        } else if (stallDatos) {
            nextIfId = ifId;
        } else if (stallEstructural) {
            nextIfId = IfId.crearBurbuja();
        } else if (hayInstruccionEnPc(pc)) {
            boolean missICache = false;
            if (stallCacheInstRestantes > 0) {
                stallCacheInstRestantes--;
                burbujasTotales++;
                stallsCacheCiclos++;
                missICache = true;
                componentes.add("I-Cache L1 (Miss Stall)");
                eventos.add(new EventoCiclo(TipoEvento.STALL_CACHE, Etapa.IF,
                        "CACHE STALL (I-Cache): esperando bloque en PC=" + pc + " (" + stallCacheInstRestantes + " ciclos restantes)"));
            } else if (cacheInstrucciones.estaHabilitada() && pcCacheInstAtendido != pc) {
                Cache.ResultadoAcceso accI = cacheInstrucciones.acceder(pc, false);
                pcCacheInstAtendido = pc;
                if (!accI.hit()) {
                    stallCacheInstRestantes = Math.max(0, accI.ciclosPenalizacion() - 1);
                    burbujasTotales++;
                    stallsCacheCiclos++;
                    missICache = true;
                    componentes.add("I-Cache L1 (Miss)");
                    eventos.add(new EventoCiclo(TipoEvento.STALL_CACHE, Etapa.IF,
                            "CACHE MISS (I-Cache): fallo en PC=" + pc + " -> penalización " + accI.ciclosPenalizacion() + " ciclos"));
                }
            }

            if (missICache) {
                nextIfId = IfId.crearBurbuja();
            } else {
                pcCacheInstAtendido = Integer.MIN_VALUE;
                Instruccion instIf = buscarInstruccion(pc);
                int idNuevo = ++secuenciaInst;
                boolean pred = false;
                int pcMas4 = pc + 4;
                int siguientePc = pcMas4;
                int destinoPred = pcMas4;

                if (!config.delaySlotHabilitado()) {
                    if (config.btbHabilitada()) {
                        OptionalInt destBtb = btb.buscarDestino(pc);
                        if (destBtb.isPresent() && predictor.predecir(pc)) {
                            pred = true;
                            destinoPred = destBtb.getAsInt();
                            siguientePc = destinoPred;
                        }
                    } else if (instIf.opcode().esSaltoCondicional()) {
                        pred = predictor.predecir(pc);
                        if (pred) {
                            destinoPred = pcMas4 + (instIf.inmediato() << 2);
                            siguientePc = destinoPred;
                        }
                    }
                }

                registrarEnDiagrama(idNuevo, pc, instIf.texto(), ciclosReloj, "IF");
                componentes.addAll(List.of("PC", "Sumador PC+4", "Memoria Instrucciones"));
                mux.pcSrcIfAbsent(pred ? "1 (Predicho Tomado -> PC=" + siguientePc + ")" : "0 (PC+4=" + pcMas4 + ")");
                eventos.add(EventoCiclo.info(Etapa.IF, "IF: Busca " + instIf.texto() + " en PC=" + pc
                        + (pred ? " [Predicción: TOMADO -> " + siguientePc + "]"
                        : (instIf.opcode().esSaltoCondicional() ? " [Predicción: NO_TOMADO]" : ""))));
                nextIfId = new IfId(idNuevo, pc, pcMas4, instIf, pred, destinoPred, false);
                pc = siguientePc;
            }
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
        if (!hayInstruccionEnPc(pc) && !mulDiv.estaOcupada()
                && ifId.burbuja() && idEx.burbuja() && exMem.burbuja() && memWb.burbuja()) {
            finalizado = true;
        }

        SenalesControl senalesActivas = !idEx.burbuja() ? idEx.senales() : SenalesControl.nop();
        ultimoDatapath = new DatapathCicloDTO(
                senalesActivas, mux.build(), componentes, fwdEx.forwardA(), fwdEx.forwardB(), detalleForwarding,
                stallDatos, stallEstructural, flushControl, aluDetalle,
                "Pipeline 5 Etapas - Ciclo " + ciclosReloj);
        ultimosEventosTipados = eventos;
        ultimoLog = "Ciclo " + ciclosReloj + ": " + unirMensajes(eventos);
    }

    private void registrarFlushEnIfSiExiste() {
        if (hayInstruccionEnPc(pc)) {
            Instruccion instFlushed = buscarInstruccion(pc);
            int idFlushed = ++secuenciaInst;
            flushesTotales++;
            registrarEnDiagrama(idFlushed, pc, instFlushed.texto(), ciclosReloj, "FLUSH");
        }
    }

    private void registrarEnDiagrama(int idInst, int pcInst, String texto, int ciclo, String etapa) {
        contabilizarActividadEtapa(etapa);
        if (!registrarDiagrama) return;
        FilaInterna fila = historialDiagrama.get(idInst);
        if (fila == null) {
            if (historialDiagrama.size() >= maxFilasDiagrama) {
                Iterator<Integer> it = historialDiagrama.keySet().iterator();
                if (it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }
            fila = new FilaInterna(idInst, pcInst, texto);
            historialDiagrama.put(idInst, fila);
        }
        fila.etapasPorCiclo.put(ciclo, etapa);
        if (ciclo > fila.ultimoCiclo) {
            fila.ultimoCiclo = ciclo;
        }
    }

    private static String unirMensajes(List<EventoCiclo> eventos) {
        List<String> textos = new ArrayList<>(eventos.size());
        for (EventoCiclo e : eventos) {
            textos.add(e.mensaje());
        }
        return String.join(" | ", textos);
    }

    public EstadoSimulacionDTO estadoActual() {
        return construirEstado(finalizado
                ? (error != null ? "Detenido por fallo: " + error : "Programa finalizado.")
                : "Estado actual (Ciclo " + ciclosReloj + ").");
    }

    public EstadoSimulacionDTO construirEstado(String log) {
        List<FilaEspacioTiempo> diagrama = new ArrayList<>(historialDiagrama.size());
        for (FilaInterna f : historialDiagrama.values()) {
            diagrama.add(aFilaDto(f));
        }

        Integer datoAEscribirMemWb = (!memWb.burbuja() && memWb.senales().regWrite() && memWb.regDestino() != 0)
                ? (memWb.senales().memToReg() ? memWb.datoLeidoMem() : memWb.resultadoAlu())
                : null;

        List<String> mensajesEventos = ultimosEventosTipados.stream().map(EventoCiclo::mensaje).toList();
        Map<String, Integer> memSeg = new LinkedHashMap<>();
        for (Map.Entry<Integer, Integer> e : memoriaDatos.snapshotPalabrasDispersas().entrySet()) {
            memSeg.put(String.format("0x%08X", e.getKey()), e.getValue());
        }

        UnidadControlMicroprogramada.Snapshot microSnap = (unidadControl instanceof UnidadControlMicroprogramada ucMicro)
                ? ucMicro.snapshot()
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
                registros.leerHi(),
                registros.leerLo(),
                cp0.snapshot(),
                microSnap,
                cacheInstrucciones.snapshot(),
                cacheDatos.snapshot(),
                construirMetricasDetalladas(null),
                List.copyOf(salidaConsola),
                memoriaDatos.estadoPalabras(),
                memSeg,
                listadoInstrucciones,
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
                mensajesEventos,
                ultimosEventosTipados,
                log
        );
    }

    public List<FilaEspacioTiempo> filasDiagramaDesdeCiclo(int desdeCiclo) {
        List<FilaEspacioTiempo> delta = new ArrayList<>();
        for (FilaInterna f : historialDiagrama.values()) {
            if (f.ultimoCiclo >= desdeCiclo) {
                delta.add(aFilaDto(f));
            }
        }
        return delta;
    }

    private static FilaEspacioTiempo aFilaDto(FilaInterna f) {
        List<String> ciclos = new ArrayList<>(f.ultimoCiclo);
        for (int c = 1; c <= f.ultimoCiclo; c++) {
            ciclos.add(f.etapasPorCiclo.getOrDefault(c, ""));
        }
        return new FilaEspacioTiempo(f.texto, ciclos);
    }

    private void contabilizarActividadEtapa(String etapa) {
        switch (etapa) {
            case "IF" -> ciclosActivosIf++;
            case "ID" -> ciclosActivosId++;
            case "EX" -> ciclosActivosEx++;
            case "MEM" -> ciclosActivosMem++;
            case "WB" -> ciclosActivosWb++;
            case "SC" -> {
                ciclosActivosIf++;
                ciclosActivosId++;
                ciclosActivosEx++;
                ciclosActivosMem++;
                ciclosActivosWb++;
            }
            default -> {}
        }
    }

    private void contabilizarInstruccion(Opcode op) {
        String cat = clasificarInstruccion(op);
        mezclaInstrucciones.merge(cat, 1, Integer::sum);
    }

    private static String clasificarInstruccion(Opcode op) {
        if (op == null || op == Opcode.NOP) return "NOP";
        if (op == Opcode.SYSCALL) return "SYSCALL";
        if (op.esMulDiv() || op.leeHiLo()) return "MULDIV";
        if (op.esCargaMemoria()) return "LOAD";
        if (op.esEscrituraMemoria()) return "STORE";
        if (op.esSaltoCondicional()) return "BRANCH";
        if (op.esSaltoIncondicional()) return "JUMP";
        return "ALU";
    }

    public static double periodoRelojNsPorDefecto(ConfiguracionProcesador cfg) {
        double base = switch (cfg.modo()) {
            case MONOCICLO -> 10.0;
            case MULTICICLO -> 2.5;
            case SIN_PIPELINE, PIPELINE -> 2.0;
        };
        double factor = cfg.tipoUnidadControl() == ConfiguracionProcesador.TipoControl.MICROPROGRAMADA ? 1.15 : 1.0;
        return Math.round(base * factor * 100.0) / 100.0;
    }

    public MetricasDetalladasDTO construirMetricasDetalladas(Double periodoOverrideNs) {
        double periodo = (periodoOverrideNs != null && periodoOverrideNs > 0)
                ? periodoOverrideNs
                : periodoRelojNsPorDefecto(config);
        double freqMhz = Math.round((1000.0 / periodo) * 100.0) / 100.0;
        double tiempoNs = Math.round(ciclosReloj * periodo * 100.0) / 100.0;

        Map<String, Double> util = new LinkedHashMap<>();
        util.put("IF", porcentaje(ciclosActivosIf, ciclosReloj));
        util.put("ID", porcentaje(ciclosActivosId, ciclosReloj));
        util.put("EX", porcentaje(ciclosActivosEx, ciclosReloj));
        util.put("MEM", porcentaje(ciclosActivosMem, ciclosReloj));
        util.put("WB", porcentaje(ciclosActivosWb, ciclosReloj));

        Map<String, Double> stalls = new LinkedHashMap<>();
        stalls.put("DATOS", porcentaje(stallsDatosCiclos, ciclosReloj));
        stalls.put("ESTRUCTURAL", porcentaje(stallsEstructuralesCiclos, ciclosReloj));
        stalls.put("CACHE", porcentaje(stallsCacheCiclos, ciclosReloj));
        stalls.put("MICRO_CONTROL", porcentaje(stallsMicroControlCiclos, ciclosReloj));
        stalls.put("CONTROL_FLUSH", porcentaje(flushesTotales, Math.max(1, ciclosReloj)));

        return new MetricasDetalladasDTO(periodo, freqMhz, tiempoNs, util, stalls, new LinkedHashMap<>(mezclaInstrucciones));
    }

    private static double porcentaje(int parte, int total) {
        if (total <= 0) return 0.0;
        return Math.round((10000.0 * parte) / total) / 100.0;
    }

    public int getPc() { return pc; }
    public int leerRegistro(int indice) { return registros.leer(indice); }
    public Integer leerPalabraMemoriaSegura(int dirBytes) {
        try {
            return memoriaDatos.leerPalabra(dirBytes);
        } catch (FalloEjecucionException e) {
            return null;
        }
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
    public int getRawNoResueltos() { return rawNoResueltos; }
    public PredictorSaltos getPredictor() { return predictor; }
    public BranchTargetBuffer getBtb() { return btb; }
    public CoprocesadorCp0 getCp0() { return cp0; }
    public List<String> getSalidaConsola() { return List.copyOf(salidaConsola); }
    public Memoria getMemoriaDatos() { return memoriaDatos; }
    public Cache getCacheInstrucciones() { return cacheInstrucciones; }
    public Cache getCacheDatos() { return cacheDatos; }
    public int getHistorialDiagramaSize() { return historialDiagrama.size(); }

    public double cpi() {
        return instruccionesCompletadas == 0 ? 0.0
                : Math.round(100.0 * ciclosReloj / instruccionesCompletadas) / 100.0;
    }
}
