package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.model.MicroInstruccion.Secuenciamiento;

import java.util.List;

/**
 * Memoria de Control (ROM) con las microinstrucciones del procesador MIPS-32 (4.2).
 * Basada en la arquitectura multiciclo microprogramada clásica (Patterson & Hennessy).
 */
public final class MemoriaControlRom {

    public static final int UPC_FETCH = 0;
    public static final int UPC_DECODE = 1;
    public static final int UPC_MEM_ADDR = 2;
    public static final int UPC_MEM_READ = 3;
    public static final int UPC_MEM_WB = 4;
    public static final int UPC_MEM_WRITE = 5;
    public static final int UPC_R_EXEC = 6;
    public static final int UPC_R_WB = 7;
    public static final int UPC_BRANCH = 8;
    public static final int UPC_JUMP = 9;
    public static final int UPC_IMM_EXEC = 10;
    public static final int UPC_ROM_DISPATCH_EXTRA = 11;

    private static final List<MicroInstruccion> ROM = List.of(
            new MicroInstruccion(UPC_FETCH, "FETCH", "IF", "PC+4", "Ninguno", "Leer Inst [PC]", Secuenciamiento.SEQ,
                    "IR <- Mem[PC]; PC <- PC + 4"),
            new MicroInstruccion(UPC_DECODE, "DECODE", "ID", "PC+Offset", "Leer Rs, Rt", "Ninguno", Secuenciamiento.DISPATCH_1,
                    "A <- Reg[rs]; B <- Reg[rt]; ALUOut <- PC + (imm << 2)"),
            new MicroInstruccion(UPC_MEM_ADDR, "MEM_ADDR", "EX", "A + Imm", "Ninguno", "Ninguno", Secuenciamiento.DISPATCH_2,
                    "ALUOut <- A + signExt(imm)"),
            new MicroInstruccion(UPC_MEM_READ, "MEM_READ", "MEM", "Ninguno", "Ninguno", "Leer Datos [ALUOut]", Secuenciamiento.SEQ,
                    "MDR <- Mem[ALUOut]"),
            new MicroInstruccion(UPC_MEM_WB, "MEM_WB", "WB", "Ninguno", "Escribir Rt <- MDR", "Ninguno", Secuenciamiento.FETCH,
                    "Reg[rt] <- MDR"),
            new MicroInstruccion(UPC_MEM_WRITE, "MEM_WRITE", "MEM", "Ninguno", "Ninguno", "Escribir Datos [ALUOut] <- B", Secuenciamiento.FETCH,
                    "Mem[ALUOut] <- B"),
            new MicroInstruccion(UPC_R_EXEC, "R_EXEC", "EX", "Funct(A, B)", "Ninguno", "Ninguno", Secuenciamiento.SEQ,
                    "ALUOut <- A op B"),
            new MicroInstruccion(UPC_R_WB, "R_WB", "WB", "Ninguno", "Escribir Rd/Rt <- ALUOut", "Ninguno", Secuenciamiento.FETCH,
                    "Reg[dest] <- ALUOut"),
            new MicroInstruccion(UPC_BRANCH, "BRANCH_COMP", "EX", "Comparar(A, B)", "Ninguno", "Ninguno", Secuenciamiento.FETCH,
                    "Si condición(A, B) entonces PC <- ALUOut"),
            new MicroInstruccion(UPC_JUMP, "JUMP_COMP", "EX", "Salto/Link", "Escribir $ra/Rd si Link", "Ninguno", Secuenciamiento.FETCH,
                    "PC <- DestinoSalto (y Link si JAL/JALR)"),
            new MicroInstruccion(UPC_IMM_EXEC, "IMM_EXEC", "EX", "OpImm(A, Imm)", "Ninguno", "Ninguno", Secuenciamiento.SEQ,
                    "ALUOut <- A op imm"),
            new MicroInstruccion(UPC_ROM_DISPATCH_EXTRA, "MICRO_DEC", "ID", "ROM Lookup", "Decodificar micro-ROM", "Leer ROM Control", Secuenciamiento.SEQ,
                    "Ciclo extra de acceso a ROM de control para instrucción compleja")
    );

    private MemoriaControlRom() {}

    public static MicroInstruccion leer(int microPc) {
        if (microPc < 0 || microPc >= ROM.size()) {
            return ROM.get(UPC_FETCH);
        }
        return ROM.get(microPc);
    }

    public static List<MicroInstruccion> todas() {
        return ROM;
    }

    /** Secuenciador de tabla Dispatch 1 (desde DECODE según opcode). */
    public static int dispatch1(Opcode op) {
        if (op == Opcode.NOP) return UPC_FETCH;
        if (op.esAccesoMemoria()) return UPC_MEM_ADDR;
        if (op.esSaltoCondicional()) return UPC_BRANCH;
        if (op.esSaltoIncondicional()) return UPC_JUMP;
        if (op.getFormato() == Opcode.Formato.I) return UPC_IMM_EXEC;
        return UPC_R_EXEC;
    }

    /** Secuenciador de tabla Dispatch 2 (desde MEM_ADDR según carga o escritura). */
    public static int dispatch2(Opcode op) {
        return op.esCargaMemoria() ? UPC_MEM_READ : UPC_MEM_WRITE;
    }

    /** Calcula el siguiente micro-PC tras ejecutar la microinstrucción actual. */
    public static int siguienteMicroPc(int actual, Opcode op) {
        MicroInstruccion mi = leer(actual);
        return switch (mi.secuenciamiento()) {
            case SEQ -> (actual == UPC_IMM_EXEC) ? UPC_R_WB : (actual + 1);
            case DISPATCH_1 -> dispatch1(op);
            case DISPATCH_2 -> dispatch2(op);
            case FETCH -> UPC_FETCH;
        };
    }
}
