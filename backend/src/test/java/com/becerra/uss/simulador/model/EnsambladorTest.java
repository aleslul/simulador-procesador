package com.becerra.uss.simulador.model;

import com.becerra.uss.simulador.exception.ErrorEnsambladoException;
import com.becerra.uss.simulador.exception.SolicitudInvalidaException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EnsambladorTest {

    @Test
    void soportaEspacioEntreOffsetYParentesisEnLwYSw() {
        String src = String.join("\n",
                "LW $t0, 4 ($s0)",
                "SW $t0, 8 ( $s1 )"
        );
        ProgramaEnsamblado prog = Ensamblador.ensamblar(src);
        assertEquals(2, prog.instrucciones().size());
        assertEquals(4, prog.instrucciones().get(0).inmediato());
        assertEquals(BancoRegistros.indiceDe("$s0"), prog.instrucciones().get(0).rs());
        assertEquals(8, prog.instrucciones().get(1).inmediato());
        assertEquals(BancoRegistros.indiceDe("$s1"), prog.instrucciones().get(1).rs());
    }

    @Test
    void soportaHex32BitsSinSignoYNoInterpretaCeroInicialComoOctal() {
        String src = String.join("\n",
                ".REG $t0 0xFFFFFFFF",
                ".REG $t1 0x80000000",
                ".REG $t2 010",
                "ADDI $t3, $zero, 010"
        );
        ProgramaEnsamblado prog = Ensamblador.ensamblar(src);
        assertEquals(-1, prog.registrosIniciales().get(BancoRegistros.indiceDe("$t0")));
        assertEquals(Integer.MIN_VALUE, prog.registrosIniciales().get(BancoRegistros.indiceDe("$t1")));
        assertEquals(10, prog.registrosIniciales().get(BancoRegistros.indiceDe("$t2")));
        assertEquals(10, prog.instrucciones().get(0).inmediato());
    }

    @Test
    void reportaTodosLosErroresConNumeroDeLinea() {
        String src = String.join("\n",
                "ADD $t0, $s0, $s1",
                "FOO $t0, $t1, $t2",
                "ADD $malo, $s0, $s1",
                "BEQ $t0, $t1, ETIQUETA_INEXISTENTE"
        );
        ErrorEnsambladoException ex = assertThrows(ErrorEnsambladoException.class, () -> Ensamblador.ensamblar(src));
        assertEquals(3, ex.getErrores().size());
        assertEquals(2, ex.getErrores().get(0).linea());
        assertEquals(3, ex.getErrores().get(1).linea());
        assertEquals(4, ex.getErrores().get(2).linea());
    }

    @Test
    void ejemploInexistenteLanzaSolicitudInvalida() {
        SolicitudInvalidaException ex = assertThrows(SolicitudInvalidaException.class,
                () -> ProgramaPorDefecto.porClave("EJEMPLO_QUE_NO_EXISTE"));
        assertEquals("EJEMPLO_INVALIDO", ex.getCodigo());
    }
}
