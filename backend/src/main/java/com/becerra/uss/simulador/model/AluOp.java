package com.becerra.uss.simulador.model;

import com.fasterxml.jackson.annotation.JsonValue;

/** Señal ALUOp de 2 bits generada por la Unidad de Control principal. */
public enum AluOp {
    SUMA_DIR("00"),
    SALTO("01"),
    FUNC_R("10"),
    INMEDIATA("11");

    private final String codigo;

    AluOp(String codigo) {
        this.codigo = codigo;
    }

    @JsonValue
    public String codigo() {
        return codigo;
    }
}
