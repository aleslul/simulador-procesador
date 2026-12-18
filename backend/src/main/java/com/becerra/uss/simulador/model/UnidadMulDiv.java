package com.becerra.uss.simulador.model;

/**
 * Unidad funcional multiciclo de multiplicación y división (3.5).
 * Modela latencia variable en EX y genera stalls estructurales (otra MULT/DIV)
 * y de datos (MFHI/MFLO mientras la unidad sigue ocupada).
 */
public final class UnidadMulDiv {

    public static final int LATENCIA_MULT_DEFECTO = 3;
    public static final int LATENCIA_DIV_DEFECTO = 6;

    private final int latenciaMult;
    private final int latenciaDiv;

    private boolean ocupada = false;
    private int ciclosRestantes = 0;
    private Opcode operacionActiva = null;
    private int resultadoHi = 0;
    private int resultadoLo = 0;

    public UnidadMulDiv() {
        this(LATENCIA_MULT_DEFECTO, LATENCIA_DIV_DEFECTO);
    }

    public UnidadMulDiv(int latenciaMult, int latenciaDiv) {
        this.latenciaMult = Math.max(1, latenciaMult);
        this.latenciaDiv = Math.max(1, latenciaDiv);
    }

    public boolean estaOcupada() {
        return ocupada;
    }

    public int getCiclosRestantes() {
        return ciclosRestantes;
    }

    public Opcode getOperacionActiva() {
        return operacionActiva;
    }

    public void iniciar(Opcode op, int a, int b) {
        if (op == Opcode.MULT) {
            long prod = (long) a * (long) b;
            this.resultadoHi = (int) (prod >>> 32);
            this.resultadoLo = (int) prod;
            this.ciclosRestantes = latenciaMult;
        } else if (op == Opcode.DIV) {
            if (b != 0) {
                this.resultadoLo = a / b;
                this.resultadoHi = a % b;
            }
            this.ciclosRestantes = latenciaDiv;
        } else {
            return;
        }
        this.operacionActiva = op;
        this.ocupada = true;
    }

    /** Avanza 1 ciclo de la unidad Mul/Div. Si termina en este ciclo, escribe HI/LO y retorna true. */
    public boolean avanzarCiclo(BancoRegistros registros) {
        if (!ocupada) return false;
        ciclosRestantes--;
        if (ciclosRestantes <= 0) {
            registros.escribirHi(resultadoHi);
            registros.escribirLo(resultadoLo);
            ocupada = false;
            operacionActiva = null;
            ciclosRestantes = 0;
            return true;
        }
        return false;
    }

    public Snapshot snapshot() {
        return new Snapshot(ocupada, ciclosRestantes, operacionActiva, resultadoHi, resultadoLo);
    }

    public void restaurar(Snapshot s) {
        if (s == null) return;
        this.ocupada = s.ocupada();
        this.ciclosRestantes = s.ciclosRestantes();
        this.operacionActiva = s.operacionActiva();
        this.resultadoHi = s.resultadoHi();
        this.resultadoLo = s.resultadoLo();
    }

    public record Snapshot(boolean ocupada, int ciclosRestantes, Opcode operacionActiva, int resultadoHi, int resultadoLo) {}
}
