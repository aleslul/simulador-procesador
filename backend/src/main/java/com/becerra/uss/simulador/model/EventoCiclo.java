package com.becerra.uss.simulador.model;

/** Evento estructurado ocurrido durante un ciclo de reloj del procesador. */
public record EventoCiclo(TipoEvento tipo, Etapa etapa, String mensaje) {

    public enum TipoEvento {
        INFO,
        FORWARDING,
        STALL_DATOS,
        STALL_ESTRUCTURAL,
        STALL_CACHE,
        STALL_MULDIV,
        FLUSH_CONTROL,
        RAW_NO_RESUELTO,
        PREDICCION_OK,
        EXCEPCION,
        SYSCALL,
        MICRO_CONTROL
    }

    public enum Etapa {
        IF, ID, EX, MEM, WB, CTRL, SISTEMA
    }

    public static EventoCiclo info(Etapa etapa, String mensaje) {
        return new EventoCiclo(TipoEvento.INFO, etapa, mensaje);
    }
}
