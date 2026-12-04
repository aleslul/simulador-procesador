import { useState } from 'react';
import { simuladorAPI } from '../services/api';

export default function useSimulador() {
  const [estado, setEstado] = useState(null);
  const [cargandoActivo, setCargandoActivo] = useState(null); 
  const [error, setError] = useState(null);
  const [sesionId, setSesionId] = useState(null); 

  const iniciarLaboratorio = async (configuracion) => {
    setCargandoActivo('inicio'); setError(null);
    try {
      const res = await simuladorAPI.crearSesion(configuracion);
      setSesionId(res.sesionId);
      setEstado(res.estadoInicial || res); 
    } catch (err) { setError(err.message); } 
    finally { setCargandoActivo(null); }
  };

  // ¡NUEVO! Hook para iniciar por Operación Desplegable
  const iniciarLaboratorioOperacion = async (configuracion) => {
    setCargandoActivo('inicio'); setError(null);
    try {
      const res = await simuladorAPI.iniciarOperacion(configuracion);
      setSesionId(res.sesionId);
      setEstado(res.estadoInicial || res);
    } catch (err) { setError(err.message); } 
    finally { setCargandoActivo(null); }
  };

  const avanzarCiclo = async () => {
    if (!sesionId) return;
    setCargandoActivo('paso'); setError(null);
    try {
      const nuevoEstado = await simuladorAPI.ejecutarPaso(sesionId);
      setEstado(nuevoEstado);
      await new Promise(r => setTimeout(r, 150));
    } catch (err) { setError(err.message); } 
    finally { setCargandoActivo(null); }
  };

  const ejecutarTodo = async () => {
    if (!sesionId) return;
    setCargandoActivo('todo'); setError(null);
    try {
      const estadoFinal = await simuladorAPI.ejecutarTodo(sesionId);
      setEstado(estadoFinal);
      await new Promise(r => setTimeout(r, 150));
    } catch (err) { setError(err.message); } 
    finally { setCargandoActivo(null); }
  };

  const reiniciar = async () => {
    if (!sesionId) return;
    setCargandoActivo('reiniciar'); setError(null);
    try {
      const estadoReinicio = await simuladorAPI.reiniciar(sesionId);
      setEstado(estadoReinicio);
      await new Promise(r => setTimeout(r, 150));
    } catch (err) { setError(err.message); } 
    finally { setCargandoActivo(null); }
  };

  return { estado, cargandoActivo, error, iniciarLaboratorio, iniciarLaboratorioOperacion, avanzarCiclo, ejecutarTodo, reiniciar };
}