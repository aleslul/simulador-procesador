const API_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080/api/simulador';

async function parsearError(response, fallback) {
  const errBody = await response.json().catch(() => ({}));
  const error = new Error(errBody.mensaje || fallback);
  error.codigo = errBody.codigo || null;
  error.linea = errBody.linea ?? null;
  error.errores = Array.isArray(errBody.errores) ? errBody.errores : null;
  return error;
}

export const simuladorAPI = {
  crearSesion: async (configuracion) => {
    const response = await fetch(`${API_URL}/sesiones`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(configuracion),
    });
    if (!response.ok) throw await parsearError(response, 'Error al iniciar la simulación');
    return response.json();
  },

  iniciarOperacion: async (configuracion) => {
    const response = await fetch(`${API_URL}/operaciones`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(configuracion),
    });
    if (!response.ok) throw await parsearError(response, 'Error al iniciar la operación');
    return response.json();
  },

  ejecutarPaso: async (sesionId) => {
    const url = sesionId ? `${API_URL}/paso?sesionId=${encodeURIComponent(sesionId)}` : `${API_URL}/paso`;
    const response = await fetch(url, { method: 'POST' });
    if (!response.ok) throw await parsearError(response, 'Error al ejecutar el paso');
    return response.json();
  },

  pasoAtras: async (sesionId) => {
    const url = sesionId ? `${API_URL}/paso-atras?sesionId=${encodeURIComponent(sesionId)}` : `${API_URL}/paso-atras`;
    const response = await fetch(url, { method: 'POST' });
    if (!response.ok) throw await parsearError(response, 'Error al retroceder un ciclo');
    return response.json();
  },

  ejecutarHastaCiclo: async (sesionId, cicloObjetivo) => {
    const params = new URLSearchParams();
    if (sesionId) params.set('sesionId', sesionId);
    params.set('cicloObjetivo', String(cicloObjetivo));
    const response = await fetch(`${API_URL}/ejecutar-hasta?${params.toString()}`, { method: 'POST' });
    if (!response.ok) throw await parsearError(response, 'Error al ejecutar hasta el ciclo indicado');
    return response.json();
  },

  configurarDepuracion: async (sesionId, depuracion) => {
    const url = sesionId ? `${API_URL}/depuracion?sesionId=${encodeURIComponent(sesionId)}` : `${API_URL}/depuracion`;
    const response = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(depuracion),
    });
    if (!response.ok) throw await parsearError(response, 'Error al configurar depuración');
    return response.json();
  },

  ejecutarTodo: async (sesionId, maxCiclos) => {
    const params = new URLSearchParams();
    if (sesionId) params.set('sesionId', sesionId);
    if (maxCiclos != null) params.set('maxCiclos', String(maxCiclos));
    const query = params.toString();
    const url = query ? `${API_URL}/ejecutar-todo?${query}` : `${API_URL}/ejecutar-todo`;
    const response = await fetch(url, { method: 'POST' });
    if (!response.ok) throw await parsearError(response, 'Error al ejecutar toda la simulación');
    return response.json();
  },

  reiniciar: async (sesionId) => {
    const url = sesionId ? `${API_URL}/reset?sesionId=${encodeURIComponent(sesionId)}` : `${API_URL}/reset`;
    const response = await fetch(url, { method: 'POST' });
    if (!response.ok) throw await parsearError(response, 'Error al reiniciar el simulador');
    return response.json();
  },

  compararRendimiento: async (configuracion) => {
    const response = await fetch(`${API_URL}/comparar`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(configuracion),
    });
    if (!response.ok) throw await parsearError(response, 'Error al generar la comparativa');
    return response.json();
  },

  compararPersonalizado: async (solicitud) => {
    const response = await fetch(`${API_URL}/comparar-personalizado`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(solicitud),
    });
    if (!response.ok) throw await parsearError(response, 'Error al generar la comparativa personalizada');
    return response.json();
  },
};
