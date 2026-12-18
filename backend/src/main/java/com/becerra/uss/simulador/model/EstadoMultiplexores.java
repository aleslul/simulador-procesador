package com.becerra.uss.simulador.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Estado tipado de los multiplexores del datapath en un ciclo. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record EstadoMultiplexores(
        @JsonProperty("PCSrc") String pcSrc,
        @JsonProperty("ALUSrc") String aluSrc,
        @JsonProperty("RegDst") String regDst,
        @JsonProperty("MemtoReg") String memToReg,
        @JsonProperty("ForwardA") OrigenForwarding forwardA,
        @JsonProperty("ForwardB") OrigenForwarding forwardB,
        @JsonProperty("ForwardMem") OrigenForwarding forwardMem) {

    public static EstadoMultiplexores vacio() {
        return new EstadoMultiplexores(null, null, null, null, null, null, null);
    }

    public static final class Builder {
        private String pcSrc;
        private String aluSrc;
        private String regDst;
        private String memToReg;
        private OrigenForwarding forwardA;
        private OrigenForwarding forwardB;
        private OrigenForwarding forwardMem;

        public Builder pcSrc(String v) { this.pcSrc = v; return this; }
        public Builder pcSrcIfAbsent(String v) { if (this.pcSrc == null) this.pcSrc = v; return this; }
        public Builder aluSrc(String v) { this.aluSrc = v; return this; }
        public Builder regDst(String v) { this.regDst = v; return this; }
        public Builder memToReg(String v) { this.memToReg = v; return this; }
        public Builder forwardA(OrigenForwarding v) { this.forwardA = v; return this; }
        public Builder forwardB(OrigenForwarding v) { this.forwardB = v; return this; }
        public Builder forwardMem(OrigenForwarding v) { this.forwardMem = v; return this; }

        public EstadoMultiplexores build() {
            return new EstadoMultiplexores(pcSrc, aluSrc, regDst, memToReg, forwardA, forwardB, forwardMem);
        }
    }
}
