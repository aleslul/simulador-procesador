package com.becerra.uss.simulador.model;

import java.util.Locale;

public enum Opcode {
    NOP(Formato.R, 0x00, 0x00, "00", "NOP"),
    ADD(Formato.R, 0x00, 0x20, "10", "ADD"),
    SUB(Formato.R, 0x00, 0x22, "10", "SUB"),
    AND(Formato.R, 0x00, 0x24, "10", "AND"),
    OR(Formato.R, 0x00, 0x25, "10", "OR"),
    SLT(Formato.R, 0x00, 0x2A, "10", "SLT"),
    ADDI(Formato.I, 0x08, 0x00, "00", "ADD"),
    LW(Formato.I, 0x23, 0x00, "00", "ADD"),
    SW(Formato.I, 0x2B, 0x00, "00", "ADD"),
    BEQ(Formato.I, 0x04, 0x00, "01", "SUB"),
    BNE(Formato.I, 0x05, 0x00, "01", "SUB"),
    J(Formato.J, 0x02, 0x00, "00", "NOP");

    public enum Formato { R, I, J }

    private final Formato formato;
    private final int codigo;
    private final int funct;
    private final String aluOp;
    private final String aluControl;

    Opcode(Formato formato, int codigo, int funct, String aluOp, String aluControl) {
        this.formato = formato;
        this.codigo = codigo;
        this.funct = funct;
        this.aluOp = aluOp;
        this.aluControl = aluControl;
    }

    public Formato getFormato() { return formato; }
    public int getCodigo() { return codigo; }
    public int getFunct() { return funct; }
    public String getAluOp() { return aluOp; }
    public String getAluControl() { return aluControl; }

    public boolean esTipoR() { return formato == Formato.R && this != NOP; }
    public boolean esSaltoCondicional() { return this == BEQ || this == BNE; }
    public boolean esAccesoMemoria() { return this == LW || this == SW; }

    public boolean leeRs() {
        return this != NOP && this != J;
    }

    public boolean leeRt() {
        return esTipoR() || this == SW || esSaltoCondicional();
    }

    public static Opcode desdeMnemonico(String mnemonico) {
        if (mnemonico == null) return null;
        String m = mnemonico.trim().toUpperCase(Locale.ROOT);
        for (Opcode op : values()) {
            if (op.name().equals(m)) return op;
        }
        return null;
    }
}