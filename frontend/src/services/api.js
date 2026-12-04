const API_URL = 'http://localhost:8080/api/simulador';

export const simuladorAPI = {
  crearSesion: async (configuracion) => {
    const response = await fetch(`${API_URL}/sesiones`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(configuracion),
    });
    if (!response.ok) throw new Error('Error al iniciar la simulación');
    return response.json();
  },

  iniciarOperacion: async (configuracion) => {
    const response = await fetch(`${API_URL}/operaciones`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(configuracion),
    });
    if (!response.ok) {
      const err = await response.json().catch(() => ({}));
      throw new Error(err.mensaje || 'Error al iniciar la operación');
    }
    return response.json();
  },

  ejecutarPaso: async (sesionId) => {
    const url = sesionId ? `${API_URL}/paso?sesionId=${sesionId}` : `${API_URL}/paso`;
    const response = await fetch(url, { method: 'POST' });
    if (!response.ok) throw new Error('Error al ejecutar el paso');
    return response.json();
  },

  ejecutarTodo: async (sesionId) => {
    const url = sesionId ? `${API_URL}/ejecutar-todo?sesionId=${sesionId}` : `${API_URL}/ejecutar-todo`;
    const response = await fetch(url, { method: 'POST' });
    if (!response.ok) throw new Error('Error al ejecutar toda la simulación');
    return response.json();
  },

  reiniciar: async (sesionId) => {
    const url = sesionId ? `${API_URL}/reset?sesionId=${sesionId}` : `${API_URL}/reset`;
    const response = await fetch(url, { method: 'POST' });
    if (!response.ok) throw new Error('Error al reiniciar el simulador');
    return response.json();
  },

  // Conexión al comparador de métricas
  compararRendimiento: async (configuracion) => {
    const response = await fetch(`${API_URL}/comparar`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(configuracion),
    });
    if (!response.ok) throw new Error('Error al generar la comparativa');
    return response.json();
  }
};