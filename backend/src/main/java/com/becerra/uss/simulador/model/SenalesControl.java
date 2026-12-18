package com.becerra.uss.simulador.model;

public record SenalesControl(
        boolean regDst,
        boolean aluSrc,
        boolean memToReg,
        boolean regWrite,
        boolean memRead,
        boolean memWrite,
        boolean branch,
        boolean jump,
        AluOp aluOp,
        AluControl aluControl) {

    public static SenalesControl nop() {
        return new SenalesControl(false, false, false, false, false, false, false, false, AluOp.SUMA_DIR, AluControl.NOP);
    }

    public static SenalesControl para(Opcode op) {
        return switch (op) {
            case NOP, SYSCALL, MULT, DIV -> nop();
            case ADD, ADDU, SUB, SUBU, AND, OR, XOR, NOR, SLT, SLTU, SLL, SRL, SRA, MFHI, MFLO -> new SenalesControl(
                    true, false, false, true, false, false, false, false, op.getAluOp(), op.getAluControl());
            case ADDI, ADDIU, SLTI, ANDI, ORI, XORI, LUI -> new SenalesControl(
                    false, true, false, true, false, false, false, false, op.getAluOp(), op.getAluControl());
            case LW, LH, LHU, LB, LBU -> new SenalesControl(
                    false, true, true, true, true, false, false, false, op.getAluOp(), op.getAluControl());
            case SW, SH, SB -> new SenalesControl(
                    false, true, false, false, false, true, false, false, op.getAluOp(), op.getAluControl());
            case BEQ, BNE, BLEZ, BGTZ, BLTZ, BGEZ -> new SenalesControl(
                    false, false, false, false, false, false, true, false, op.getAluOp(), op.getAluControl());
            case J, JR -> new SenalesControl(
                    false, false, false, false, false, false, false, true, op.getAluOp(), op.getAluControl());
            case JAL -> new SenalesControl(
                    false, false, false, true, false, false, false, true, op.getAluOp(), op.getAluControl());
            case JALR -> new SenalesControl(
                    true, false, false, true, false, false, false, true, op.getAluOp(), op.getAluControl());
        };
    }

    public SenalesControl soloEtapaEx() {
        return new SenalesControl(regDst, aluSrc, false, false, false, false, branch, jump, aluOp, aluControl);
    }

    public SenalesControl soloEtapaMem() {
        return new SenalesControl(false, false, false, false, memRead, memWrite, false, false, AluOp.SUMA_DIR, AluControl.NOP);
    }

    public SenalesControl soloEtapaWb() {
        return new SenalesControl(false, false, memToReg, regWrite, false, false, false, false, AluOp.SUMA_DIR, AluControl.NOP);
    }
}
