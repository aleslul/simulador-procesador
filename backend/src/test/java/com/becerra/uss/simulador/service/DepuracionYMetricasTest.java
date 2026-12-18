package com.becerra.uss.simulador.service;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.DTO.RespuestaInicioDTO;
import com.becerra.uss.simulador.DTO.ResultadoComparacionDTO;
import com.becerra.uss.simulador.DTO.SolicitudComparacionPersonalizadaDTO;
import com.becerra.uss.simulador.DTO.SolicitudComparacionPersonalizadaDTO.EscenarioDTO;
import com.becerra.uss.simulador.DTO.SolicitudDepuracionDTO;
import com.becerra.uss.simulador.DTO.SolicitudSimulacionDTO;
import com.becerra.uss.simulador.model.BancoRegistros;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DepuracionYMetricasTest {

    @Test
    void pasoAtrasYEjecutarHastaCiclo_restauranEstadoExactamente() {
        SimuladorService service = new SimuladorService(50, 30);
        SolicitudSimulacionDTO req = new SolicitudSimulacionDTO(
                "PIPELINE", "RIESGO_LOAD_USE", null, true, true, null, null, null, null, null, null);
        RespuestaInicioDTO inicio = service.iniciar(req, false);
        String id = inicio.sesionId();

        EstadoSimulacionDTO c5 = service.ejecutarHastaCiclo(id, 5);
        assertEquals(5, c5.ciclosReloj());

        EstadoSimulacionDTO c8 = service.ejecutarHastaCiclo(id, 8);
        assertEquals(8, c8.ciclosReloj());

        EstadoSimulacionDTO c7 = service.pasoAtras(id);
        assertEquals(7, c7.ciclosReloj());

        // Retroceder con ejecutarHastaCiclo a un ciclo anterior
        EstadoSimulacionDTO c5OtraVez = service.ejecutarHastaCiclo(id, 5);
        assertEquals(5, c5OtraVez.ciclosReloj());
        assertEquals(c5.bancoRegistros(), c5OtraVez.bancoRegistros());
        assertArrayEquals(c5.memoriaDatos(), c5OtraVez.memoriaDatos());
        assertEquals(c5.pc(), c5OtraVez.pc());
    }

    @Test
    void breakpointsYWatchpoints_detienenEjecucionEnElMomentoExacto() {
        SimuladorService service = new SimuladorService(50, 30);
        SolicitudSimulacionDTO req = new SolicitudSimulacionDTO(
                "PIPELINE", "BASICO_SIN_RIESGOS", null, true, true, null, null, null, null, null, null);
        String id = service.iniciar(req, false).sesionId();

        // Breakpoint en PC = 8
        service.configurarDepuracion(id, new SolicitudDepuracionDTO(Set.of(8), Set.of(), Set.of()));
        EstadoSimulacionDTO detBp = service.ejecutarTodo(id, 100);
        assertFalse(detBp.finalizado());
        assertEquals(8, detBp.pc());
        assertTrue(detBp.logCiclo().contains("Breakpoint"));

        // Watchpoint sobre $t0 (registro 8): debe detenerse en el ciclo que escribe $t0 = 15
        service.reiniciar(id);
        service.configurarDepuracion(id, new SolicitudDepuracionDTO(Set.of(), Set.of(BancoRegistros.indiceDe("$t0")), Set.of()));
        EstadoSimulacionDTO detWp = service.ejecutarTodo(id, 100);
        assertEquals(15, detWp.bancoRegistros().get("$t0"));
        assertTrue(detWp.logCiclo().contains("Watchpoint registro $t0"));
    }

    @Test
    void metricasDetalladasYComparativaPersonalizada_calculanTiempoCpuYMezcla() {
        SimuladorService service = new SimuladorService(50, 30);
        SolicitudSimulacionDTO req = new SolicitudSimulacionDTO(
                "PIPELINE", "BASICO_SIN_RIESGOS", null, true, true, null, null, null, null, null, null);
        String id = service.iniciar(req, false).sesionId();
        EstadoSimulacionDTO fin = service.ejecutarTodo(id, 100);

        assertNotNull(fin.metricasDetalladas());
        assertEquals(2.0, fin.metricasDetalladas().periodoRelojNs());
        assertEquals(500.0, fin.metricasDetalladas().frecuenciaMhz());
        assertEquals(18.0, fin.metricasDetalladas().tiempoEjecucionNs()); // 9 ciclos * 2.0 ns
        assertEquals(4, fin.metricasDetalladas().mezclaInstrucciones().get("ALU"));
        assertEquals(1, fin.metricasDetalladas().mezclaInstrucciones().get("LOAD"));
        assertTrue(fin.metricasDetalladas().utilizacionEtapasPorcentaje().get("IF") > 0);

        // Comparativa personalizada: Monociclo (10 ns) vs Multiciclo (2.5 ns) vs Pipeline (2.0 ns)
        SolicitudComparacionPersonalizadaDTO compReq = new SolicitudComparacionPersonalizadaDTO(
                "BASICO_SIN_RIESGOS", null, List.of(
                        new EscenarioDTO("Monociclo 100MHz",
                                new SolicitudSimulacionDTO("MONOCICLO", null, null, false, false, null, null, null, null, null, null),
                                10.0),
                        new EscenarioDTO("Multiciclo 400MHz",
                                new SolicitudSimulacionDTO("MULTICICLO", null, null, false, false, null, null, null, null, null, null),
                                2.5),
                        new EscenarioDTO("Pipeline 500MHz",
                                new SolicitudSimulacionDTO("PIPELINE", null, null, true, true, null, null, null, null, null, null),
                                2.0)
                ));
        List<ResultadoComparacionDTO> res = service.compararPersonalizado(compReq);
        assertEquals(3, res.size());
        assertEquals(50.0, res.get(0).tiempoEjecucionNs()); // 5 ciclos * 10 ns
        assertEquals(18.0, res.get(2).tiempoEjecucionNs()); // 9 ciclos * 2 ns
        assertTrue(res.get(2).speedupVsSinPipeline() > 2.5, "Pipeline 500MHz debe ser >2.5x más rápido en tiempo CPU que Monociclo 100MHz");
    }
}
