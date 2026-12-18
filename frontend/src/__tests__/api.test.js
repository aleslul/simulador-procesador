import { describe, it, expect, vi, beforeEach } from 'vitest';
import { simuladorAPI } from '../services/api';

describe('simuladorAPI', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('ejecutarTodo envia sesionId y maxCiclos en la query string', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => ({ ciclosReloj: 9 }),
    });

    const res = await simuladorAPI.ejecutarTodo('abc-123', 500);
    expect(res.ciclosReloj).toBe(9);
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/ejecutar-todo?sesionId=abc-123&maxCiclos=500'),
      { method: 'POST' }
    );
  });

  it('parsea errores multiples de ensamblado con numero de linea', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: false,
      json: async () => ({
        codigo: 'ERROR_ENSAMBLADO',
        mensaje: 'Línea 2: Instrucción desconocida',
        linea: 2,
        errores: [
          { linea: 2, mensaje: 'Instrucción desconocida' },
          { linea: 4, mensaje: 'Registro inválido' },
        ],
      }),
    });

    await expect(simuladorAPI.crearSesion({ programa: 'BAD' })).rejects.toMatchObject({
      message: 'Línea 2: Instrucción desconocida',
      codigo: 'ERROR_ENSAMBLADO',
      errores: [
        { linea: 2, mensaje: 'Instrucción desconocida' },
        { linea: 4, mensaje: 'Registro inválido' },
      ],
    });
  });

  it('pasoAtras y ejecutarHastaCiclo llaman a los endpoints de depuracion', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => ({ ciclosReloj: 4 }),
    });

    await simuladorAPI.pasoAtras('sid-1');
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/paso-atras?sesionId=sid-1'),
      { method: 'POST' }
    );

    await simuladorAPI.ejecutarHastaCiclo('sid-1', 12);
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/ejecutar-hasta?sesionId=sid-1&cicloObjetivo=12'),
      { method: 'POST' }
    );
  });
});
