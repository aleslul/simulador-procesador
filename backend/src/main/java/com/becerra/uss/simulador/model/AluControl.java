package com.becerra.uss.simulador.model;

/** Operaciones ejecutables por la ALU de 32 bits. */
public enum AluControl {
    NOP,
    ADD,
    SUB,
    AND,
    OR,
    XOR,
    NOR,
    SLT,
    SLTU,
    SLL,
    SRL,
    SRA,
    LUI
}
