package com.becerra.uss.simulador.model;

/**
 * Coprocesador 0 (CP0) de MIPS-32 para manejo de excepciones precisas (2.6, 2.12).
 * Registros: BadVAddr ($8), Status ($12), Cause ($13), EPC ($14).
 */
public final class CoprocesadorCp0 {

    public static final int EXC_ADEL = 4;  // Address Error Load / Fetch
    public static final int EXC_ADES = 5;  // Address Error Store
    public static final int EXC_SYS = 8;   // Syscall
    public static final int EXC_RI = 10;   // Reserved Instruction
    public static final int EXC_OV = 12;   // Arithmetic Overflow

    private int badVAddr = 0;
    private int status = 0x0000_FF11; // Interrupciones habilitadas por defecto
    private int cause = 0;
    private int epc = 0;
    private String ultimaExcepcion = null;

    public void registrarExcepcion(int codigoExc, int pcFallo, Integer direccionInvalida, String descripcion) {
        this.epc = pcFallo;
        this.cause = (codigoExc & 0x1F) << 2;
        this.status = this.status | 0x02; // EXL = 1 (Exception Level)
        if (direccionInvalida != null) {
            this.badVAddr = direccionInvalida;
        }
        this.ultimaExcepcion = descripcion;
    }

    public int getBadVAddr() { return badVAddr; }
    public int getStatus() { return status; }
    public int getCause() { return cause; }
    public int getExcCode() { return (cause >>> 2) & 0x1F; }
    public int getEpc() { return epc; }
    public String getUltimaExcepcion() { return ultimaExcepcion; }

    public Snapshot snapshot() {
        return new Snapshot(badVAddr, status, cause, getExcCode(), epc, ultimaExcepcion);
    }

    public void restaurar(Snapshot s) {
        if (s == null) return;
        this.badVAddr = s.badVAddr();
        this.status = s.status();
        this.cause = s.cause();
        this.epc = s.epc();
        this.ultimaExcepcion = s.ultimaExcepcion();
    }

    public record Snapshot(int badVAddr, int status, int cause, int excCode, int epc, String ultimaExcepcion) {}
}
