import { useState, useCallback, useEffect, useRef } from 'react';
import { simuladorAPI } from '../services/api';

export default function useSimulador() {
  const [estado, setEstado] = useState(null);
  const [cargandoActivo, setCargandoActivo] = useState(null);
  const [error, setError] = useState(null);
  const [erroresEnsamblado, setErroresEnsamblado] = useState([]);
  const [sesionId, setSesionId] = useState(null);
  const [reproduciendo, setReproduciendo] = useState(false);
  const [velocidadMs, setVelocidadMs] = useState(500);

  const reproduciendoRef = useRef(false);
  const sesionIdRef = useRef(null);
  const velocidadRef = useRef(500);

  useEffect(() => {
    reproduciendoRef.current = reproduciendo;
  }, [reproduciendo]);

  useEffect(() => {
    sesionIdRef.current = sesionId;
  }, [sesionId]);

  useEffect(() => {
    velocidadRef.current = velocidadMs;
  }, [velocidadMs]);

  const manejarError = (err) => {
    setError(err.message);
    setErroresEnsamblado(Array.isArray(err.errores) ? err.errores : []);
  };

  const pausarAutoplay = useCallback(() => {
    setReproduciendo(false);
    reproduciendoRef.current = false;
  }, []);

  const iniciarLaboratorio = useCallback(async (configuracion) => {
    pausarAutoplay();
    setCargandoActivo('inicio');
    setError(null);
    setErroresEnsamblado([]);
    try {
      const res = await simuladorAPI.crearSesion(configuracion);
      setSesionId(res.sesionId);
      setEstado(res.estadoInicial || res);
      return res;
    } catch (err) {
      manejarError(err);
      return null;
    } finally {
      setCargandoActivo(null);
    }
  }, [pausarAutoplay]);

  const iniciarLaboratorioOperacion = useCallback(async (configuracion) => {
    pausarAutoplay();
    setCargandoActivo('inicio');
    setError(null);
    setErroresEnsamblado([]);
    try {
      const res = await simuladorAPI.iniciarOperacion(configuracion);
      setSesionId(res.sesionId);
      setEstado(res.estadoInicial || res);
      return res;
    } catch (err) {
      manejarError(err);
      return null;
    } finally {
      setCargandoActivo(null);
    }
  }, [pausarAutoplay]);

  const avanzarCiclo = useCallback(async () => {
    const id = sesionIdRef.current;
    if (!id) return null;
    setCargandoActivo('paso');
    setError(null);
    try {
      const nuevoEstado = await simuladorAPI.ejecutarPaso(id);
      setEstado(nuevoEstado);
      if (nuevoEstado.finalizado) {
        pausarAutoplay();
      }
      return nuevoEstado;
    } catch (err) {
      pausarAutoplay();
      manejarError(err);
      return null;
    } finally {
      setCargandoActivo(null);
    }
  }, [pausarAutoplay]);

  const pasoAtras = useCallback(async () => {
    pausarAutoplay();
    const id = sesionIdRef.current;
    if (!id) return null;
    setCargandoActivo('atras');
    setError(null);
    try {
      const est = await simuladorAPI.pasoAtras(id);
      setEstado(est);
      return est;
    } catch (err) {
      manejarError(err);
      return null;
    } finally {
      setCargandoActivo(null);
    }
  }, [pausarAutoplay]);

  const ejecutarHastaCiclo = useCallback(async (cicloObjetivo) => {
    pausarAutoplay();
    const id = sesionIdRef.current;
    if (!id) return null;
    setCargandoActivo('hasta');
    setError(null);
    try {
      const est = await simuladorAPI.ejecutarHastaCiclo(id, cicloObjetivo);
      setEstado(est);
      return est;
    } catch (err) {
      manejarError(err);
      return null;
    } finally {
      setCargandoActivo(null);
    }
  }, [pausarAutoplay]);

  const configurarDepuracion = useCallback(async (depuracion) => {
    const id = sesionIdRef.current;
    if (!id) return null;
    try {
      return await simuladorAPI.configurarDepuracion(id, depuracion);
    } catch (err) {
      manejarError(err);
      return null;
    }
  }, []);

  const ejecutarTodo = useCallback(async (maxCiclos = 10000) => {
    pausarAutoplay();
    const id = sesionIdRef.current;
    if (!id) return null;
    setCargandoActivo('todo');
    setError(null);
    try {
      const estadoFinal = await simuladorAPI.ejecutarTodo(id, maxCiclos);
      setEstado(estadoFinal);
      return estadoFinal;
    } catch (err) {
      manejarError(err);
      return null;
    } finally {
      setCargandoActivo(null);
    }
  }, [pausarAutoplay]);

  const reiniciar = useCallback(async () => {
    pausarAutoplay();
    const id = sesionIdRef.current;
    if (!id) return null;
    setCargandoActivo('reiniciar');
    setError(null);
    try {
      const estadoReinicio = await simuladorAPI.reiniciar(id);
      setEstado(estadoReinicio);
      return estadoReinicio;
    } catch (err) {
      manejarError(err);
      return null;
    } finally {
      setCargandoActivo(null);
    }
  }, [pausarAutoplay]);

  const alternarAutoplay = useCallback(() => {
    if (!sesionIdRef.current) return;
    setReproduciendo((prev) => !prev);
  }, []);

  // Bucle de reproducción automática (4.4)
  useEffect(() => {
    if (!reproduciendo) return undefined;
    let cancelado = false;
    let timerId = null;

    const tick = async () => {
      if (cancelado || !reproduciendoRef.current || !sesionIdRef.current) return;
      const res = await avanzarCiclo();
      if (cancelado || !reproduciendoRef.current || !res || res.finalizado) {
        setReproduciendo(false);
        return;
      }
      timerId = setTimeout(tick, velocidadRef.current);
    };

    timerId = setTimeout(tick, 50);
    return () => {
      cancelado = true;
      if (timerId) clearTimeout(timerId);
    };
  }, [reproduciendo, avanzarCiclo]);

  return {
    estado,
    sesionId,
    cargandoActivo,
    error,
    erroresEnsamblado,
    reproduciendo,
    velocidadMs,
    setVelocidadMs,
    alternarAutoplay,
    pausarAutoplay,
    iniciarLaboratorio,
    iniciarLaboratorioOperacion,
    avanzarCiclo,
    pasoAtras,
    ejecutarHastaCiclo,
    configurarDepuracion,
    ejecutarTodo,
    reiniciar,
  };
}
