package com.becerra.uss.simulador.model;

import com.fasterxml.jackson.annotation.JsonValue;

/** Origen de adelantamiento (Forwarding) para los multiplexores del datapath. */
public enum OrigenForwarding {
    NINGUNO("00"),
    MEM_WB("01"),
    EX_MEM("10"),
    WB_ID("11"),
    MEM_MEM("12");

    private final String codigo;

    OrigenForwarding(String codigo) {
        this.codigo = codigo;
    }

    @JsonValue
    public String codigo() {
        return codigo;
    }
}
