package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.exception.FalloEjecucionException;

/**
 * Decodificador y desensamblador real MIPS-32 a partir de la palabra binaria de 32 bits (2.4).
 */
public final class DecodificadorMips {

    private DecodificadorMips() {}

    public static Instruccion decodificar(int palabraBinaria, int pcActual) {
        if (palabraBinaria == 0) {
            return Instruccion.nop();
        }
        int opCode = (palabraBinaria >>> 26) & 0x3F;
        int rs = (palabraBinaria >>> 21) & 0x1F;
        int rt = (palabraBinaria >>> 16) & 0x1F;
        int rd = (palabraBinaria >>> 11) & 0x1F;
        int shamt = (palabraBinaria >>> 6) & 0x1F;
        int funct = palabraBinaria & 0x3F;
        int imm16Signo = (short) (palabraBinaria & 0xFFFF);
        int imm16Cero = palabraBinaria & 0xFFFF;
        int target26 = palabraBinaria & 0x03FFFFFF;

        if (opCode == 0x00) {
            Opcode op = decodificarFunctR(funct);
            if (op == null) {
                throw new FalloEjecucionException("INSTRUCCION_ILEGAL",
                        String.format("Palabra binaria 0x%08X con funct 0x%02X no reconocida.", palabraBinaria, funct));
            }
            String txt = desensamblarR(op, rs, rt, rd, shamt);
            return new Instruccion(op, rs, rt, rd, shamt, 0, 0, palabraBinaria, txt);
        }

        if (opCode == 0x01) {
            Opcode op = switch (rt) {
                case 0x00 -> Opcode.BLTZ;
                case 0x01 -> Opcode.BGEZ;
                default -> throw new FalloEjecucionException("INSTRUCCION_ILEGAL",
                        String.format("Sub-opcode REGIMM rt=%d inválido en 0x%08X.", rt, palabraBinaria));
            };
            int destino = (pcActual + 4) + (imm16Signo << 2);
            String txt = op.name() + " " + BancoRegistros.nombreDe(rs) + ", " + imm16Signo;
            return new Instruccion(op, rs, rt, 0, 0, imm16Signo, destino, palabraBinaria, txt);
        }

        if (opCode == 0x02 || opCode == 0x03) {
            Opcode op = (opCode == 0x02) ? Opcode.J : Opcode.JAL;
            int destino = ((pcActual + 4) & 0xF000_0000) | (target26 << 2);
            String txt = op.name() + " " + String.format("0x%08X", destino);
            return new Instruccion(op, 0, 0, 0, 0, 0, destino, palabraBinaria, txt);
        }

        Opcode op = decodificarOpcodeI(opCode);
        if (op == null) {
            throw new FalloEjecucionException("INSTRUCCION_ILEGAL",
                    String.format("Palabra binaria 0x%08X con opcode 0x%02X no reconocida.", palabraBinaria, opCode));
        }

        int imm = op.inmediatoCeroExtendido() ? imm16Cero : imm16Signo;
        int destino = op.esSaltoCondicional() ? (pcActual + 4) + (imm16Signo << 2) : 0;
        String txt = desensamblarI(op, rs, rt, imm);
        return new Instruccion(op, rs, rt, 0, 0, imm, destino, palabraBinaria, txt);
    }

    private static Opcode decodificarFunctR(int funct) {
        return switch (funct) {
            case 0x00 -> Opcode.SLL;
            case 0x02 -> Opcode.SRL;
            case 0x03 -> Opcode.SRA;
            case 0x08 -> Opcode.JR;
            case 0x09 -> Opcode.JALR;
            case 0x0C -> Opcode.SYSCALL;
            case 0x10 -> Opcode.MFHI;
            case 0x12 -> Opcode.MFLO;
            case 0x18 -> Opcode.MULT;
            case 0x1A -> Opcode.DIV;
            case 0x20 -> Opcode.ADD;
            case 0x21 -> Opcode.ADDU;
            case 0x22 -> Opcode.SUB;
            case 0x23 -> Opcode.SUBU;
            case 0x24 -> Opcode.AND;
            case 0x25 -> Opcode.OR;
            case 0x26 -> Opcode.XOR;
            case 0x27 -> Opcode.NOR;
            case 0x2A -> Opcode.SLT;
            case 0x2B -> Opcode.SLTU;
            default -> null;
        };
    }

    private static Opcode decodificarOpcodeI(int opCode) {
        return switch (opCode) {
            case 0x04 -> Opcode.BEQ;
            case 0x05 -> Opcode.BNE;
            case 0x06 -> Opcode.BLEZ;
            case 0x07 -> Opcode.BGTZ;
            case 0x08 -> Opcode.ADDI;
            case 0x09 -> Opcode.ADDIU;
            case 0x0A -> Opcode.SLTI;
            case 0x0C -> Opcode.ANDI;
            case 0x0D -> Opcode.ORI;
            case 0x0E -> Opcode.XORI;
            case 0x0F -> Opcode.LUI;
            case 0x20 -> Opcode.LB;
            case 0x21 -> Opcode.LH;
            case 0x23 -> Opcode.LW;
            case 0x24 -> Opcode.LBU;
            case 0x25 -> Opcode.LHU;
            case 0x28 -> Opcode.SB;
            case 0x29 -> Opcode.SH;
            case 0x2B -> Opcode.SW;
            default -> null;
        };
    }

    private static String desensamblarR(Opcode op, int rs, int rt, int rd, int shamt) {
        return switch (op) {
            case SYSCALL -> "SYSCALL";
            case JR -> "JR " + BancoRegistros.nombreDe(rs);
            case JALR -> rd == BancoRegistros.REG_RA
                    ? "JALR " + BancoRegistros.nombreDe(rs)
                    : "JALR " + BancoRegistros.nombreDe(rd) + ", " + BancoRegistros.nombreDe(rs);
            case MFHI, MFLO -> op.name() + " " + BancoRegistros.nombreDe(rd);
            case MULT, DIV -> op.name() + " " + BancoRegistros.nombreDe(rs) + ", " + BancoRegistros.nombreDe(rt);
            case SLL, SRL, SRA -> op.name() + " " + BancoRegistros.nombreDe(rd) + ", "
                    + BancoRegistros.nombreDe(rt) + ", " + shamt;
            default -> op.name() + " " + BancoRegistros.nombreDe(rd) + ", "
                    + BancoRegistros.nombreDe(rs) + ", " + BancoRegistros.nombreDe(rt);
        };
    }

    private static String desensamblarI(Opcode op, int rs, int rt, int imm) {
        if (op.esAccesoMemoria()) {
            return op.name() + " " + BancoRegistros.nombreDe(rt) + ", " + imm + "(" + BancoRegistros.nombreDe(rs) + ")";
        }
        if (op == Opcode.LUI) {
            return "LUI " + BancoRegistros.nombreDe(rt) + ", " + imm;
        }
        if (op == Opcode.BEQ || op == Opcode.BNE) {
            return op.name() + " " + BancoRegistros.nombreDe(rs) + ", " + BancoRegistros.nombreDe(rt) + ", " + imm;
        }
        if (op == Opcode.BLEZ || op == Opcode.BGTZ) {
            return op.name() + " " + BancoRegistros.nombreDe(rs) + ", " + imm;
        }
        return op.name() + " " + BancoRegistros.nombreDe(rt) + ", " + BancoRegistros.nombreDe(rs) + ", " + imm;
    }
}
