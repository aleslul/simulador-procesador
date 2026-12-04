package com.becerra.uss.simulador.DTO;

import com.becerra.uss.simulador.model.ConfiguracionProcesador;

import java.util.List;

public record RespuestaInicioDTO(
        String sesionId,
        String mensaje,
        ConfiguracionProcesador configuracion,
        String programa,
        List<FilaEspacioTiempo> diagramaEspacioTiempo) {
}