import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import MipsEditor from '../components/simulator/MipsEditor';
import SpaceTimeModal from '../components/simulator/SpaceTimeModal';

describe('MipsEditor', () => {
  it('muestra errores por linea y dispara onCargar', () => {
    const onCargar = vi.fn();
    render(
      <MipsEditor
        valor={'ADD $t0, $s0, $s1\nFOO $t1, $t2'}
        onChange={() => {}}
        onCargar={onCargar}
        errores={[{ linea: 2, mensaje: "Instrucción MIPS desconocida 'FOO'." }]}
      />
    );

    expect(screen.getByRole('alert')).toHaveTextContent('Línea 2: Instrucción MIPS desconocida');
    fireEvent.click(screen.getByRole('button', { name: /Ensamblar y Cargar/i }));
    expect(onCargar).toHaveBeenCalledTimes(1);
  });
});

describe('SpaceTimeModal', () => {
  it('renderiza filas del diagrama y botones de exportacion', () => {
    const estado = {
      diagramaEspacioTiempo: [
        { inst: 'ADD $t0, $s0, $s1', ciclos: ['IF', 'ID', 'EX', 'MEM', 'WB'] },
        { inst: 'LW $t1, 0($zero)', ciclos: ['', 'IF', 'ID', 'CACHE', 'MEM'] },
      ],
    };
    render(<SpaceTimeModal estado={estado} embedded />);

    expect(screen.getByText('ADD $t0, $s0, $s1')).toBeInTheDocument();
    expect(screen.getByText('CACHE')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Exportar CSV/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Exportar PNG/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Exportar PDF/i })).toBeInTheDocument();
  });
});
