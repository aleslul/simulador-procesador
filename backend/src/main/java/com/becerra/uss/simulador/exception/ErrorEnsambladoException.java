package com.becerra.uss.simulador.exception;

import java.util.List;
import java.util.stream.Collectors;

/** Error(es) de sintaxis en el programa ensamblador, con el número de línea (1 = primera línea; 0 = sin línea). */
public class ErrorEnsambladoException extends SolicitudInvalidaException {

    public record ErrorLinea(int linea, String mensaje) {
        public String formateado() {
            return linea > 0 ? "Línea " + linea + ": " + mensaje : mensaje;
        }
    }

    private final int linea;
    private final List<ErrorLinea> errores;

    public ErrorEnsambladoException(int linea, String mensaje) {
        this(List.of(new ErrorLinea(linea, mensaje)));
    }

    public ErrorEnsambladoException(List<ErrorLinea> errores) {
        super("ERROR_ENSAMBLADO", construirMensaje(errores));
        this.errores = List.copyOf(errores);
        this.linea = this.errores.isEmpty() ? 0 : this.errores.get(0).linea();
    }

    private static String construirMensaje(List<ErrorLinea> errores) {
        if (errores == null || errores.isEmpty()) {
            return "Error de ensamblado.";
        }
        if (errores.size() == 1) {
            return errores.get(0).formateado();
        }
        return errores.stream()
                .map(ErrorLinea::formateado)
                .collect(Collectors.joining(" | "));
    }

    public int getLinea() {
        return linea;
    }

    public List<ErrorLinea> getErrores() {
        return errores;
    }
}
