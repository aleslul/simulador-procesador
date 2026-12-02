package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.exception.ErrorEnsambladoException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ensamblador MIPS-32 de dos pasadas.
 * Soporta: ADD, SUB, AND, OR, SLT, ADDI, LW, SW, BEQ, BNE, J, NOP
 * Directivas: .DATO <dirBytes> <valor> | .REG <$reg> <valor>
 */
public final class Ensamblador {

    private static final int MAX_CARACTERES = 25_000;
    private static final Pattern IDENTIFICADOR = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Pattern MEM_OFFSET = Pattern.compile("^(-?(?:0x[0-9a-fA-F]+|\\d+))\\s*\\(\\s*(\\$[A-Za-z0-9]+)\\s*\\)$");

    private Ensamblador() {}

    private record Linea(int numero, Opcode opcode, String[] operandos) {}

    public static ProgramaEnsamblado ensamblar(String fuente) {
        if (fuente == null || fuente.isBlank()) {
            throw new ErrorEnsambladoException(0, "El programa está vacío.");
        }
        if (fuente.length() > MAX_CARACTERES) {
            throw new ErrorEnsambladoException(0, "El programa supera el máximo de " + MAX_CARACTERES + " caracteres.");
        }

        List<Linea> lineas = new ArrayList<>();
        Map<String, Integer> etiquetas = new HashMap<>();
        Map<Integer, Integer> datos = new LinkedHashMap<>();
        Map<Integer, Integer> registros = new LinkedHashMap<>();

        String[] crudas = fuente.split("\\R", -1);
        for (int i = 0; i < crudas.length; i++) {
            int numero = i + 1;
            String texto = quitarComentario(crudas[i]).trim();
            if (texto.isEmpty()) continue;

            int dosPuntos = texto.indexOf(':');
            if (dosPuntos >= 0) {
                String etiqueta = texto.substring(0, dosPuntos).trim();
                if (!IDENTIFICADOR.matcher(etiqueta).matches()) {
                    throw new ErrorEnsambladoException(numero, "Etiqueta inválida '" + etiqueta + "'.");
                }
                if (etiquetas.putIfAbsent(etiqueta.toUpperCase(Locale.ROOT), lineas.size()) != null) {
                    throw new ErrorEnsambladoException(numero, "Etiqueta duplicada '" + etiqueta + "'.");
                }
                texto = texto.substring(dosPuntos + 1).trim();
                if (texto.isEmpty()) continue;
            }

            String[] tokens = texto.split("[\\s,]+");
            String cabecera = tokens[0].toUpperCase(Locale.ROOT);

            if (cabecera.startsWith(".")) {
                procesarDirectiva(numero, cabecera, tokens, datos, registros);
                continue;
            }

            Opcode op = Opcode.desdeMnemonico(cabecera);
            if (op == null) {
                throw new ErrorEnsambladoException(numero, "Instrucción MIPS desconocida '" + tokens[0] + "'.");
            }

            String[] ops = new String[tokens.length - 1];
            System.arraycopy(tokens, 1, ops, 0, ops.length);
            lineas.add(new Linea(numero, op, ops));
        }

        if (lineas.isEmpty()) {
            throw new ErrorEnsambladoException(0, "El programa no contiene instrucciones.");
        }

        List<Instruccion> instrucciones = new ArrayList<>();
        for (int idx = 0; idx < lineas.size(); idx++) {
            instrucciones.add(codificarLinea(lineas.get(idx), idx, etiquetas));
        }
        return new ProgramaEnsamblado(instrucciones, datos, registros);
    }

    private static void procesarDirectiva(int num, String cab, String[] tokens,
                                          Map<Integer, Integer> datos, Map<Integer, Integer> registros) {
        if (cab.equals(".DATO") || cab.equals(".DATA")) {
            if (tokens.length != 3) {
                throw new ErrorEnsambladoException(num, ".DATO requiere: .DATO <dirBytes> <valor>");
            }
            int dir = parsearEntero(num, tokens[1]);
            int val = parsearEntero(num, tokens[2]);
            if (dir < 0 || dir % 4 != 0) {
                throw new ErrorEnsambladoException(num, "La dirección de .DATO debe ser >= 0 y múltiplo de 4.");
            }
            datos.put(dir, val);
        } else if (cab.equals(".REG")) {
            if (tokens.length != 3) {
                throw new ErrorEnsambladoException(num, ".REG requiere: .REG <$registro> <valor>");
            }
            int reg = parsearRegistro(num, tokens[1]);
            int val = parsearEntero(num, tokens[2]);
            registros.put(reg, val);
        } else {
            throw new ErrorEnsambladoException(num, "Directiva desconocida '" + tokens[0] + "'. Use .DATO o .REG.");
        }
    }

    private static Instruccion codificarLinea(Linea l, int idxActual, Map<String, Integer> etiquetas) {
        Opcode op = l.opcode();
        String[] ops = l.operandos();
        int num = l.numero();

        return switch (op) {
            case NOP -> {
                if (ops.length != 0) throw new ErrorEnsambladoException(num, "NOP no admite operandos.");
                yield Instruccion.nop();
            }
            case ADD, SUB, AND, OR, SLT -> {
                if (ops.length != 3) {
                    throw new ErrorEnsambladoException(num, op + " requiere 3 registros: " + op + " $rd, $rs, $rt");
                }
                int rd = parsearRegistro(num, ops[0]);
                int rs = parsearRegistro(num, ops[1]);
                int rt = parsearRegistro(num, ops[2]);
                int bin = Instruccion.codificarR(op, rs, rt, rd, 0);
                String txt = op.name() + " " + BancoRegistros.nombreDe(rd) + ", "
                        + BancoRegistros.nombreDe(rs) + ", " + BancoRegistros.nombreDe(rt);
                yield new Instruccion(op, rs, rt, rd, 0, 0, 0, bin, txt);
            }
            case ADDI -> {
                if (ops.length != 3) {
                    throw new ErrorEnsambladoException(num, "ADDI requiere: ADDI $rt, $rs, inmediato");
                }
                int rt = parsearRegistro(num, ops[0]);
                int rs = parsearRegistro(num, ops[1]);
                int imm = validarImm16(num, parsearEntero(num, ops[2]));
                int bin = Instruccion.codificarI(op, rs, rt, imm);
                String txt = "ADDI " + BancoRegistros.nombreDe(rt) + ", " + BancoRegistros.nombreDe(rs) + ", " + imm;
                yield new Instruccion(op, rs, rt, 0, 0, imm, 0, bin, txt);
            }
            case LW, SW -> {
                if (ops.length != 2) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " $rt, offset($rs)");
                }
                int rt = parsearRegistro(num, ops[0]);
                int rs;
                int offset;
                Matcher m = MEM_OFFSET.matcher(ops[1].trim());
                if (m.matches()) {
                    offset = validarImm16(num, parsearEntero(num, m.group(1)));
                    rs = parsearRegistro(num, m.group(2));
                } else {
                    offset = validarImm16(num, parsearEntero(num, ops[1]));
                    rs = 0;
                }
                int bin = Instruccion.codificarI(op, rs, rt, offset);
                String txt = op.name() + " " + BancoRegistros.nombreDe(rt) + ", "
                        + offset + "(" + BancoRegistros.nombreDe(rs) + ")";
                yield new Instruccion(op, rs, rt, 0, 0, offset, 0, bin, txt);
            }
            case BEQ, BNE -> {
                if (ops.length != 3) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " $rs, $rt, etiqueta");
                }
                int rs = parsearRegistro(num, ops[0]);
                int rt = parsearRegistro(num, ops[1]);
                int destinoPalabra = resolverDestino(num, ops[2], etiquetas);
                int offsetRelativo = destinoPalabra - (idxActual + 1);
                validarImm16(num, offsetRelativo);
                int bin = Instruccion.codificarI(op, rs, rt, offsetRelativo);
                String txt = op.name() + " " + BancoRegistros.nombreDe(rs) + ", "
                        + BancoRegistros.nombreDe(rt) + ", " + ops[2];
                yield new Instruccion(op, rs, rt, 0, 0, offsetRelativo, destinoPalabra * 4, bin, txt);
            }
            case J -> {
                if (ops.length != 1) {
                    throw new ErrorEnsambladoException(num, "J requiere: J etiqueta");
                }
                int destinoPalabra = resolverDestino(num, ops[0], etiquetas);
                int bin = Instruccion.codificarJ(op, destinoPalabra);
                yield new Instruccion(op, 0, 0, 0, 0, 0, destinoPalabra * 4, bin, "J " + ops[0]);
            }
        };
    }

    private static int parsearRegistro(int linea, String token) {
        Integer idx = BancoRegistros.indiceDe(token);
        if (idx == null) {
            throw new ErrorEnsambladoException(linea, "Registro MIPS inválido '" + token + "'.");
        }
        return idx;
    }

    private static int resolverDestino(int linea, String token, Map<String, Integer> etiquetas) {
        Integer destino = etiquetas.get(token.toUpperCase(Locale.ROOT));
        if (destino != null) return destino;
        if (IDENTIFICADOR.matcher(token).matches()) {
            throw new ErrorEnsambladoException(linea, "Etiqueta no definida '" + token + "'.");
        }
        int dir = parsearEntero(linea, token);
        if (dir < 0) throw new ErrorEnsambladoException(linea, "Dirección de salto negativa: " + dir);
        return dir;
    }

    private static int validarImm16(int linea, int val) {
        if (val < -32768 || val > 32767) {
            throw new ErrorEnsambladoException(linea, "Inmediato fuera de rango de 16 bits con signo: " + val);
        }
        return val;
    }

    private static int parsearEntero(int linea, String texto) {
        try {
            return Integer.decode(texto.trim());
        } catch (NumberFormatException e) {
            throw new ErrorEnsambladoException(linea, "Número inválido '" + texto + "'.");
        }
    }

    private static String quitarComentario(String linea) {
        int corte = linea.length();
        for (String marca : new String[]{"#", ";", "//"}) {
            int i = linea.indexOf(marca);
            if (i >= 0 && i < corte) corte = i;
        }
        return linea.substring(0, corte);
    }
}