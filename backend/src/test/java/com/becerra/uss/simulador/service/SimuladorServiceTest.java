package com.becerra.uss.simulador.service;

import com.becerra.uss.simulador.DTO.EstadoSimulacionDTO;
import com.becerra.uss.simulador.DTO.RespuestaInicioDTO;
import com.becerra.uss.simulador.DTO.ResultadoComparacionDTO;
import com.becerra.uss.simulador.DTO.SolicitudSimulacionDTO;
import com.becerra.uss.simulador.exception.SimuladorNoInicializadoException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SimuladorServiceTest {

    @Test
    void sesionesNoSobrescribenDefaultSalvoQueSeIndique() {
        SimuladorService service = new SimuladorService(100, 30);
        RespuestaInicioDTO s1 = service.iniciar(null, false);
        assertNotNull(s1.sesionId());

        // Sin usarComoDefault=true, consultar sesión default debe lanzar SimuladorNoInicializadoException
        assertThrows(SimuladorNoInicializadoException.class, () -> service.estado(null));

        // La sesión con su ID sí funciona de forma aislada
        EstadoSimulacionDTO est = service.estado(s1.sesionId());
        assertEquals(0, est.ciclosReloj());

        // Con usarComoDefault=true sí registra la sesión por defecto
        service.iniciar(null, true);
        assertNotNull(service.estado(null));
    }

    @Test
    void compararRespetaEscrituraMediaCicloDelUsuario() {
        SimuladorService service = new SimuladorService(100, 30);
        String progDistancia3 = String.join("\n",
                ".REG $s0 10",
                ".REG $s1 5",
                ".REG $s2 3",
                "ADD $t0, $s0, $s1",
                "NOP",
                "NOP",
                "SUB $t1, $t0, $s2"
        );
        SolicitudSimulacionDTO conMedia = new SolicitudSimulacionDTO(
                null, null, progDistancia3, null, null, null, null, null, true, null, null);
        SolicitudSimulacionDTO sinMedia = new SolicitudSimulacionDTO(
                null, null, progDistancia3, null, null, null, null, null, false, null, null);

        List<ResultadoComparacionDTO> resConMedia = service.comparar(conMedia);
        List<ResultadoComparacionDTO> resSinMedia = service.comparar(sinMedia);

        // Escenario 2: Pipeline SIN Forwarding -> con escrituraMediaCiclo=false debe insertar 1 stall adicional
        assertEquals(0, resConMedia.get(1).burbujas());
        assertEquals(1, resSinMedia.get(1).burbujas());
    }
}
