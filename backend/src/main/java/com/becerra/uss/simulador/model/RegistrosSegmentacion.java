package com.becerra.uss.simulador.model;

/**
 * Registros de segmentación clásicos del pipeline de 5 etapas: IF/ID, ID/EX, EX/MEM y MEM/WB.
 */
public final class RegistrosSegmentacion {

    private RegistrosSegmentacion() {}

    public record IfId(
            int idInst,
            int pc,
            int pcMas4,
            Instruccion instruccion,
            boolean predichoTomado,
            boolean burbuja) {

        public static IfId crearBurbuja() {
            return new IfId(0, 0, 0, Instruccion.nop(), false, true);
        }
    }

    public record IdEx(
            int idInst,
            int pc,
            int pcMas4,
            Instruccion instruccion,
            SenalesControl senales,
            int datoRs,
            int datoRt,
            int inmediatoExtendido,
            int rs,
            int rt,
            int rd,
            boolean predichoTomado,
            boolean burbuja) {

        public static IdEx crearBurbuja() {
            return new IdEx(0, 0, 0, Instruccion.nop(), SenalesControl.nop(), 0, 0, 0, 0, 0, 0, false, true);
        }
    }

    public record ExMem(
            int idInst,
            int pc,
            Instruccion instruccion,
            SenalesControl senales,
            int resultadoAlu,
            int datoEscribirMem,
            int regDestino,
            boolean zero,
            int dirSalto,
            boolean saltoTomado,
            boolean burbuja) {

        public static ExMem crearBurbuja() {
            return new ExMem(0, 0, Instruccion.nop(), SenalesControl.nop(), 0, 0, 0, false, 0, false, true);
        }
    }

    public record MemWb(
            int idInst,
            int pc,
            Instruccion instruccion,
            SenalesControl senales,
            int datoLeidoMem,
            int resultadoAlu,
            int regDestino,
            boolean burbuja) {

        public static MemWb crearBurbuja() {
            return new MemWb(0, 0, Instruccion.nop(), SenalesControl.nop(), 0, 0, 0, true);
        }
    }
}