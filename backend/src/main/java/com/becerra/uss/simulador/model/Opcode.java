package com.becerra.uss.simulador.model;

import java.util.Locale;

public enum Opcode {
    // R-type ALU y desplazamientos
    NOP(Formato.R, 0x00, 0x00, AluOp.SUMA_DIR, AluControl.NOP),
    SLL(Formato.R, 0x00, 0x00, AluOp.FUNC_R, AluControl.SLL),
    SRL(Formato.R, 0x00, 0x02, AluOp.FUNC_R, AluControl.SRL),
    SRA(Formato.R, 0x00, 0x03, AluOp.FUNC_R, AluControl.SRA),
    JR(Formato.R, 0x00, 0x08, AluOp.SUMA_DIR, AluControl.NOP),
    JALR(Formato.R, 0x00, 0x09, AluOp.SUMA_DIR, AluControl.NOP),
    SYSCALL(Formato.R, 0x00, 0x0C, AluOp.SUMA_DIR, AluControl.NOP),
    MFHI(Formato.R, 0x00, 0x10, AluOp.FUNC_R, AluControl.NOP),
    MFLO(Formato.R, 0x00, 0x12, AluOp.FUNC_R, AluControl.NOP),
    MULT(Formato.R, 0x00, 0x18, AluOp.FUNC_R, AluControl.NOP),
    DIV(Formato.R, 0x00, 0x1A, AluOp.FUNC_R, AluControl.NOP),
    ADD(Formato.R, 0x00, 0x20, AluOp.FUNC_R, AluControl.ADD),
    ADDU(Formato.R, 0x00, 0x21, AluOp.FUNC_R, AluControl.ADD),
    SUB(Formato.R, 0x00, 0x22, AluOp.FUNC_R, AluControl.SUB),
    SUBU(Formato.R, 0x00, 0x23, AluOp.FUNC_R, AluControl.SUB),
    AND(Formato.R, 0x00, 0x24, AluOp.FUNC_R, AluControl.AND),
    OR(Formato.R, 0x00, 0x25, AluOp.FUNC_R, AluControl.OR),
    XOR(Formato.R, 0x00, 0x26, AluOp.FUNC_R, AluControl.XOR),
    NOR(Formato.R, 0x00, 0x27, AluOp.FUNC_R, AluControl.NOR),
    SLT(Formato.R, 0x00, 0x2A, AluOp.FUNC_R, AluControl.SLT),
    SLTU(Formato.R, 0x00, 0x2B, AluOp.FUNC_R, AluControl.SLTU),

    // Saltos incondicionales y condicionales
    BLTZ(Formato.I, 0x01, 0x00, AluOp.SALTO, AluControl.SUB),
    BGEZ(Formato.I, 0x01, 0x01, AluOp.SALTO, AluControl.SUB),
    J(Formato.J, 0x02, 0x00, AluOp.SUMA_DIR, AluControl.NOP),
    JAL(Formato.J, 0x03, 0x00, AluOp.SUMA_DIR, AluControl.NOP),
    BEQ(Formato.I, 0x04, 0x00, AluOp.SALTO, AluControl.SUB),
    BNE(Formato.I, 0x05, 0x00, AluOp.SALTO, AluControl.SUB),
    BLEZ(Formato.I, 0x06, 0x00, AluOp.SALTO, AluControl.SUB),
    BGTZ(Formato.I, 0x07, 0x00, AluOp.SALTO, AluControl.SUB),

    // Inmediatas aritméticas / lógicas
    ADDI(Formato.I, 0x08, 0x00, AluOp.INMEDIATA, AluControl.ADD),
    ADDIU(Formato.I, 0x09, 0x00, AluOp.INMEDIATA, AluControl.ADD),
    SLTI(Formato.I, 0x0A, 0x00, AluOp.INMEDIATA, AluControl.SLT),
    ANDI(Formato.I, 0x0C, 0x00, AluOp.INMEDIATA, AluControl.AND),
    ORI(Formato.I, 0x0D, 0x00, AluOp.INMEDIATA, AluControl.OR),
    XORI(Formato.I, 0x0E, 0x00, AluOp.INMEDIATA, AluControl.XOR),
    LUI(Formato.I, 0x0F, 0x00, AluOp.INMEDIATA, AluControl.LUI),

    // Acceso a memoria (palabra, media palabra, byte)
    LB(Formato.I, 0x20, 0x00, AluOp.SUMA_DIR, AluControl.ADD),
    LH(Formato.I, 0x21, 0x00, AluOp.SUMA_DIR, AluControl.ADD),
    LW(Formato.I, 0x23, 0x00, AluOp.SUMA_DIR, AluControl.ADD),
    LBU(Formato.I, 0x24, 0x00, AluOp.SUMA_DIR, AluControl.ADD),
    LHU(Formato.I, 0x25, 0x00, AluOp.SUMA_DIR, AluControl.ADD),
    SB(Formato.I, 0x28, 0x00, AluOp.SUMA_DIR, AluControl.ADD),
    SH(Formato.I, 0x29, 0x00, AluOp.SUMA_DIR, AluControl.ADD),
    SW(Formato.I, 0x2B, 0x00, AluOp.SUMA_DIR, AluControl.ADD);

    public enum Formato { R, I, J }

    private final Formato formato;
    private final int codigo;
    private final int funct;
    private final AluOp aluOp;
    private final AluControl aluControl;

    Opcode(Formato formato, int codigo, int funct, AluOp aluOp, AluControl aluControl) {
        this.formato = formato;
        this.codigo = codigo;
        this.funct = funct;
        this.aluOp = aluOp;
        this.aluControl = aluControl;
    }

    public Formato getFormato() { return formato; }
    public int getCodigo() { return codigo; }
    public int getFunct() { return funct; }
    public AluOp getAluOp() { return aluOp; }
    public AluControl getAluControl() { return aluControl; }

    public boolean esTipoR() { return formato == Formato.R && this != NOP; }
    public boolean esSaltoCondicional() {
        return this == BEQ || this == BNE || this == BLEZ || this == BGTZ || this == BLTZ || this == BGEZ;
    }
    public boolean esSaltoIncondicional() {
        return this == J || this == JAL || this == JR || this == JALR;
    }
    public boolean esSaltoRegistro() { return this == JR || this == JALR; }
    public boolean escribeLink() { return this == JAL || this == JALR; }
    public boolean esCargaMemoria() { return this == LW || this == LH || this == LHU || this == LB || this == LBU; }
    public boolean esEscrituraMemoria() { return this == SW || this == SH || this == SB; }
    public boolean esAccesoMemoria() { return esCargaMemoria() || esEscrituraMemoria(); }
    public boolean esDesplazamiento() { return this == SLL || this == SRL || this == SRA; }
    public boolean esMulDiv() { return this == MULT || this == DIV; }
    public boolean leeHiLo() { return this == MFHI || this == MFLO; }
    public boolean inmediatoCeroExtendido() { return this == ANDI || this == ORI || this == XORI || this == LUI; }
    public boolean atrapaOverflow() { return this == ADD || this == ADDI || this == SUB; }

    public boolean leeRs() {
        return switch (this) {
            case NOP, J, JAL, SLL, SRL, SRA, LUI, MFHI, MFLO, SYSCALL -> false;
            default -> true;
        };
    }

    public boolean leeRt() {
        return switch (this) {
            case ADD, ADDU, SUB, SUBU, AND, OR, XOR, NOR, SLT, SLTU,
                 SLL, SRL, SRA, MULT, DIV,
                 SW, SH, SB, BEQ, BNE -> true;
            default -> false;
        };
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
