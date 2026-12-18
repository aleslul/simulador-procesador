import { useState, useEffect, lazy, Suspense } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import Button from './components/common/Button';
import Layout from './components/layout/Layout';
import DatapathCanvas from './components/simulator/DatapathCanvas';
import PipelineView from './components/simulator/PipelineView';
import ControlPanel from './components/simulator/ControlPanel';
import StatePanel from './components/simulator/StatePanel';
import TerminalLog from './components/simulator/TerminalLog';
import ComparisonModal from './components/simulator/ComparisonModal';
import useSimulador from './hooks/useSimulador';
import SpaceTimeModal from './components/simulator/SpaceTimeModal';

// Carga diferida de Three.js (~1000 líneas) para reducir el bundle inicial (5.6)
const CinematicaIntro = lazy(() => import('./components/3d/CinematicaIntro'));

const CODIGO_INICIAL_EDITOR = `# Programa MIPS-32 personalizado
.text
LI   $t0, 10
LI   $t1, 5
ADD  $t2, $t0, $t1
SLL  $t3, $t2, 1
MOVE $a0, $t3
LI   $v0, 1
SYSCALL
LI   $v0, 10
SYSCALL`;

function construirPayloadSesion(cfg) {
  const cacheCfg = cfg.cacheHabilitada
    ? {
        habilitada: true,
        tamanoBytes: 256,
        tamanoBloqueBytes: 16,
        asociatividad: 2,
        politicaReemplazo: 'LRU',
        politicaEscritura: 'WRITE_BACK',
        penalizacionFalloCiclos: 4,
      }
    : null;

  return {
    modo: cfg.modo,
    ejemplo: cfg.tipoEntrada === 'ejemplo' ? cfg.programa : null,
    programa: cfg.tipoEntrada === 'editor' ? cfg.codigoPersonalizado : null,
    forwardingHabilitado: cfg.forwarding,
    deteccionRiesgosHabilitada: cfg.deteccionRiesgos,
    prediccionSaltos: cfg.prediccion,
    resolucionSaltoEnId: cfg.resolucionSaltoEnId,
    memoriaUnificada: cfg.memoriaUnificada,
    escrituraMediaCiclo: cfg.escrituraMediaCiclo,
    tipoUnidadControl: cfg.tipoUnidadControl,
    delaySlotHabilitado: cfg.delaySlot,
    btbHabilitada: cfg.btb,
    cacheInstrucciones: cacheCfg,
    cacheDatos: cacheCfg,
  };
}

function App() {
  const [faseActual, setFaseActual] = useState('menu');
  const [isFocusMode, setIsFocusMode] = useState(false);
  const [initialLabLoad, setInitialLabLoad] = useState(true);

  const [showComparison, setShowComparison] = useState(false);
  const [showSpaceTime, setShowSpaceTime] = useState(false);

  const [config, setConfig] = useState({
    tipoEntrada: 'ejemplo',
    programa: 'BASICO_SIN_RIESGOS',
    codigoPersonalizado: CODIGO_INICIAL_EDITOR,
    operacion: 'ADD',
    valA: 15,
    valB: 10,
    direccion: 0,
    modo: 'PIPELINE',
    tipoUnidadControl: 'CABLEADA',
    prediccion: 'SIEMPRE_NO_TOMADO',
    forwarding: true,
    deteccionRiesgos: true,
    resolucionSaltoEnId: false,
    delaySlot: false,
    btb: false,
    memoriaUnificada: false,
    escrituraMediaCiclo: true,
    cacheHabilitada: false,
  });

  const {
    estado,
    cargandoActivo,
    error,
    erroresEnsamblado,
    reproduciendo,
    velocidadMs,
    setVelocidadMs,
    alternarAutoplay,
    iniciarLaboratorio,
    iniciarLaboratorioOperacion,
    avanzarCiclo,
    pasoAtras,
    ejecutarHastaCiclo,
    configurarDepuracion,
    ejecutarTodo,
    reiniciar,
  } = useSimulador();

  useEffect(() => {
    const handleKeyDown = (e) => {
      if (e.key === 'Escape' && isFocusMode) {
        setIsFocusMode(false);
        setInitialLabLoad(false);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isFocusMode]);

  const iniciarDesdeConfig = async (cfg) => {
    if (cfg.tipoEntrada === 'operacion') {
      await iniciarLaboratorioOperacion({
        operacion: cfg.operacion,
        a: cfg.valA === '' ? 0 : cfg.valA,
        b: cfg.valB === '' ? 0 : cfg.valB,
        direccion: cfg.direccion === '' ? 0 : cfg.direccion,
        modo: cfg.modo,
        forwardingHabilitado: cfg.forwarding,
        deteccionRiesgosHabilitada: cfg.deteccionRiesgos,
        prediccionSaltos: cfg.prediccion,
        resolucionSaltoEnId: cfg.resolucionSaltoEnId,
        memoriaUnificada: cfg.memoriaUnificada,
        escrituraMediaCiclo: cfg.escrituraMediaCiclo,
        tipoUnidadControl: cfg.tipoUnidadControl,
      });
    } else {
      await iniciarLaboratorio(construirPayloadSesion(cfg));
    }
  };

  const handleIngresar = () => setFaseActual('cinematica');

  const handleTerminarCinematica = async () => {
    setInitialLabLoad(true);
    await iniciarDesdeConfig(config);
    setFaseActual('laboratorio');
    setTimeout(() => { setInitialLabLoad(false); }, 2500);
  };

  const handleSalirLaboratorio = () => {
    setIsFocusMode(false);
    setFaseActual('menu');
  };

  const handleCambiarConfiguracion = async (nuevaConfig, soloEstadoLocal = false) => {
    setConfig(nuevaConfig);
    if (!soloEstadoLocal) {
      await iniciarDesdeConfig(nuevaConfig);
    }
  };

  const handleBotonReiniciar = async () => {
    await reiniciar();
  };

  const elevacion = {
    oculto: { opacity: 0, y: 40 },
    visible: { opacity: 1, y: 0 },
  };

  const fisicaSuave = { type: 'spring', stiffness: 70, damping: 20 };

  return (
    <div className="relative w-full h-screen overflow-hidden bg-nebula-surface">
      <AnimatePresence>
        {faseActual === 'cinematica' && (
          <Suspense
            fallback={
              <div className="absolute inset-0 z-40 flex items-center justify-center bg-slate-950 text-white text-sm font-bold">
                Cargando escena 3D del procesador...
              </div>
            }
          >
            <CinematicaIntro onAnimationComplete={handleTerminarCinematica} fase={faseActual} />
          </Suspense>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {faseActual === 'menu' && (
          <motion.div
            initial={{ opacity: 0, scale: 0.95 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 1.05 }}
            transition={{ duration: 0.5 }}
            className="absolute inset-0 z-50 flex items-center justify-center p-4 bg-nebula-surface"
          >
            <div className="bg-white/90 backdrop-blur-xl p-12 rounded-3xl shadow-2xl border border-nebula-border text-center max-w-xl w-full">
              <h1 className="text-5xl font-bold text-nebula-primary mb-3 tracking-wide">MIPS Lab 3D</h1>
              <p className="text-nebula-purple font-medium text-xl mb-8">Procesador Interactivo</p>

              <div className="grid grid-cols-2 gap-4 text-left mb-10">
                <label className="flex flex-col gap-1 text-sm font-semibold text-nebula-text">
                  Programa Base:
                  <select
                    value={config.programa}
                    onChange={(e) => setConfig({ ...config, tipoEntrada: 'ejemplo', programa: e.target.value })}
                    className="bg-nebula-bg border border-nebula-border rounded-lg px-3 py-2 text-sm outline-none focus-visible:ring-2 focus-visible:ring-nebula-primary"
                  >
                    <option value="BASICO_SIN_RIESGOS">Básico (Sin riesgos)</option>
                    <option value="RIESGO_DATOS_RAW">Riesgo de Datos (RAW)</option>
                    <option value="RIESGO_LOAD_USE">Riesgo Load-Use</option>
                    <option value="LOAD_USE_REORDENADO">Load-Use Reordenado</option>
                    <option value="RIESGO_CONTROL_BUCLE">Bucle (Control)</option>
                    <option value="RIESGO_ESTRUCTURAL">Riesgo Estructural</option>
                    <option value="FUNCION_PILA_FACTORIAL">Factorial Recursivo (Pila)</option>
                  </select>
                </label>
                <label className="flex flex-col gap-1 text-sm font-semibold text-nebula-text">
                  Modo:
                  <select
                    value={config.modo}
                    onChange={(e) => setConfig({ ...config, modo: e.target.value })}
                    className="bg-nebula-bg border border-nebula-border rounded-lg px-3 py-2 text-sm outline-none focus-visible:ring-2 focus-visible:ring-nebula-primary"
                  >
                    <option value="PIPELINE">Pipeline (5 Etapas)</option>
                    <option value="SIN_PIPELINE">Secuencial (5 ciclos)</option>
                    <option value="MULTICICLO">Multiciclo Real (3-5)</option>
                    <option value="MONOCICLO">Monociclo (1 ciclo)</option>
                  </select>
                </label>
              </div>

              <div className="flex flex-wrap gap-3 justify-center">
                <Button onClick={handleIngresar} variant="primary">
                  {cargandoActivo === 'inicio' ? 'Iniciando Hardware...' : 'Ingresar con Intro 3D'}
                </Button>
                <Button onClick={handleTerminarCinematica} variant="secondary">
                  Saltar Intro e Ir al Lab
                </Button>
              </div>

              <motion.p
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                transition={{ delay: 0.9, duration: 0.8 }}
                className="mt-8 pt-5 border-t border-slate-200/70 text-xs text-slate-600 tracking-widest"
              >
                Hecho por: <span className="font-semibold text-slate-800">Vita</span>
                {' · '}
                <span className="font-semibold text-slate-800">Aleslul</span>
                {' · '}
                <span className="font-semibold text-slate-800">Carlitos</span>
              </motion.p>
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {faseActual === 'laboratorio' && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.5 }}
            className="absolute inset-0 z-40 bg-nebula-surface/95 backdrop-blur-sm"
          >
            <Layout
              cicloActual={estado?.ciclosReloj || 0}
              isFocusMode={isFocusMode}
              controlPanel={
                <motion.div
                  variants={elevacion}
                  initial="oculto"
                  animate="visible"
                  transition={{ ...fisicaSuave, delay: initialLabLoad ? 1.5 : 0.1 }}
                  className="h-full"
                >
                  <ControlPanel
                    onEjecutarPaso={avanzarCiclo}
                    onPasoAtras={pasoAtras}
                    onEjecutarHastaCiclo={ejecutarHastaCiclo}
                    onConfigurarDepuracion={configurarDepuracion}
                    onEjecutarTodo={ejecutarTodo}
                    onReiniciar={handleBotonReiniciar}
                    reproduciendo={reproduciendo}
                    velocidadMs={velocidadMs}
                    onVelocidadChange={setVelocidadMs}
                    onAlternarAutoplay={alternarAutoplay}
                    cargandoActivo={cargandoActivo}
                    erroresEnsamblado={erroresEnsamblado}
                    config={config}
                    onConfigChange={handleCambiarConfiguracion}
                  />
                </motion.div>
              }
              statePanel={
                <motion.div
                  variants={elevacion}
                  initial="oculto"
                  animate="visible"
                  transition={{ ...fisicaSuave, delay: initialLabLoad ? 0.5 : 0.1 }}
                  className="h-full"
                >
                  <StatePanel estado={estado} />
                </motion.div>
              }
            >
              {isFocusMode && (
                <motion.div
                  variants={elevacion}
                  initial="oculto"
                  animate="visible"
                  transition={{ ...fisicaSuave, delay: 0.1 }}
                  className="absolute top-6 right-6 z-50 flex flex-col gap-3 bg-white/90 backdrop-blur-md p-5 rounded-2xl shadow-2xl border border-slate-200"
                >
                  <h3 className="text-xs font-bold text-nebula-primary uppercase tracking-widest text-center mb-1">
                    Controles
                  </h3>
                  <Button variant="secondary" onClick={pasoAtras} disabled={cargandoActivo !== null || reproduciendo}>
                    Atrás
                  </Button>
                  <Button variant="accent" onClick={avanzarCiclo} disabled={cargandoActivo !== null || reproduciendo}>
                    Paso
                  </Button>
                  <Button variant="primary" onClick={alternarAutoplay}>
                    {reproduciendo ? 'Pausar' : 'Autoplay'}
                  </Button>
                  <Button variant="secondary" onClick={handleBotonReiniciar} disabled={cargandoActivo !== null}>
                    Reset
                  </Button>
                  <hr className="border-slate-200 my-1" />
                  <Button variant="secondary" onClick={() => { setIsFocusMode(false); setInitialLabLoad(false); }}>
                    Salir
                  </Button>
                </motion.div>
              )}

              <div className={`flex flex-col h-full ${isFocusMode ? '' : 'gap-4'}`}>
                {!isFocusMode && (
                  <motion.div
                    initial={{ opacity: 0, y: -10 }}
                    animate={{ opacity: 1, y: 0 }}
                    transition={{ duration: 0.4 }}
                    className="flex justify-between items-center shrink-0"
                  >
                    <h2 className="text-xl font-bold text-nebula-text">Lab Principal</h2>
                    <div className="flex gap-3">
                      <button
                        type="button"
                        onClick={() => setShowComparison(true)}
                        className="px-6 py-2.5 rounded-full text-sm font-semibold tracking-wide transition-all duration-300 ease-in-out shadow-sm bg-purple-100 hover:bg-purple-200 text-purple-900 border border-purple-300 hover:scale-105 active:scale-95 cursor-pointer"
                      >
                        Comparar
                      </button>
                      <Button onClick={() => { setIsFocusMode(true); setInitialLabLoad(false); }} variant="accent">
                        Pantalla Completa
                      </Button>
                      <Button onClick={handleSalirLaboratorio} variant="secondary">
                        Salir
                      </Button>
                    </div>
                  </motion.div>
                )}

                {error && (
                  <div role="alert" className="bg-red-100 border border-red-300 text-red-800 px-4 py-3 rounded-lg text-sm font-bold shadow-sm">
                    Error: {error}
                  </div>
                )}

                <motion.div
                  variants={elevacion}
                  initial="oculto"
                  animate="visible"
                  transition={{ ...fisicaSuave, delay: isFocusMode ? 0.1 : (initialLabLoad ? 2.0 : 0.1) }}
                  className={`flex-1 overflow-hidden ${isFocusMode ? 'h-full shadow-2xl rounded-2xl' : 'min-h-[560px]'}`}
                >
                  <DatapathCanvas estado={estado} modo={config.modo} />
                </motion.div>

                {!isFocusMode && (
                  <motion.div
                    variants={elevacion}
                    initial="oculto"
                    animate="visible"
                    transition={{ ...fisicaSuave, delay: initialLabLoad ? 1.0 : 0.1 }}
                    className="shrink-0 flex flex-col gap-4"
                  >
                    <PipelineView estado={estado} modo={config.modo} />
                    <TerminalLog
                      cycle={estado?.ciclosReloj || 0}
                      eventos={estado?.eventosCiclo || ['Esperando inicio de reloj...']}
                    />
                  </motion.div>
                )}
              </div>
            </Layout>
          </motion.div>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {showSpaceTime && (
          <SpaceTimeModal estado={estado} onClose={() => setShowSpaceTime(false)} />
        )}
      </AnimatePresence>

      <AnimatePresence>
        {showComparison && (
          <ComparisonModal config={config} onClose={() => setShowComparison(false)} />
        )}
      </AnimatePresence>

      <AnimatePresence>
        {faseActual === 'cinematica' && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.3 }}
            className="absolute bottom-10 right-10 z-50"
          >
            <Button
              onClick={handleTerminarCinematica}
              variant="secondary"
              className="bg-white/80 backdrop-blur-md border border-slate-300 shadow-xl"
            >
              Saltar Animación
            </Button>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}

export default App;
