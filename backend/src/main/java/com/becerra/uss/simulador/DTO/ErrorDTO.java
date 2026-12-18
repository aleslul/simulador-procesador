package com.becerra.uss.simulador.DTO;

import java.util.List;

/** Cuerpo estándar de las respuestas de error (la línea y lista de errores se informan en errores de ensamblado). */
public record ErrorDTO(
        String codigo,
        String mensaje,
        Integer linea,
        List<ErrorLineaDTO> errores) {

    public record ErrorLineaDTO(int linea, String mensaje) {}

    public ErrorDTO(String codigo, String mensaje, Integer linea) {
        this(codigo, mensaje, linea, null);
    }
}
