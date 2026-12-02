package com.becerra.uss.simulador.DTO;

import com.becerra.uss.simulador.model.ConfiguracionProcesador;

public record RespuestaInicioDTO(
        String sesionId,
        String mensaje,
        ConfiguracionProcesador configuracion,
        String programa) {
}