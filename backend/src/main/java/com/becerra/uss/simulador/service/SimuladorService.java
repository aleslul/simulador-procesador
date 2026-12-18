package com.becerra.uss.simulador.service;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.DTO.RespuestaInicioDTO;
import com.becerra.uss.simulador.DTO.ResultadoComparacionDTO;
import com.becerra.uss.simulador.DTO.SolicitudComparacionPersonalizadaDTO;
import com.becerra.uss.simulador.DTO.SolicitudDepuracionDTO;
import com.becerra.uss.simulador.DTO.SolicitudOperacionDTO;
import com.becerra.uss.simulador.DTO.SolicitudSimulacionDTO;
import com.becerra.uss.simulador.exception.SesionNoEncontradaException;
import com.becerra.uss.simulador.exception.SimuladorNoInicializadoException;
import com.becerra.uss.simulador.exception.SolicitudInvalidaException;
import com.becerra.uss.simulador.model.ConfiguracionProcesador;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.ModoPipeline;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.PoliticaPrediccion;
import com.becerra.uss.simulador.model.ConfiguracionProcesador.TipoControl;
import com.becerra.uss.simulador.model.Ensamblador;
import com.becerra.uss.simulador.model.ProcesadorMips;
import com.becerra.uss.simulador.model.ProgramaEnsamblado;
import com.becerra.uss.simulador.model.ProgramaPorDefecto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class SimuladorService {

    public static final String SESION_POR_DEFECTO = "default";
    public static final int MAX_CICLOS_POR_DEFECTO = 10_000;
    public static final int MAX_CICLOS_LIMITE = 500_000;

    private static final Set<String> OPERACIONES_PERMITIDAS = Set.of(
            "ADD", "SUB", "AND", "OR", "SLT", "ADDI", "LW", "SW", "BEQ", "BNE"
    );

    private final ConcurrentMap<String, Sesion> sesiones = new ConcurrentHashMap<>();
    private final int maxSesiones;
    private final long inactividadMaximaMs;

    public SimuladorService(@Value("${simulador.sesiones.max:500}") int maxSesiones,
                            @Value("${simulador.sesiones.inactividad-minutos:30}") long inactividadMinutos) {
        this.maxSesiones = maxSesiones;
        this.inactividadMaximaMs = inactividadMinutos * 60_000L;
    }

    private static final class Sesion {
        private final ConfiguracionProcesador config;
        private final String programaFuente;
        private ProcesadorMips procesador;
        private volatile long ultimoUsoMs = System.currentTimeMillis();
        private final Set<Integer> breakpointsPc = new HashSet<>();
        private final Set<Integer> watchpointsRegistro = new HashSet<>();
        private final Set<Integer> watchpointsMemoria = new HashSet<>();

        Sesion(ConfiguracionProcesador config, String programaFuente, ProcesadorMips procesador) {
            this.config = config;
            this.programaFuente = programaFuente;
            this.procesador = procesador;
        }

        void tocar() { ultimoUsoMs = System.currentTimeMillis(); }

        synchronized EstadoSimulacionDTO paso() { return procesador.ejecutarCiclo(); }

        synchronized EstadoSimulacionDTO pasoAtras() { return procesador.retrocederCiclo(); }

        synchronized EstadoSimulacionDTO estado() { return procesador.estadoActual(); }

        synchronized SolicitudDepuracionDTO configurarDepuracion(SolicitudDepuracionDTO req) {
            if (req != null) {
                if (req.breakpointsPc() != null) {
                    breakpointsPc.clear();
                    breakpointsPc.addAll(req.breakpointsPc());
                }
                if (req.watchpointsRegistro() != null) {
                    watchpointsRegistro.clear();
                    watchpointsRegistro.addAll(req.watchpointsRegistro());
                }
                if (req.watchpointsMemoria() != null) {
                    watchpointsMemoria.clear();
                    watchpointsMemoria.addAll(req.watchpointsMemoria());
                }
            }
            return new SolicitudDepuracionDTO(
                    Set.copyOf(breakpointsPc),
                    Set.copyOf(watchpointsRegistro),
                    Set.copyOf(watchpointsMemoria));
        }

        synchronized EstadoSimulacionDTO ejecutarTodo(int maxCiclos) {
            int c = 0;
            String motivoParada = null;
            while (!procesador.isFinalizado() && c < maxCiclos) {
                Map<Integer, Integer> regsAntes = capturarRegsObservados();
                Map<Integer, Integer> memAntes = capturarMemObservada();
                procesador.avanzarCiclo();
                c++;
                motivoParada = verificarParadaDepuracion(regsAntes, memAntes);
                if (motivoParada != null) break;
            }
            EstadoSimulacionDTO est = procesador.estadoActual();
            if (motivoParada != null) {
                return est.conLog("Depuración: detenido en ciclo " + est.ciclosReloj() + " (" + motivoParada + ").");
            }
            if (!procesador.isFinalizado()) {
                return est.conLog("Se alcanzó el límite de " + maxCiclos + " ciclos sin terminar.");
            }
            return est.conLog("Ejecución completa en " + est.ciclosReloj()
                    + " ciclos | Instrucciones: " + est.instruccionesCompletadas()
                    + " | CPI: " + est.cpi());
        }

        synchronized EstadoSimulacionDTO ejecutarHastaCiclo(int cicloObjetivo) {
            if (cicloObjetivo < procesador.getCiclosReloj()) {
                // Retrocede usando snapshots si está dentro del historial, o reinicia y avanza desde 0
                while (procesador.getCiclosReloj() > cicloObjetivo && procesador.puedeRetroceder()) {
                    procesador.retrocederCiclo();
                }
                if (procesador.getCiclosReloj() > cicloObjetivo) {
                    reiniciar();
                }
            }
            String motivoParada = null;
            while (!procesador.isFinalizado() && procesador.getCiclosReloj() < cicloObjetivo) {
                Map<Integer, Integer> regsAntes = capturarRegsObservados();
                Map<Integer, Integer> memAntes = capturarMemObservada();
                procesador.avanzarCiclo();
                motivoParada = verificarParadaDepuracion(regsAntes, memAntes);
                if (motivoParada != null) break;
            }
            EstadoSimulacionDTO est = procesador.estadoActual();
            if (motivoParada != null) {
                return est.conLog("Depuración: detenido en ciclo " + est.ciclosReloj() + " (" + motivoParada + ").");
            }
            return est.conLog("Ejecutado hasta ciclo " + est.ciclosReloj() + ".");
        }

        private Map<Integer, Integer> capturarRegsObservados() {
            if (watchpointsRegistro.isEmpty()) return Map.of();
            Map<Integer, Integer> res = new HashMap<>();
            for (Integer reg : watchpointsRegistro) {
                if (reg >= 0 && reg < 32) {
                    res.put(reg, procesador.leerRegistro(reg));
                }
            }
            return res;
        }

        private Map<Integer, Integer> capturarMemObservada() {
            if (watchpointsMemoria.isEmpty()) return Map.of();
            Map<Integer, Integer> res = new HashMap<>();
            for (Integer dir : watchpointsMemoria) {
                res.put(dir, procesador.leerPalabraMemoriaSegura(dir));
            }
            return res;
        }

        private String verificarParadaDepuracion(Map<Integer, Integer> regsAntes, Map<Integer, Integer> memAntes) {
            if (!breakpointsPc.isEmpty() && breakpointsPc.contains(procesador.getPc())) {
                return "Breakpoint alcanzado en PC=" + procesador.getPc();
            }
            for (Map.Entry<Integer, Integer> e : regsAntes.entrySet()) {
                int nuevo = procesador.leerRegistro(e.getKey());
                if (nuevo != e.getValue()) {
                    return "Watchpoint registro " + com.becerra.uss.simulador.model.BancoRegistros.nombreDe(e.getKey())
                            + ": " + e.getValue() + " -> " + nuevo;
                }
            }
            for (Map.Entry<Integer, Integer> e : memAntes.entrySet()) {
                Integer nuevo = procesador.leerPalabraMemoriaSegura(e.getKey());
                if (!Objects.equals(nuevo, e.getValue())) {
                    return "Watchpoint memoria MEM[" + e.getKey() + "]: " + e.getValue() + " -> " + nuevo;
                }
            }
            return null;
        }

        synchronized void reiniciar() {
            this.procesador = new ProcesadorMips(config, Ensamblador.ensamblar(programaFuente));
        }
    }

    public RespuestaInicioDTO iniciar(SolicitudSimulacionDTO s, boolean comoPorDefecto) {
        ConfiguracionProcesador config = construirConfig(s);
        String fuente = obtenerFuente(s);
        ProgramaEnsamblado ensamblado = Ensamblador.ensamblar(fuente);
        ProcesadorMips cpu = new ProcesadorMips(config, ensamblado);

        limpiarSesiones();
        Sesion sesion = new Sesion(config, fuente, cpu);
        String id = UUID.randomUUID().toString();
        sesiones.put(id, sesion);
        if (comoPorDefecto) {
            sesiones.put(SESION_POR_DEFECTO, sesion);
        }
        return new RespuestaInicioDTO(
                id,
                "Simulador MIPS-32 (" + config.modo().name() + ") iniciado.",
                config,
                fuente,
                cpu.estadoActual().diagramaEspacioTiempo());
    }

    public RespuestaInicioDTO iniciarOperacion(SolicitudOperacionDTO s) {
        return iniciarOperacion(s, false);
    }

    public RespuestaInicioDTO iniciarOperacion(SolicitudOperacionDTO s, boolean comoPorDefecto) {
        if (s == null || s.operacion() == null || s.operacion().isBlank()) {
            throw new SolicitudInvalidaException("OPERACION_INVALIDA",
                    "Debe indicar una operación válida: ADD, SUB, AND, OR, SLT, ADDI, LW, SW, BEQ, BNE.");
        }

        String op = s.operacion().trim().toUpperCase(Locale.ROOT);
        if (!OPERACIONES_PERMITIDAS.contains(op)) {
            throw new SolicitudInvalidaException("OPERACION_INVALIDA",
                    "Operación no soportada: '" + s.operacion()
                            + "'. Permitidas: ADD, SUB, AND, OR, SLT, ADDI, LW, SW, BEQ, BNE.");
        }

        int tamMemoria = s.tamMemoriaDatosPalabras() != null
                ? s.tamMemoriaDatosPalabras()
                : ConfiguracionProcesador.porDefecto().tamMemoriaDatosPalabras();
        if (tamMemoria < 8 || tamMemoria > ConfiguracionProcesador.MAX_PALABRAS_MEMORIA) {
            throw new SolicitudInvalidaException("CONFIGURACION_INVALIDA",
                    "tamMemoriaDatosPalabras debe estar entre 8 y " + ConfiguracionProcesador.MAX_PALABRAS_MEMORIA + ".");
        }

        String programa = switch (op) {
            case "ADD", "SUB", "AND", "OR", "SLT" -> {
                int a = validarInt32("a", s.a(), op);
                int b = validarInt32("b", s.b(), op);
                yield String.join("\n",
                        ".REG $t1 " + a,
                        ".REG $t2 " + b,
                        op + " $t0, $t1, $t2");
            }
            case "ADDI" -> {
                int a = validarInt32("a", s.a(), op);
                int imm = validarImm16("b", s.b(), op);
                yield String.join("\n",
                        ".REG $t1 " + a,
                        "ADDI $t0, $t1, " + imm);
            }
            case "LW" -> {
                int dato = validarInt32("a", s.a(), op);
                int dir = validarDireccion(s.direccion(), tamMemoria, op);
                yield String.join("\n",
                        ".DATO " + dir + " " + dato,
                        "LW $t0, " + dir + "($zero)");
            }
            case "SW" -> {
                int valor = validarInt32("a", s.a(), op);
                int dir = validarDireccion(s.direccion(), tamMemoria, op);
                yield String.join("\n",
                        ".REG $t1 " + valor,
                        "SW $t1, " + dir + "($zero)");
            }
            case "BEQ", "BNE" -> {
                int a = validarInt32("a", s.a(), op);
                int b = validarInt32("b", s.b(), op);
                yield String.join("\n",
                        ".REG $t1 " + a,
                        ".REG $t2 " + b,
                        op + " $t1, $t2, FIN",
                        "ADDI $t3, $zero, 1",
                        "FIN: ADDI $t4, $zero, 2");
            }
            default -> throw new SolicitudInvalidaException("OPERACION_INVALIDA", "Operación no soportada: " + op);
        };

        SolicitudSimulacionDTO solicitud = new SolicitudSimulacionDTO(
                s.modo(),
                null,
                programa,
                s.forwardingHabilitado(),
                s.deteccionRiesgosHabilitada(),
                s.prediccionSaltos(),
                s.resolucionSaltoEnId(),
                s.memoriaUnificada(),
                s.escrituraMediaCiclo(),
                s.tipoUnidadControl(),
                tamMemoria
        );
        return iniciar(solicitud, comoPorDefecto);
    }

    public EstadoSimulacionDTO ejecutarPaso(String sesionId) {
        return obtener(sesionId).paso();
    }

    public EstadoSimulacionDTO pasoAtras(String sesionId) {
        return obtener(sesionId).pasoAtras();
    }

    public EstadoSimulacionDTO ejecutarHastaCiclo(String sesionId, int cicloObjetivo) {
        if (cicloObjetivo < 0 || cicloObjetivo > MAX_CICLOS_LIMITE) {
            throw new SolicitudInvalidaException("CICLO_OBJETIVO_INVALIDO",
                    "cicloObjetivo debe estar entre 0 y " + MAX_CICLOS_LIMITE);
        }
        return obtener(sesionId).ejecutarHastaCiclo(cicloObjetivo);
    }

    public SolicitudDepuracionDTO configurarDepuracion(String sesionId, SolicitudDepuracionDTO req) {
        return obtener(sesionId).configurarDepuracion(req);
    }

    public EstadoSimulacionDTO estado(String sesionId) {
        return obtener(sesionId).estado();
    }

    public EstadoSimulacionDTO ejecutarTodo(String sesionId, int maxCiclos) {
        if (maxCiclos < 1 || maxCiclos > MAX_CICLOS_LIMITE) {
            throw new SolicitudInvalidaException("MAX_CICLOS_INVALIDO",
                    "maxCiclos debe estar entre 1 y " + MAX_CICLOS_LIMITE);
        }
        return obtener(sesionId).ejecutarTodo(maxCiclos);
    }

    public EstadoSimulacionDTO reiniciar(String sesionId) {
        Sesion sesion = obtener(sesionId);
        sesion.reiniciar();
        return sesion.estado();
    }

    /**
     * Compara el mismo programa en 6 escenarios clave de arquitectura de procesadores (RA3).
     */
    public List<ResultadoComparacionDTO> comparar(SolicitudSimulacionDTO s) {
        String fuente = obtenerFuente(s);
        ProgramaEnsamblado programa = Ensamblador.ensamblar(fuente);
        ConfiguracionProcesador base = construirConfig(s);

        boolean mediaCiclo = base.escrituraMediaCiclo();
        record Escenario(String nombre, ConfiguracionProcesador cfg) {}
        List<Escenario> escenarios = List.of(
                new Escenario("1. Sin Pipeline (Secuencial 5 ciclos/inst)",
                        new ConfiguracionProcesador(ModoPipeline.SIN_PIPELINE, false, false, PoliticaPrediccion.SIEMPRE_NO_TOMADO, false, false, mediaCiclo, base.tipoUnidadControl(), base.tamMemoriaDatosPalabras())),
                new Escenario("2. Pipeline SIN Forwarding (solo Stalls)",
                        new ConfiguracionProcesador(ModoPipeline.PIPELINE, false, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO, false, false, mediaCiclo, base.tipoUnidadControl(), base.tamMemoriaDatosPalabras())),
                new Escenario("3. Pipeline CON Forwarding (Estático No Tomado)",
                        new ConfiguracionProcesador(ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO, false, false, mediaCiclo, base.tipoUnidadControl(), base.tamMemoriaDatosPalabras())),
                new Escenario("4. Pipeline CON Forwarding + Salto en ID",
                        new ConfiguracionProcesador(ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO, true, false, mediaCiclo, base.tipoUnidadControl(), base.tamMemoriaDatosPalabras())),
                new Escenario("5. Pipeline CON Forwarding + Predictor 2-bits",
                        new ConfiguracionProcesador(ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.DINAMICA_2BIT, false, false, mediaCiclo, base.tipoUnidadControl(), base.tamMemoriaDatosPalabras())),
                new Escenario("6. Pipeline Memoria Unificada (Riesgo Estructural)",
                        new ConfiguracionProcesador(ModoPipeline.PIPELINE, true, true, PoliticaPrediccion.SIEMPRE_NO_TOMADO, false, true, mediaCiclo, base.tipoUnidadControl(), base.tamMemoriaDatosPalabras()))
        );

        List<ProcesadorMips> ejecutados = new ArrayList<>();
        for (Escenario esc : escenarios) {
            ProcesadorMips cpu = new ProcesadorMips(esc.cfg(), programa, false);
            int pasos = 0;
            while (!cpu.isFinalizado() && pasos < MAX_CICLOS_POR_DEFECTO) {
                cpu.avanzarCiclo();
                pasos++;
            }
            ejecutados.add(cpu);
        }

        Integer ciclosBase = (ejecutados.get(0).isFinalizado() && ejecutados.get(0).getError() == null)
                ? ejecutados.get(0).getCiclosReloj()
                : null;

        List<ResultadoComparacionDTO> tabla = new ArrayList<>();
        for (int i = 0; i < escenarios.size(); i++) {
            Escenario esc = escenarios.get(i);
            ProcesadorMips cpu = ejecutados.get(i);
            boolean ok = cpu.isFinalizado() && cpu.getError() == null;
            String err = cpu.getError();
            if (!cpu.isFinalizado()) err = "LIMITE_CICLOS: no terminó en " + MAX_CICLOS_POR_DEFECTO + " ciclos.";

            Double speedup = (ok && ciclosBase != null && cpu.getCiclosReloj() > 0)
                    ? Math.round(100.0 * ciclosBase / cpu.getCiclosReloj()) / 100.0
                    : null;

            double periodoNs = ProcesadorMips.periodoRelojNsPorDefecto(esc.cfg());
            double tiempoNs = Math.round(cpu.getCiclosReloj() * periodoNs * 100.0) / 100.0;
            Double hitI = cpu.getCacheInstrucciones().estaHabilitada()
                    ? cpu.getCacheInstrucciones().tasaAciertosPorcentaje() : null;
            Double hitD = cpu.getCacheDatos().estaHabilitada()
                    ? cpu.getCacheDatos().tasaAciertosPorcentaje() : null;

            tabla.add(new ResultadoComparacionDTO(
                    esc.nombre(),
                    esc.cfg().modo().name(),
                    esc.cfg().forwardingHabilitado(),
                    esc.cfg().memoriaUnificada(),
                    esc.cfg().prediccionSaltos().name(),
                    cpu.getCiclosReloj(),
                    cpu.getInstruccionesCompletadas(),
                    cpu.cpi(),
                    speedup,
                    cpu.getBurbujasTotales(),
                    cpu.getFlushesTotales(),
                    cpu.getForwardingsTotales(),
                    cpu.getRiesgosEstructurales(),
                    cpu.getPredictor().precisionPorcentaje(),
                    ok,
                    err,
                    periodoNs,
                    tiempoNs,
                    hitI,
                    hitD
            ));
        }
        return tabla;
    }

    /**
     * Compara un programa sobre escenarios definidos libremente por el usuario (4.6).
     */
    public List<ResultadoComparacionDTO> compararPersonalizado(SolicitudComparacionPersonalizadaDTO req) {
        if (req == null || req.escenarios() == null || req.escenarios().isEmpty()) {
            SolicitudSimulacionDTO fallback = req == null ? null
                    : new SolicitudSimulacionDTO(null, req.ejemplo(), req.programa(),
                    null, null, null, null, null, null, null, null);
            return comparar(fallback);
        }
        String fuente = (req.programa() != null && !req.programa().isBlank())
                ? req.programa()
                : ProgramaPorDefecto.porClave(req.ejemplo());
        ProgramaEnsamblado programa = Ensamblador.ensamblar(fuente);

        List<ProcesadorMips> ejecutados = new ArrayList<>();
        List<ConfiguracionProcesador> cfgs = new ArrayList<>();
        List<Double> periodos = new ArrayList<>();
        for (SolicitudComparacionPersonalizadaDTO.EscenarioDTO esc : req.escenarios()) {
            ConfiguracionProcesador cfg = construirConfig(esc.configuracion());
            double periodo = (esc.periodoRelojNs() != null && esc.periodoRelojNs() > 0)
                    ? esc.periodoRelojNs()
                    : ProcesadorMips.periodoRelojNsPorDefecto(cfg);
            ProcesadorMips cpu = new ProcesadorMips(cfg, programa, false);
            int pasos = 0;
            while (!cpu.isFinalizado() && pasos < MAX_CICLOS_POR_DEFECTO) {
                cpu.avanzarCiclo();
                pasos++;
            }
            ejecutados.add(cpu);
            cfgs.add(cfg);
            periodos.add(periodo);
        }

        Double tiempoBase = (ejecutados.get(0).isFinalizado() && ejecutados.get(0).getError() == null)
                ? ejecutados.get(0).getCiclosReloj() * periodos.get(0)
                : null;

        List<ResultadoComparacionDTO> tabla = new ArrayList<>();
        for (int i = 0; i < req.escenarios().size(); i++) {
            SolicitudComparacionPersonalizadaDTO.EscenarioDTO esc = req.escenarios().get(i);
            ProcesadorMips cpu = ejecutados.get(i);
            ConfiguracionProcesador cfg = cfgs.get(i);
            double periodo = periodos.get(i);
            double tiempoNs = Math.round(cpu.getCiclosReloj() * periodo * 100.0) / 100.0;
            boolean ok = cpu.isFinalizado() && cpu.getError() == null;
            String err = cpu.getError();
            if (!cpu.isFinalizado()) err = "LIMITE_CICLOS: no terminó en " + MAX_CICLOS_POR_DEFECTO + " ciclos.";
            Double speedup = (ok && tiempoBase != null && tiempoNs > 0)
                    ? Math.round(100.0 * tiempoBase / tiempoNs) / 100.0
                    : null;
            Double hitI = cpu.getCacheInstrucciones().estaHabilitada()
                    ? cpu.getCacheInstrucciones().tasaAciertosPorcentaje() : null;
            Double hitD = cpu.getCacheDatos().estaHabilitada()
                    ? cpu.getCacheDatos().tasaAciertosPorcentaje() : null;
            String nombre = (esc.nombre() != null && !esc.nombre().isBlank())
                    ? esc.nombre() : "Escenario " + (i + 1);

            tabla.add(new ResultadoComparacionDTO(
                    nombre, cfg.modo().name(), cfg.forwardingHabilitado(), cfg.memoriaUnificada(),
                    cfg.prediccionSaltos().name(), cpu.getCiclosReloj(), cpu.getInstruccionesCompletadas(),
                    cpu.cpi(), speedup, cpu.getBurbujasTotales(), cpu.getFlushesTotales(),
                    cpu.getForwardingsTotales(), cpu.getRiesgosEstructurales(),
                    cpu.getPredictor().precisionPorcentaje(), ok, err, periodo, tiempoNs, hitI, hitD
            ));
        }
        return tabla;
    }

    public Map<String, String> ejemplos() {
        return ProgramaPorDefecto.ejemplos();
    }

    private Sesion obtener(String sesionId) {
        String id = (sesionId == null || sesionId.isBlank()) ? SESION_POR_DEFECTO : sesionId;
        Sesion sesion = sesiones.get(id);
        if (sesion == null) {
            if (SESION_POR_DEFECTO.equals(id)) throw new SimuladorNoInicializadoException();
            throw new SesionNoEncontradaException(id);
        }
        sesion.tocar();
        return sesion;
    }

    private ConfiguracionProcesador construirConfig(SolicitudSimulacionDTO s) {
        ConfiguracionProcesador def = ConfiguracionProcesador.porDefecto();
        if (s == null) return def;
        return new ConfiguracionProcesador(
                s.modo() != null ? ModoPipeline.desdeTexto(s.modo()) : def.modo(),
                s.forwardingHabilitado() != null ? s.forwardingHabilitado() : def.forwardingHabilitado(),
                s.deteccionRiesgosHabilitada() != null ? s.deteccionRiesgosHabilitada() : def.deteccionRiesgosHabilitada(),
                s.prediccionSaltos() != null ? PoliticaPrediccion.desdeTexto(s.prediccionSaltos()) : def.prediccionSaltos(),
                s.resolucionSaltoEnId() != null ? s.resolucionSaltoEnId() : def.resolucionSaltoEnId(),
                s.memoriaUnificada() != null ? s.memoriaUnificada() : def.memoriaUnificada(),
                s.escrituraMediaCiclo() != null ? s.escrituraMediaCiclo() : def.escrituraMediaCiclo(),
                s.tipoUnidadControl() != null ? TipoControl.desdeTexto(s.tipoUnidadControl()) : def.tipoUnidadControl(),
                s.tamMemoriaDatosPalabras() != null ? s.tamMemoriaDatosPalabras() : def.tamMemoriaDatosPalabras(),
                s.delaySlotHabilitado() != null ? s.delaySlotHabilitado() : def.delaySlotHabilitado(),
                s.btbHabilitada() != null ? s.btbHabilitada() : def.btbHabilitada(),
                s.tamanoTablaPredictor() != null ? s.tamanoTablaPredictor() : def.tamanoTablaPredictor(),
                s.mapaMemoriaEstandar() != null ? s.mapaMemoriaEstandar() : def.mapaMemoriaEstandar(),
                s.cacheInstrucciones() != null ? s.cacheInstrucciones() : def.cacheInstrucciones(),
                s.cacheDatos() != null ? s.cacheDatos() : def.cacheDatos()
        );
    }

    private String obtenerFuente(SolicitudSimulacionDTO s) {
        if (s != null && s.programa() != null && !s.programa().isBlank()) {
            return s.programa();
        }
        return ProgramaPorDefecto.porClave(s != null ? s.ejemplo() : null);
    }

    private int validarInt32(String campo, Long valor, String op) {
        if (valor == null) {
            throw new SolicitudInvalidaException("PARAMETRO_REQUERIDO",
                    "El campo '" + campo + "' es obligatorio para la operación " + op + ".");
        }
        if (valor < Integer.MIN_VALUE || valor > Integer.MAX_VALUE) {
            throw new SolicitudInvalidaException("VALOR_FUERA_DE_RANGO",
                    "El campo '" + campo + "' (" + valor + ") está fuera del rango de 32 bits con signo ("
                            + Integer.MIN_VALUE + " a " + Integer.MAX_VALUE + ").");
        }
        return valor.intValue();
    }

    private int validarImm16(String campo, Long valor, String op) {
        if (valor == null) {
            throw new SolicitudInvalidaException("PARAMETRO_REQUERIDO",
                    "El campo '" + campo + "' (inmediato) es obligatorio para " + op + ".");
        }
        if (valor < -32768 || valor > 32767) {
            throw new SolicitudInvalidaException("VALOR_FUERA_DE_RANGO",
                    "El inmediato '" + campo + "' (" + valor + ") debe estar entre -32768 y 32767 (16 bits con signo).");
        }
        return valor.intValue();
    }

    private int validarDireccion(Long direccion, int tamMemoriaPalabras, String op) {
        if (direccion == null) {
            throw new SolicitudInvalidaException("PARAMETRO_REQUERIDO",
                    "El campo 'direccion' es obligatorio para la operación " + op + ".");
        }
        int maxDir = (tamMemoriaPalabras - 1) * 4;
        if (direccion < 0 || direccion > maxDir) {
            throw new SolicitudInvalidaException("DIRECCION_FUERA_DE_RANGO",
                    "La dirección " + direccion + " está fuera de rango (válido: 0 a " + maxDir + ").");
        }
        if (direccion % 4 != 0) {
            throw new SolicitudInvalidaException("DIRECCION_NO_ALINEADA",
                    "La dirección " + direccion + " debe ser múltiplo de 4.");
        }
        return direccion.intValue();
    }

    private void limpiarSesiones() {
        long limite = System.currentTimeMillis() - inactividadMaximaMs;
        sesiones.entrySet().removeIf(e -> e.getValue().ultimoUsoMs < limite);
        while (!sesiones.isEmpty() && sesiones.size() >= maxSesiones) {
            sesiones.entrySet().stream()
                    .min((a, b) -> Long.compare(a.getValue().ultimoUsoMs, b.getValue().ultimoUsoMs))
                    .ifPresent(e -> sesiones.remove(e.getKey()));
        }
    }
}