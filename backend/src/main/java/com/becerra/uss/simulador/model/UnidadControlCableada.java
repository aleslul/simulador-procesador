package com.becerra.uss.simulador.model;

/** Unidad de Control Cableada (Hardwired): decodificación combinacional directa en 1 ciclo. */
public final class UnidadControlCableada implements UnidadControl {

    @Override
    public SenalesControl decodificar(Instruccion instruccion) {
        if (instruccion == null) {
            return SenalesControl.nop();
        }
        return SenalesControl.para(instruccion.opcode());
    }

    @Override
    public ConfiguracionProcesador.TipoControl tipo() {
        return ConfiguracionProcesador.TipoControl.CABLEADA;
    }

    @Override
    public String nombreComponente() {
        return "Unidad Control (CABLEADA)";
    }
}
