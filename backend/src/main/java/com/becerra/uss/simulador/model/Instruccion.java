package com.becerra.uss.simulador.model;

public record Instruccion(
        Opcode opcode,
        int rs,
        int rt,
        int rd,
        int shamt,
        int inmediato,
        int destinoSalto,
        int palabraBinaria,
        String texto) {

    public static Instruccion nop() {
        return new Instruccion(Opcode.NOP, 0, 0, 0, 0, 0, 0, 0, "NOP");
    }

    public static int codificarR(Opcode op, int rs, int rt, int rd, int shamt) {
        return ((op.getCodigo() & 0x3F) << 26)
                | ((rs & 0x1F) << 21)
                | ((rt & 0x1F) << 16)
                | ((rd & 0x1F) << 11)
                | ((shamt & 0x1F) << 6)
                | (op.getFunct() & 0x3F);
    }

    public static int codificarI(Opcode op, int rs, int rt, int inmediato) {
        return ((op.getCodigo() & 0x3F) << 26)
                | ((rs & 0x1F) << 21)
                | ((rt & 0x1F) << 16)
                | (inmediato & 0xFFFF);
    }

    public static int codificarJ(Opcode op, int dirPalabra) {
        return ((op.getCodigo() & 0x3F) << 26) | (dirPalabra & 0x03FFFFFF);
    }

    public String hex() {
        return String.format("0x%08X", palabraBinaria);
    }
}