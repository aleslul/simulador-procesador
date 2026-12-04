package com.becerra.uss.simulador.DTO;

import java.util.List;

public class FilaEspacioTiempo {
    private String inst;
    private List<String> ciclos;

    public FilaEspacioTiempo() {
    }

    public FilaEspacioTiempo(String inst, List<String> ciclos) {
        this.inst = inst;
        this.ciclos = ciclos;
    }

    public String getInst() {
        return inst;
    }

    public void setInst(String inst) {
        this.inst = inst;
    }

    public List<String> getCiclos() {
        return ciclos;
    }

    public void setCiclos(List<String> ciclos) {
        this.ciclos = ciclos;
    }
}