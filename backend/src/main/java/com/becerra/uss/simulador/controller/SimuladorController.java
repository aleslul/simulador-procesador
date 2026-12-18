package com.becerra.uss.simulador.controller;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.DTO.RespuestaInicioDTO;
import com.becerra.uss.simulador.DTO.ResultadoComparacionDTO;
import com.becerra.uss.simulador.DTO.SolicitudComparacionPersonalizadaDTO;
import com.becerra.uss.simulador.DTO.SolicitudDepuracionDTO;
import com.becerra.uss.simulador.DTO.SolicitudOperacionDTO;
import com.becerra.uss.simulador.DTO.SolicitudSimulacionDTO;
import com.becerra.uss.simulador.service.SimuladorService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/simulador")
public class SimuladorController {

    private final SimuladorService simuladorService;

    public SimuladorController(SimuladorService simuladorService) {
        this.simuladorService = simuladorService;
    }

    @PostMapping("/sesiones")
    public RespuestaInicioDTO crearSesion(
            @RequestBody(required = false) SolicitudSimulacionDTO solicitud,
            @RequestParam(value = "usarComoDefault", defaultValue = "false") boolean usarComoDefault) {
        return simuladorService.iniciar(solicitud, usarComoDefault);
    }

    @PostMapping("/operaciones")
    public RespuestaInicioDTO crearSesionOperacion(
            @RequestBody(required = false) SolicitudOperacionDTO solicitud,
            @RequestParam(value = "usarComoDefault", defaultValue = "false") boolean usarComoDefault) {
        return simuladorService.iniciarOperacion(solicitud, usarComoDefault);
    }

    @PostMapping("/paso")
    public EstadoSimulacionDTO paso(@RequestParam(value = "sesionId", required = false) String sesionId) {
        return simuladorService.ejecutarPaso(sesionId);
    }

    @PostMapping("/paso-atras")
    public EstadoSimulacionDTO pasoAtras(@RequestParam(value = "sesionId", required = false) String sesionId) {
        return simuladorService.pasoAtras(sesionId);
    }

    @PostMapping("/ejecutar-hasta")
    public EstadoSimulacionDTO ejecutarHasta(
            @RequestParam(value = "sesionId", required = false) String sesionId,
            @RequestParam(value = "cicloObjetivo") int cicloObjetivo) {
        return simuladorService.ejecutarHastaCiclo(sesionId, cicloObjetivo);
    }

    @PostMapping("/depuracion")
    public SolicitudDepuracionDTO configurarDepuracion(
            @RequestParam(value = "sesionId", required = false) String sesionId,
            @RequestBody(required = false) SolicitudDepuracionDTO solicitud) {
        return simuladorService.configurarDepuracion(sesionId, solicitud);
    }

    @GetMapping("/estado")
    public EstadoSimulacionDTO estado(@RequestParam(value = "sesionId", required = false) String sesionId) {
        return simuladorService.estado(sesionId);
    }

    @PostMapping("/ejecutar-todo")
    public EstadoSimulacionDTO ejecutarTodo(
            @RequestParam(value = "sesionId", required = false) String sesionId,
            @RequestParam(value = "maxCiclos", defaultValue = "" + SimuladorService.MAX_CICLOS_POR_DEFECTO) int maxCiclos) {
        return simuladorService.ejecutarTodo(sesionId, maxCiclos);
    }

    @PostMapping("/reset")
    public EstadoSimulacionDTO reset(@RequestParam(value = "sesionId", required = false) String sesionId) {
        return simuladorService.reiniciar(sesionId);
    }

    @PostMapping("/comparar")
    public List<ResultadoComparacionDTO> comparar(@RequestBody(required = false) SolicitudSimulacionDTO solicitud) {
        return simuladorService.comparar(solicitud);
    }

    @PostMapping("/comparar-personalizado")
    public List<ResultadoComparacionDTO> compararPersonalizado(
            @RequestBody(required = false) SolicitudComparacionPersonalizadaDTO solicitud) {
        return simuladorService.compararPersonalizado(solicitud);
    }

    @GetMapping("/comparar")
    public List<ResultadoComparacionDTO> compararPorEjemplo(
            @RequestParam(value = "ejemplo", defaultValue = "RIESGO_LOAD_USE") String ejemplo) {
        return simuladorService.comparar(new SolicitudSimulacionDTO(
                null, ejemplo, null, null, null, null, null, null, null, null, null));
    }

    @GetMapping("/ejemplos")
    public Map<String, String> ejemplos() {
        return simuladorService.ejemplos();
    }
}