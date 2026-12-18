package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.exception.SolicitudInvalidaException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Programas MIPS-32 predefinidos para demostrar cada punto de la rúbrica del RA3.
 */
public final class ProgramaPorDefecto {

    private ProgramaPorDefecto() {}

    /** 5 instrucciones independientes: 25 ciclos sin pipeline vs 9 ciclos con pipeline ideal. */
    public static String basicoSinRiesgos() {
        return String.join("\n",
                "# 5 instrucciones independientes (Sin Pipeline = 25 ciclos | Pipeline ideal = 9 ciclos)",
                ".REG $s0 10",
                ".REG $s1 5",
                ".REG $s2 20",
                ".REG $s3 3",
                ".DATO 0 42",
                "ADD $t0, $s0, $s1     # $t0 = 15",
                "SUB $t1, $s2, $s3     # $t1 = 17",
                "AND $t2, $s0, $s2     # $t2 = 10 & 20",
                "OR  $t3, $s1, $s3     # $t3 = 5 | 3",
                "LW  $t4, 0($zero)     # $t4 = MEM[0] = 42",
                "");
    }

    /** Riesgos de datos RAW consecutivos: resalta EX/MEM -> EX y MEM/WB -> EX con Forwarding. */
    public static String riesgoDatosRaw() {
        return String.join("\n",
                "# Dependencias RAW consecutivas (prueba Forwarding vs Stalls sin Forwarding)",
                ".REG $s0 12",
                ".REG $s1 8",
                ".REG $s2 4",
                "ADD $t0, $s0, $s1     # $t0 = 20 (produce $t0)",
                "SUB $t1, $t0, $s2     # RAW EX/MEM -> EX sobre $t0 ($t1 = 16)",
                "AND $t2, $t0, $t1     # RAW MEM/WB ($t0) y EX/MEM ($t1)",
                "OR  $t3, $t2, $s1     # RAW EX/MEM -> EX sobre $t2",
                "SW  $t3, 0($zero)     # Guarda resultado en MEM[0]",
                "");
    }

    /** Riesgo Load-Use: 5 instrucciones = 10 ciclos (1 burbuja obligatoria aun con Forwarding). */
    public static String riesgoLoadUse() {
        return String.join("\n",
                "# Caso clasico Load-Use (5 inst = 10 ciclos con 1 burbuja aun con Forwarding)",
                ".REG $s0 0",
                ".REG $s1 7",
                ".REG $s2 3",
                ".DATO 0 15",
                "LW  $t0, 0($s0)       # Carga MEM[0] = 15 en $t0 (listo recien tras MEM)",
                "ADD $t1, $t0, $s1     # Load-Use: necesita $t0 en EX -> inserta 1 burbuja",
                "SUB $t2, $t1, $s2     # Forwarding EX/MEM -> EX sobre $t1",
                "OR  $t3, $s1, $s2     # Instruccion independiente",
                "SW  $t2, 4($s0)       # Guarda $t2 en MEM[4]",
                "");
    }

    /** Mismo programa Load-Use reordenado por compilador: elimina la burbuja (9 ciclos). */
    public static String loadUseReordenado() {
        return String.join("\n",
                "# Reordenamiento por compilador: mueve OR entre LW y ADD -> 0 burbujas (9 ciclos)",
                ".REG $s0 0",
                ".REG $s1 7",
                ".REG $s2 3",
                ".DATO 0 15",
                "LW  $t0, 0($s0)       # Carga MEM[0] = 15 en $t0",
                "OR  $t3, $s1, $s2     # Instruccion independiente reordenada para rellenar el hueco",
                "ADD $t1, $t0, $s1     # Ahora $t0 llega por Forwarding MEM/WB -> EX sin burbuja",
                "SUB $t2, $t1, $s2     # Forwarding EX/MEM -> EX",
                "SW  $t2, 4($s0)       # Guarda $t2 en MEM[4]",
                "");
    }

    /** Bucle con salto condicional para comparar predictores estáticos vs dinámicos (1 y 2 bits). */
    public static String riesgoControlBucle() {
        return String.join("\n",
                "# Bucle suma 1+2+3+4 para evaluar riesgos de control, flushes y prediccion de saltos",
                ".REG $t0 4            # Contador = 4",
                ".REG $t1 0            # Acumulador = 0",
                ".REG $t2 1            # Constante 1",
                "LOOP: ADD $t1, $t1, $t0   # acum += contador",
                "      SUB $t0, $t0, $t2   # contador -= 1",
                "      BNE $t0, $zero, LOOP # Si contador != 0 salta a LOOP",
                "SW    $t1, 0($zero)       # Guarda suma total (10) en MEM[0]",
                "");
    }

    /** Secuencia intensiva en memoria para evidenciar riesgo estructural si memoriaUnificada=true. */
    public static String riesgoEstructural() {
        return String.join("\n",
                "# Prueba de riesgo estructural (activar memoriaUnificada = true para ver stalls en IF)",
                ".DATO 0 10",
                ".DATO 4 20",
                ".DATO 8 30",
                "LW  $t0, 0($zero)     # Accede a memoria en MEM mientras IF busca la 4ta inst",
                "LW  $t1, 4($zero)     # Accede a memoria en MEM mientras IF busca la 5ta inst",
                "LW  $t2, 8($zero)",
                "ADD $t3, $t0, $t1",
                "ADD $t4, $t3, $t2",
                "SW  $t4, 12($zero)",
                "");
    }

    /** Llamada a función recursiva usando pila ($sp) y $ra (JAL/JR/MULT/MFLO/SYSCALL). */
    public static String funcionPilaFactorial() {
        return String.join("\n",
                "# Factorial recursivo de 5 usando pila ($sp), JAL/JR, MULT/MFLO y SYSCALL",
                ".text",
                ".globl main",
                "main:",
                "    LI $a0, 5",
                "    JAL fact",
                "    MOVE $s0, $v0         # $s0 = 120",
                "    MOVE $a0, $s0",
                "    LI $v0, 1             # SYSCALL 1: imprimir entero",
                "    SYSCALL",
                "    LI $v0, 10            # SYSCALL 10: salir",
                "    SYSCALL",
                "fact:",
                "    ADDIU $sp, $sp, -8",
                "    SW $ra, 4($sp)",
                "    SW $a0, 0($sp)",
                "    SLTI $t0, $a0, 2",
                "    BEQ $t0, $zero, rec",
                "    LI $v0, 1",
                "    ADDIU $sp, $sp, 8",
                "    JR $ra",
                "rec:",
                "    ADDIU $a0, $a0, -1",
                "    JAL fact",
                "    LW $a0, 0($sp)",
                "    LW $ra, 4($sp)",
                "    ADDIU $sp, $sp, 8",
                "    MULT $v0, $a0",
                "    MFLO $v0",
                "    JR $ra",
                "");
    }

    public static Map<String, String> ejemplos() {
        Map<String, String> mapa = new LinkedHashMap<>();
        mapa.put("BASICO_SIN_RIESGOS", basicoSinRiesgos());
        mapa.put("RIESGO_DATOS_RAW", riesgoDatosRaw());
        mapa.put("RIESGO_LOAD_USE", riesgoLoadUse());
        mapa.put("LOAD_USE_REORDENADO", loadUseReordenado());
        mapa.put("RIESGO_CONTROL_BUCLE", riesgoControlBucle());
        mapa.put("RIESGO_ESTRUCTURAL", riesgoEstructural());
        mapa.put("FUNCION_PILA_FACTORIAL", funcionPilaFactorial());
        return mapa;
    }

    public static String porClave(String clave) {
        if (clave == null || clave.isBlank()) return riesgoLoadUse();
        String normalizada = clave.trim().toUpperCase();
        Map<String, String> disponibles = ejemplos();
        String programa = disponibles.get(normalizada);
        if (programa == null) {
            throw new SolicitudInvalidaException("EJEMPLO_INVALIDO",
                    "Ejemplo desconocido: '" + clave + "'. Valores válidos: "
                            + String.join(", ", disponibles.keySet()) + ".");
        }
        return programa;
    }
}