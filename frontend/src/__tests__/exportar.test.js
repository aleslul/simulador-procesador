import { describe, it, expect } from 'vitest';
import { generarCSV } from '../utils/exportar';

describe('exportar utilidades CSV', () => {
  it('genera CSV escapando comas y comillas correctamente', () => {
    const csv = generarCSV(
      ['Instrucción', 'C1', 'C2'],
      [
        ['ADD $t0, $s0, $s1', 'IF', 'ID'],
        ['LW $t1, 0($zero)', '', 'IF'],
      ]
    );
    const lineas = csv.split('\n');
    expect(lineas[0]).toBe('Instrucción,C1,C2');
    expect(lineas[1]).toBe('"ADD $t0, $s0, $s1",IF,ID');
    expect(lineas[2]).toBe('"LW $t1, 0($zero)",,IF');
  });
});
