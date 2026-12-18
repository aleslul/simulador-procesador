package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.exception.ErrorEnsambladoException;
import com.becerra.uss.simulador.exception.ErrorEnsambladoException.ErrorLinea;
import com.becerra.uss.simulador.exception.FalloEjecucionException;

import java.nio.charset.StandardCharsets;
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
 * Soporta la ISA ampliada (3.1), pseudo-instrucciones (3.3), directivas estándar (3.4),
 * carga directa de palabras hexadecimales (2.4) y directivas heredadas .DATO / .REG.
 */
public final class Ensamblador {

    private static final int MAX_CARACTERES = 50_000;
    private static final Pattern IDENTIFICADOR = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Pattern MEM_OFFSET = Pattern.compile("^(-?(?:0[xX][0-9a-fA-F]+|\\d+))\\s*\\(\\s*(\\$[A-Za-z0-9]+)\\s*\\)$");
    private static final Pattern PALABRA_HEX = Pattern.compile("^0[xX][0-9a-fA-F]{1,8}$");

    private Ensamblador() {}

    private record Linea(int numero, Opcode opcode, String[] operandos, Integer palabraHex) {}

    public static ProgramaEnsamblado ensamblar(String fuente) {
        if (fuente == null || fuente.isBlank()) {
            throw new ErrorEnsambladoException(0, "El programa está vacío.");
        }
        if (fuente.length() > MAX_CARACTERES) {
            throw new ErrorEnsambladoException(0, "El programa supera el máximo de " + MAX_CARACTERES + " caracteres.");
        }

        List<Linea> lineas = new ArrayList<>();
        Map<String, Integer> etiquetasTexto = new HashMap<>();
        Map<String, Integer> etiquetasDatos = new HashMap<>();
        Map<Integer, Integer> datos = new LinkedHashMap<>();
        Map<Integer, Byte> bytesDatos = new LinkedHashMap<>();
        Map<Integer, Integer> registros = new LinkedHashMap<>();
        List<ErrorLinea> errores = new ArrayList<>();

        boolean enSeccionDatos = false;
        boolean usaDirectivasEstandar = false;
        int cursorDatos = Memoria.BASE_DATOS_ESTANDAR;

        String[] crudas = fuente.split("\\R", -1);
        for (int i = 0; i < crudas.length; i++) {
            int numero = i + 1;
            String texto = quitarComentarioRespetandoCadenas(crudas[i]).trim();
            if (texto.isEmpty()) continue;

            // Etiqueta opcional al inicio de línea (fuera de comillas)
            int dosPuntos = indiceDosPuntosEtiqueta(texto);
            if (dosPuntos >= 0) {
                String etiqueta = texto.substring(0, dosPuntos).trim();
                if (!IDENTIFICADOR.matcher(etiqueta).matches()) {
                    errores.add(new ErrorLinea(numero, "Etiqueta inválida '" + etiqueta + "'."));
                } else {
                    String clave = etiqueta.toUpperCase(Locale.ROOT);
                    if (enSeccionDatos) {
                        if (etiquetasDatos.putIfAbsent(clave, cursorDatos) != null || etiquetasTexto.containsKey(clave)) {
                            errores.add(new ErrorLinea(numero, "Etiqueta duplicada '" + etiqueta + "'."));
                        }
                    } else {
                        if (etiquetasTexto.putIfAbsent(clave, lineas.size()) != null || etiquetasDatos.containsKey(clave)) {
                            errores.add(new ErrorLinea(numero, "Etiqueta duplicada '" + etiqueta + "'."));
                        }
                    }
                }
                texto = texto.substring(dosPuntos + 1).trim();
                if (texto.isEmpty()) continue;
            }

            // Soporte de programa en hexadecimal puro (2.4): ej. "0x02114020"
            if (!enSeccionDatos && PALABRA_HEX.matcher(texto).matches()) {
                try {
                    int palabra = parsearEntero(numero, texto);
                    lineas.add(new Linea(numero, null, new String[0], palabra));
                } catch (ErrorEnsambladoException e) {
                    errores.addAll(e.getErrores());
                }
                continue;
            }

            String[] cabeceraYResto = separarCabecera(texto);
            String cabeceraOriginal = cabeceraYResto[0];
            String cabecera = cabeceraOriginal.toUpperCase(Locale.ROOT);
            String resto = cabeceraYResto[1];

            if (cabecera.startsWith(".")) {
                try {
                    switch (cabecera) {
                        case ".TEXT" -> {
                            enSeccionDatos = false;
                            usaDirectivasEstandar = true;
                        }
                        case ".DATA" -> {
                            if (resto.isEmpty()) {
                                enSeccionDatos = true;
                                usaDirectivasEstandar = true;
                            } else {
                                // Alias heredado: .DATA <dir> <val>
                                String[] tokensDir = dividirTokensDirectiva(cabeceraOriginal, resto);
                                procesarDirectivaDatoLegacy(numero, tokensDir, datos);
                            }
                        }
                        case ".GLOBL" -> {
                            usaDirectivasEstandar = true;
                            if (resto.isEmpty()) {
                                throw new ErrorEnsambladoException(numero, ".globl requiere un símbolo.");
                            }
                        }
                        case ".WORD" -> {
                            usaDirectivasEstandar = true;
                            if ((cursorDatos & 3) != 0) {
                                cursorDatos = (cursorDatos + 3) & ~3;
                            }
                            String[] vals = dividirOperandos(resto);
                            if (vals.length == 0) {
                                throw new ErrorEnsambladoException(numero, ".word requiere al menos un valor entero.");
                            }
                            for (String v : vals) {
                                int val = parsearEntero(numero, v);
                                datos.put(cursorDatos, val);
                                cursorDatos += 4;
                            }
                        }
                        case ".SPACE" -> {
                            usaDirectivasEstandar = true;
                            int nBytes = parsearEntero(numero, resto);
                            if (nBytes < 0 || nBytes > 65_536) {
                                throw new ErrorEnsambladoException(numero, ".space debe estar entre 0 y 65536 bytes.");
                            }
                            for (int b = 0; b < nBytes; b++) {
                                bytesDatos.put(cursorDatos++, (byte) 0);
                            }
                        }
                        case ".ASCIIZ", ".ASCII" -> {
                            usaDirectivasEstandar = true;
                            String literal = parsearLiteralCadena(numero, resto);
                            byte[] utf8 = literal.getBytes(StandardCharsets.ISO_8859_1);
                            for (byte b : utf8) {
                                bytesDatos.put(cursorDatos++, b);
                            }
                            if (cabecera.equals(".ASCIIZ")) {
                                bytesDatos.put(cursorDatos++, (byte) 0);
                            }
                        }
                        case ".DATO" -> {
                            String[] tokensDir = dividirTokensDirectiva(cabeceraOriginal, resto);
                            procesarDirectivaDatoLegacy(numero, tokensDir, datos);
                        }
                        case ".REG" -> {
                            String[] tokensDir = dividirTokensDirectiva(cabeceraOriginal, resto);
                            if (tokensDir.length != 3) {
                                throw new ErrorEnsambladoException(numero, ".REG requiere: .REG <$registro> <valor>");
                            }
                            int reg = parsearRegistro(numero, tokensDir[1]);
                            int val = parsearEntero(numero, tokensDir[2]);
                            registros.put(reg, val);
                        }
                        default -> throw new ErrorEnsambladoException(numero,
                                "Directiva desconocida '" + cabeceraOriginal + "'. Use .text, .data, .word, .space, .asciiz, .globl, .DATO o .REG.");
                    }
                } catch (ErrorEnsambladoException e) {
                    errores.addAll(e.getErrores());
                }
                continue;
            }

            if (enSeccionDatos) {
                errores.add(new ErrorLinea(numero, "No se permiten instrucciones en la sección .data: '" + cabeceraOriginal + "'."));
                continue;
            }

            // Expansión de pseudo-instrucciones en Pasada 1 (3.3)
            String[] ops = dividirOperandos(resto);
            if (expandirPseudoInstruccion(numero, cabecera, ops, lineas, errores)) {
                continue;
            }

            Opcode op = Opcode.desdeMnemonico(cabecera);
            if (op == null) {
                errores.add(new ErrorLinea(numero, "Instrucción MIPS desconocida '" + cabeceraOriginal + "'."));
                continue;
            }
            lineas.add(new Linea(numero, op, ops, null));
        }

        if (lineas.isEmpty() && errores.isEmpty()) {
            throw new ErrorEnsambladoException(0, "El programa no contiene instrucciones.");
        }

        int baseTexto = usaDirectivasEstandar ? Memoria.BASE_TEXTO_ESTANDAR : 0;

        List<Instruccion> instrucciones = new ArrayList<>();
        for (int idx = 0; idx < lineas.size(); idx++) {
            try {
                instrucciones.add(codificarLinea(lineas.get(idx), idx, baseTexto, etiquetasTexto, etiquetasDatos));
            } catch (ErrorEnsambladoException e) {
                errores.addAll(e.getErrores());
            } catch (FalloEjecucionException e) {
                errores.add(new ErrorLinea(lineas.get(idx).numero(), e.getMessage()));
            }
        }

        if (!errores.isEmpty()) {
            throw new ErrorEnsambladoException(errores);
        }

        return new ProgramaEnsamblado(instrucciones, datos, registros, bytesDatos, baseTexto, usaDirectivasEstandar);
    }

    private static boolean expandirPseudoInstruccion(int num, String cab, String[] ops,
                                                     List<Linea> lineas, List<ErrorLinea> errores) {
        switch (cab) {
            case "LI" -> {
                if (ops.length != 2) {
                    errores.add(new ErrorLinea(num, "LI requiere: LI $rt, inmediato"));
                    return true;
                }
                try {
                    int val = parsearEntero(num, ops[1]);
                    if (val >= -32768 && val <= 32767) {
                        lineas.add(new Linea(num, Opcode.ADDIU, new String[]{ops[0], "$zero", String.valueOf(val)}, null));
                    } else {
                        int hi = (val >>> 16) & 0xFFFF;
                        int lo = val & 0xFFFF;
                        lineas.add(new Linea(num, Opcode.LUI, new String[]{ops[0], String.valueOf(hi)}, null));
                        if (lo != 0) {
                            lineas.add(new Linea(num, Opcode.ORI, new String[]{ops[0], ops[0], String.valueOf(lo)}, null));
                        }
                    }
                } catch (ErrorEnsambladoException e) {
                    errores.addAll(e.getErrores());
                }
                return true;
            }
            case "MOVE" -> {
                if (ops.length != 2) {
                    errores.add(new ErrorLinea(num, "MOVE requiere: MOVE $rd, $rs"));
                    return true;
                }
                lineas.add(new Linea(num, Opcode.ADDU, new String[]{ops[0], ops[1], "$zero"}, null));
                return true;
            }
            case "LA" -> {
                if (ops.length != 2) {
                    errores.add(new ErrorLinea(num, "LA requiere: LA $rt, etiqueta"));
                    return true;
                }
                // Marcadores especiales resueltos en Pasada 2 con la dirección real de la etiqueta
                lineas.add(new Linea(num, Opcode.LUI, new String[]{ops[0], "@HI:" + ops[1]}, null));
                lineas.add(new Linea(num, Opcode.ORI, new String[]{ops[0], ops[0], "@LO:" + ops[1]}, null));
                return true;
            }
            case "BLT" -> {
                if (ops.length != 3) {
                    errores.add(new ErrorLinea(num, "BLT requiere: BLT $rs, $rt, etiqueta"));
                    return true;
                }
                lineas.add(new Linea(num, Opcode.SLT, new String[]{"$at", ops[0], ops[1]}, null));
                lineas.add(new Linea(num, Opcode.BNE, new String[]{"$at", "$zero", ops[2]}, null));
                return true;
            }
            case "BGT" -> {
                if (ops.length != 3) {
                    errores.add(new ErrorLinea(num, "BGT requiere: BGT $rs, $rt, etiqueta"));
                    return true;
                }
                lineas.add(new Linea(num, Opcode.SLT, new String[]{"$at", ops[1], ops[0]}, null));
                lineas.add(new Linea(num, Opcode.BNE, new String[]{"$at", "$zero", ops[2]}, null));
                return true;
            }
            case "BLE" -> {
                if (ops.length != 3) {
                    errores.add(new ErrorLinea(num, "BLE requiere: BLE $rs, $rt, etiqueta"));
                    return true;
                }
                lineas.add(new Linea(num, Opcode.SLT, new String[]{"$at", ops[1], ops[0]}, null));
                lineas.add(new Linea(num, Opcode.BEQ, new String[]{"$at", "$zero", ops[2]}, null));
                return true;
            }
            case "BGE" -> {
                if (ops.length != 3) {
                    errores.add(new ErrorLinea(num, "BGE requiere: BGE $rs, $rt, etiqueta"));
                    return true;
                }
                lineas.add(new Linea(num, Opcode.SLT, new String[]{"$at", ops[0], ops[1]}, null));
                lineas.add(new Linea(num, Opcode.BEQ, new String[]{"$at", "$zero", ops[2]}, null));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static void procesarDirectivaDatoLegacy(int num, String[] tokens, Map<Integer, Integer> datos) {
        if (tokens.length != 3) {
            throw new ErrorEnsambladoException(num, ".DATO requiere: .DATO <dirBytes> <valor>");
        }
        int dir = parsearEntero(num, tokens[1]);
        int val = parsearEntero(num, tokens[2]);
        if (dir < 0 || dir % 4 != 0) {
            throw new ErrorEnsambladoException(num, "La dirección de .DATO debe ser >= 0 y múltiplo de 4.");
        }
        datos.put(dir, val);
    }

    private static Instruccion codificarLinea(Linea l, int idxActual, int baseTexto,
                                              Map<String, Integer> etiquetasTexto,
                                              Map<String, Integer> etiquetasDatos) {
        int pcActual = baseTexto + idxActual * 4;
        if (l.palabraHex() != null) {
            return DecodificadorMips.decodificar(l.palabraHex(), pcActual);
        }

        Opcode op = l.opcode();
        String[] ops = l.operandos();
        int num = l.numero();

        return switch (op) {
            case NOP -> {
                if (ops.length != 0) throw new ErrorEnsambladoException(num, "NOP no admite operandos.");
                yield Instruccion.nop();
            }
            case SYSCALL -> {
                if (ops.length != 0) throw new ErrorEnsambladoException(num, "SYSCALL no admite operandos.");
                int bin = Instruccion.codificarR(op, 0, 0, 0, 0);
                yield new Instruccion(op, 0, 0, 0, 0, 0, 0, bin, "SYSCALL");
            }
            case ADD, ADDU, SUB, SUBU, AND, OR, XOR, NOR, SLT, SLTU -> {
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
            case SLL, SRL, SRA -> {
                if (ops.length != 3) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " $rd, $rt, shamt");
                }
                int rd = parsearRegistro(num, ops[0]);
                int rt = parsearRegistro(num, ops[1]);
                int shamt = parsearEntero(num, ops[2]);
                if (shamt < 0 || shamt > 31) {
                    throw new ErrorEnsambladoException(num, "shamt debe estar entre 0 y 31: " + shamt);
                }
                int bin = Instruccion.codificarR(op, 0, rt, rd, shamt);
                String txt = op.name() + " " + BancoRegistros.nombreDe(rd) + ", "
                        + BancoRegistros.nombreDe(rt) + ", " + shamt;
                yield new Instruccion(op, 0, rt, rd, shamt, 0, 0, bin, txt);
            }
            case MULT, DIV -> {
                if (ops.length != 2) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " $rs, $rt");
                }
                int rs = parsearRegistro(num, ops[0]);
                int rt = parsearRegistro(num, ops[1]);
                int bin = Instruccion.codificarR(op, rs, rt, 0, 0);
                String txt = op.name() + " " + BancoRegistros.nombreDe(rs) + ", " + BancoRegistros.nombreDe(rt);
                yield new Instruccion(op, rs, rt, 0, 0, 0, 0, bin, txt);
            }
            case MFHI, MFLO -> {
                if (ops.length != 1) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " $rd");
                }
                int rd = parsearRegistro(num, ops[0]);
                int bin = Instruccion.codificarR(op, 0, 0, rd, 0);
                yield new Instruccion(op, 0, 0, rd, 0, 0, 0, bin, op.name() + " " + BancoRegistros.nombreDe(rd));
            }
            case JR -> {
                if (ops.length != 1) {
                    throw new ErrorEnsambladoException(num, "JR requiere: JR $rs");
                }
                int rs = parsearRegistro(num, ops[0]);
                int bin = Instruccion.codificarR(op, rs, 0, 0, 0);
                yield new Instruccion(op, rs, 0, 0, 0, 0, 0, bin, "JR " + BancoRegistros.nombreDe(rs));
            }
            case JALR -> {
                if (ops.length != 1 && ops.length != 2) {
                    throw new ErrorEnsambladoException(num, "JALR requiere: JALR [$rd,] $rs");
                }
                int rd = ops.length == 2 ? parsearRegistro(num, ops[0]) : BancoRegistros.REG_RA;
                int rs = parsearRegistro(num, ops.length == 2 ? ops[1] : ops[0]);
                int bin = Instruccion.codificarR(op, rs, 0, rd, 0);
                String txt = ops.length == 2
                        ? "JALR " + BancoRegistros.nombreDe(rd) + ", " + BancoRegistros.nombreDe(rs)
                        : "JALR " + BancoRegistros.nombreDe(rs);
                yield new Instruccion(op, rs, 0, rd, 0, 0, 0, bin, txt);
            }
            case ADDI, ADDIU, SLTI -> {
                if (ops.length != 3) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " $rt, $rs, inmediato");
                }
                int rt = parsearRegistro(num, ops[0]);
                int rs = parsearRegistro(num, ops[1]);
                int imm = validarImm16ConSigno(num, parsearEntero(num, ops[2]));
                int bin = Instruccion.codificarI(op, rs, rt, imm);
                String txt = op.name() + " " + BancoRegistros.nombreDe(rt) + ", "
                        + BancoRegistros.nombreDe(rs) + ", " + imm;
                yield new Instruccion(op, rs, rt, 0, 0, imm, 0, bin, txt);
            }
            case ANDI, ORI, XORI -> {
                if (ops.length != 3) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " $rt, $rs, inmediato");
                }
                int rt = parsearRegistro(num, ops[0]);
                int rs = parsearRegistro(num, ops[1]);
                int imm = resolverInmediatoLogico(num, ops[2], baseTexto, etiquetasTexto, etiquetasDatos);
                int bin = Instruccion.codificarI(op, rs, rt, imm);
                String txt = op.name() + " " + BancoRegistros.nombreDe(rt) + ", "
                        + BancoRegistros.nombreDe(rs) + ", " + imm;
                yield new Instruccion(op, rs, rt, 0, 0, imm & 0xFFFF, 0, bin, txt);
            }
            case LUI -> {
                if (ops.length != 2) {
                    throw new ErrorEnsambladoException(num, "LUI requiere: LUI $rt, inmediato");
                }
                int rt = parsearRegistro(num, ops[0]);
                int imm = resolverInmediatoLogico(num, ops[1], baseTexto, etiquetasTexto, etiquetasDatos);
                int bin = Instruccion.codificarI(op, 0, rt, imm);
                String txt = "LUI " + BancoRegistros.nombreDe(rt) + ", " + imm;
                yield new Instruccion(op, 0, rt, 0, 0, imm & 0xFFFF, 0, bin, txt);
            }
            case LW, LH, LHU, LB, LBU, SW, SH, SB -> {
                if (ops.length != 2) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " $rt, offset($rs)");
                }
                int rt = parsearRegistro(num, ops[0]);
                int rs;
                int offset;
                Matcher m = MEM_OFFSET.matcher(ops[1].trim());
                if (m.matches()) {
                    offset = validarImm16ConSigno(num, parsearEntero(num, m.group(1)));
                    rs = parsearRegistro(num, m.group(2));
                } else {
                    offset = validarImm16ConSigno(num, parsearEntero(num, ops[1]));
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
                int destinoIdx = resolverDestinoTexto(num, ops[2], etiquetasTexto);
                int offsetRelativo = destinoIdx - (idxActual + 1);
                validarImm16ConSigno(num, offsetRelativo);
                int bin = Instruccion.codificarI(op, rs, rt, offsetRelativo);
                String txt = op.name() + " " + BancoRegistros.nombreDe(rs) + ", "
                        + BancoRegistros.nombreDe(rt) + ", " + ops[2];
                yield new Instruccion(op, rs, rt, 0, 0, offsetRelativo, baseTexto + destinoIdx * 4, bin, txt);
            }
            case BLEZ, BGTZ, BLTZ, BGEZ -> {
                if (ops.length != 2) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " $rs, etiqueta");
                }
                int rs = parsearRegistro(num, ops[0]);
                int rtSub = (op == Opcode.BGEZ) ? 1 : 0;
                int destinoIdx = resolverDestinoTexto(num, ops[1], etiquetasTexto);
                int offsetRelativo = destinoIdx - (idxActual + 1);
                validarImm16ConSigno(num, offsetRelativo);
                int bin = Instruccion.codificarI(op, rs, rtSub, offsetRelativo);
                String txt = op.name() + " " + BancoRegistros.nombreDe(rs) + ", " + ops[1];
                yield new Instruccion(op, rs, rtSub, 0, 0, offsetRelativo, baseTexto + destinoIdx * 4, bin, txt);
            }
            case J, JAL -> {
                if (ops.length != 1) {
                    throw new ErrorEnsambladoException(num, op + " requiere: " + op + " etiqueta");
                }
                int destinoIdx = resolverDestinoTexto(num, ops[0], etiquetasTexto);
                int destinoBytes = baseTexto + destinoIdx * 4;
                int bin = Instruccion.codificarJ(op, destinoBytes >>> 2);
                yield new Instruccion(op, 0, 0, 0, 0, 0, destinoBytes, bin, op.name() + " " + ops[0]);
            }
        };
    }

    private static int resolverInmediatoLogico(int num, String token, int baseTexto,
                                               Map<String, Integer> etiquetasTexto,
                                               Map<String, Integer> etiquetasDatos) {
        if (token.startsWith("@HI:") || token.startsWith("@LO:")) {
            boolean esHi = token.startsWith("@HI:");
            String nombre = token.substring(4).trim();
            String clave = nombre.toUpperCase(Locale.ROOT);
            Integer dirBytes = etiquetasDatos.get(clave);
            if (dirBytes == null) {
                Integer idxTexto = etiquetasTexto.get(clave);
                if (idxTexto != null) {
                    dirBytes = baseTexto + idxTexto * 4;
                }
            }
            if (dirBytes == null) {
                throw new ErrorEnsambladoException(num, "Etiqueta no definida '" + nombre + "'.");
            }
            return esHi ? ((dirBytes >>> 16) & 0xFFFF) : (dirBytes & 0xFFFF);
        }
        int val = parsearEntero(num, token);
        if (val < -32768 || val > 65535) {
            throw new ErrorEnsambladoException(num, "Inmediato lógico fuera de rango de 16 bits: " + val);
        }
        return val & 0xFFFF;
    }

    private static String[] separarCabecera(String texto) {
        int i = 0;
        while (i < texto.length() && !Character.isWhitespace(texto.charAt(i)) && texto.charAt(i) != ',') {
            i++;
        }
        return new String[]{texto.substring(0, i), texto.substring(i).trim()};
    }

    private static String[] dividirTokensDirectiva(String cabecera, String resto) {
        if (resto.isEmpty()) return new String[]{cabecera};
        String[] args = resto.split("[\\s,]+");
        String[] resultado = new String[args.length + 1];
        resultado[0] = cabecera;
        System.arraycopy(args, 0, resultado, 1, args.length);
        return resultado;
    }

    private static String[] dividirOperandos(String resto) {
        if (resto == null || resto.isEmpty()) return new String[0];
        String[] partes = resto.split(",", -1);
        String[] resultado = new String[partes.length];
        for (int i = 0; i < partes.length; i++) {
            resultado[i] = partes[i].trim();
        }
        return resultado;
    }

    private static String parsearLiteralCadena(int linea, String resto) {
        String s = resto.trim();
        if (s.length() < 2 || !s.startsWith("\"") || !s.endsWith("\"")) {
            throw new ErrorEnsambladoException(linea, "Se esperaba una cadena entre comillas dobles.");
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < s.length() - 1; i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length() - 1) {
                char sig = s.charAt(++i);
                switch (sig) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case '0' -> sb.append('\0');
                    case '\\' -> sb.append('\\');
                    case '"' -> sb.append('"');
                    default -> sb.append(sig);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static int indiceDosPuntosEtiqueta(String texto) {
        boolean enComillas = false;
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (c == '"' && (i == 0 || texto.charAt(i - 1) != '\\')) {
                enComillas = !enComillas;
            } else if (c == ':' && !enComillas) {
                return i;
            }
        }
        return -1;
    }

    private static int parsearRegistro(int linea, String token) {
        Integer idx = BancoRegistros.indiceDe(token);
        if (idx == null) {
            throw new ErrorEnsambladoException(linea, "Registro MIPS inválido '" + token + "'.");
        }
        return idx;
    }

    private static int resolverDestinoTexto(int linea, String token, Map<String, Integer> etiquetas) {
        Integer destino = etiquetas.get(token.toUpperCase(Locale.ROOT));
        if (destino != null) return destino;
        if (IDENTIFICADOR.matcher(token).matches()) {
            throw new ErrorEnsambladoException(linea, "Etiqueta no definida '" + token + "'.");
        }
        int dir = parsearEntero(linea, token);
        if (dir < 0) throw new ErrorEnsambladoException(linea, "Dirección de salto negativa: " + dir);
        return dir;
    }

    private static int validarImm16ConSigno(int linea, int val) {
        if (val < -32768 || val > 32767) {
            throw new ErrorEnsambladoException(linea, "Inmediato fuera de rango de 16 bits con signo: " + val);
        }
        return val;
    }

    static int parsearEntero(int linea, String texto) {
        if (texto == null) {
            throw new ErrorEnsambladoException(linea, "Número inválido 'null'.");
        }
        String s = texto.trim();
        if (s.isEmpty()) {
            throw new ErrorEnsambladoException(linea, "Número vacío.");
        }
        try {
            boolean negativo = false;
            String cuerpo = s;
            if (cuerpo.startsWith("-")) {
                negativo = true;
                cuerpo = cuerpo.substring(1);
            } else if (cuerpo.startsWith("+")) {
                cuerpo = cuerpo.substring(1);
            }
            if (cuerpo.startsWith("0x") || cuerpo.startsWith("0X")) {
                String hex = cuerpo.substring(2);
                if (hex.isEmpty()) throw new NumberFormatException("Hex vacío");
                long valor = Long.parseLong(hex, 16);
                if (negativo) {
                    long firmado = -valor;
                    if (firmado < Integer.MIN_VALUE || firmado > Integer.MAX_VALUE) {
                        throw new ErrorEnsambladoException(linea, "Entero hexadecimal fuera de rango de 32 bits: '" + texto + "'.");
                    }
                    return (int) firmado;
                }
                if (valor < 0 || valor > 0xFFFFFFFFL) {
                    throw new ErrorEnsambladoException(linea, "Entero hexadecimal fuera de rango de 32 bits: '" + texto + "'.");
                }
                return (int) valor;
            }
            long valor = Long.parseLong(s, 10);
            if (valor < Integer.MIN_VALUE || valor > Integer.MAX_VALUE) {
                throw new ErrorEnsambladoException(linea, "Entero fuera de rango de 32 bits: '" + texto + "'.");
            }
            return (int) valor;
        } catch (ErrorEnsambladoException e) {
            throw e;
        } catch (NumberFormatException e) {
            throw new ErrorEnsambladoException(linea, "Número inválido '" + texto + "'.");
        }
    }

    private static String quitarComentarioRespetandoCadenas(String linea) {
        boolean enComillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char c = linea.charAt(i);
            if (c == '"' && (i == 0 || linea.charAt(i - 1) != '\\')) {
                enComillas = !enComillas;
            } else if (!enComillas) {
                if (c == '#' || c == ';') {
                    return linea.substring(0, i);
                }
                if (c == '/' && i + 1 < linea.length() && linea.charAt(i + 1) == '/') {
                    return linea.substring(0, i);
                }
            }
        }
        return linea;
    }
}
