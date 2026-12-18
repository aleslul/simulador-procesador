package com.becerra.uss.simulador.model;

/** Unidad Aritmético-Lógica (ALU) de 32 bits del procesador MIPS-32. */
public final class Alu {

    public int ejecutar(AluControl control, int a, int b) {
        return ejecutar(control, a, b, 0);
    }

    public int ejecutar(AluControl control, int a, int b, int shamt) {
        if (control == null) return 0;
        return switch (control) {
            case ADD -> a + b;
            case SUB -> a - b;
            case AND -> a & b;
            case OR -> a | b;
            case XOR -> a ^ b;
            case NOR -> ~(a | b);
            case SLT -> a < b ? 1 : 0;
            case SLTU -> Integer.compareUnsigned(a, b) < 0 ? 1 : 0;
            case SLL -> b << (shamt & 0x1F);
            case SRL -> b >>> (shamt & 0x1F);
            case SRA -> b >> (shamt & 0x1F);
            case LUI -> (b & 0xFFFF) << 16;
            case NOP -> 0;
        };
    }

    public boolean detectarOverflow(Opcode opcode, int a, int b) {
        if (opcode == null || !opcode.atrapaOverflow()) return false;
        try {
            if (opcode == Opcode.ADD || opcode == Opcode.ADDI) {
                Math.addExact(a, b);
            } else if (opcode == Opcode.SUB) {
                Math.subtractExact(a, b);
            }
            return false;
        } catch (ArithmeticException e) {
            return true;
        }
    }

    public boolean evaluarSalto(Opcode op, int a, int b) {
        return switch (op) {
            case BEQ -> a == b;
            case BNE -> a != b;
            case BLEZ -> a <= 0;
            case BGTZ -> a > 0;
            case BLTZ -> a < 0;
            case BGEZ -> a >= 0;
            default -> false;
        };
    }
}
