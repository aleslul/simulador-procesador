package com.becerra.uss.simulador.model;

/**
 * Unidad de Control Microprogramada real (1.4, 4.2):
 * utiliza MemoriaControlRom, mantiene el micro-PC (uPC), ejecuta el secuenciador
 * y tiene efecto real en ciclos (micro-decodificación en ROM) y periodo de reloj.
 */
public final class UnidadControlMicroprogramada implements UnidadControl {

    private int microPc = MemoriaControlRom.UPC_FETCH;
    private int microInstruccionesEjecutadas = 0;

    @Override
    public SenalesControl decodificar(Instruccion instruccion) {
        if (instruccion == null) {
            return SenalesControl.nop();
        }
        microInstruccionesEjecutadas++;
        return SenalesControl.para(instruccion.opcode());
    }

    public MicroInstruccion microInstruccionActual() {
        return MemoriaControlRom.leer(microPc);
    }

    public MicroInstruccion avanzarMicroSecuenciador(Opcode op) {
        MicroInstruccion ejecutada = MemoriaControlRom.leer(microPc);
        microInstruccionesEjecutadas++;
        microPc = MemoriaControlRom.siguienteMicroPc(microPc, op);
        return ejecutada;
    }

    public void establecerMicroPc(int uPc) {
        this.microPc = uPc;
    }

    public int getMicroPc() {
        return microPc;
    }

    public int getMicroInstruccionesEjecutadas() {
        return microInstruccionesEjecutadas;
    }

    @Override
    public ConfiguracionProcesador.TipoControl tipo() {
        return ConfiguracionProcesador.TipoControl.MICROPROGRAMADA;
    }

    @Override
    public String nombreComponente() {
        return "Unidad Control (MICROPROGRAMADA - ROM uPC=" + microPc + ")";
    }

    /**
     * En modo Pipeline, las instrucciones complejas (memoria, saltos, mul/div) requieren
     * 1 ciclo adicional de acceso a la ROM de control en ID.
     */
    @Override
    public int ciclosExtraDecodificacion() {
        return 1;
    }

    public boolean requiereCicloExtraPipeline(Opcode op) {
        return op != null && (op.esAccesoMemoria() || op.esSaltoCondicional() || op.esMulDiv());
    }

    @Override
    public double factorPeriodoReloj() {
        return 1.15;
    }

    public Snapshot snapshot() {
        MicroInstruccion actual = microInstruccionActual();
        return new Snapshot(
                tipo().name(),
                microPc,
                actual.etiqueta(),
                actual.secuenciamiento().name(),
                actual.descripcion(),
                microInstruccionesEjecutadas,
                MemoriaControlRom.todas().size());
    }

    public void restaurar(Snapshot s) {
        if (s == null) return;
        this.microPc = s.microPc();
        this.microInstruccionesEjecutadas = s.microInstruccionesEjecutadas();
    }

    public record Snapshot(
            String tipoControl,
            int microPc,
            String etiquetaActual,
            String secuenciamiento,
            String microInstruccionActual,
            int microInstruccionesEjecutadas,
            int tamanoRom) {}
}
