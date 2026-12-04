import { useState, useEffect } from 'react';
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
import CinematicaIntro from './components/3d/CinematicaIntro';
import SpaceTimeModal from './components/simulator/SpaceTimeModal';

function App() {
  const [faseActual, setFaseActual] = useState('menu'); 
  const [isFocusMode, setIsFocusMode] = useState(false);
  const [initialLabLoad, setInitialLabLoad] = useState(true);
  
  const [showComparison, setShowComparison] = useState(false);
  const [showSpaceTime, setShowSpaceTime] = useState(false);
  
  const [config, setConfig] = useState({
    tipoEntrada: "ejemplo", 
    programa: "BASICO_SIN_RIESGOS",
    operacion: "ADD",
    valA: 15,
    valB: 10,
    direccion: 0,
    modo: "PIPELINE",
    prediccion: "SIEMPRE_NO_TOMADO",
    forwarding: true,
    deteccionRiesgos: true
  });
  
  const { estado, cargandoActivo, error, iniciarLaboratorio, iniciarLaboratorioOperacion, avanzarCiclo, ejecutarTodo, reiniciar } = useSimulador();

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

  const handleIngresar = () => setFaseActual('cinematica');

  const handleTerminarCinematica = async () => {
    setInitialLabLoad(true);
    
    if (config.tipoEntrada === 'ejemplo') {
      await iniciarLaboratorio({ 
        modo: config.modo, 
        ejemplo: config.programa, 
        forwardingHabilitado: config.forwarding, 
        deteccionRiesgosHabilitada: config.deteccionRiesgos 
      });
    } else {
      await iniciarLaboratorioOperacion({
        operacion: config.operacion,
        a: config.valA === '' ? 0 : config.valA,
        b: config.valB === '' ? 0 : config.valB,
        direccion: config.direccion === '' ? 0 : config.direccion,
        modo: config.modo,
        forwardingHabilitado: config.forwarding,
        deteccionRiesgosHabilitada: config.deteccionRiesgos
      });
    }

    setFaseActual('laboratorio');
    setTimeout(() => { setInitialLabLoad(false); }, 2500);
  };

  const handleSalirLaboratorio = () => {
    setIsFocusMode(false);
    setFaseActual('menu');
  };

  const handleCambiarConfiguracion = async (nuevaConfig) => {
    setConfig(nuevaConfig);
    if (nuevaConfig.tipoEntrada === 'ejemplo') {
      await iniciarLaboratorio({ 
        modo: nuevaConfig.modo, 
        ejemplo: nuevaConfig.programa, 
        forwardingHabilitado: nuevaConfig.forwarding, 
        deteccionRiesgosHabilitada: nuevaConfig.deteccionRiesgos 
      });
    } else {
      await iniciarLaboratorioOperacion({
        operacion: nuevaConfig.operacion,
        a: nuevaConfig.valA === '' ? 0 : nuevaConfig.valA,
        b: nuevaConfig.valB === '' ? 0 : nuevaConfig.valB,
        direccion: nuevaConfig.direccion === '' ? 0 : nuevaConfig.direccion,
        modo: nuevaConfig.modo,
        forwardingHabilitado: nuevaConfig.forwarding,
        deteccionRiesgosHabilitada: nuevaConfig.deteccionRiesgos
      });
    }
  };

  const handleBotonReiniciar = async () => {
    await reiniciar(); 
  };

  const elevacion = {
    oculto: { opacity: 0, y: 40 },
    visible: { opacity: 1, y: 0 }
  };
  
  const fisicaSuave = { type: "spring", stiffness: 70, damping: 20 }; 

  return (
    <div className="relative w-full h-screen overflow-hidden bg-nebula-surface">
      
      <AnimatePresence>
        {faseActual === 'cinematica' && (
          <CinematicaIntro onAnimationComplete={handleTerminarCinematica} fase={faseActual} />
        )}
      </AnimatePresence>

      <AnimatePresence>
        {faseActual === 'menu' && (
          <motion.div 
            initial={{ opacity: 0, scale: 0.95 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0, scale: 1.05 }}
            transition={{ duration: 0.5 }}
            className="absolute inset-0 z-50 flex items-center justify-center p-4 bg-nebula-surface"
          >
            <div className="bg-white/80 backdrop-blur-xl p-12 rounded-3xl shadow-2xl border border-nebula-border text-center max-w-xl w-full">
              <h1 className="text-5xl font-bold text-nebula-primary mb-3 tracking-wide">MIPS Lab 3D</h1>
              <p className="text-nebula-purple font-medium text-xl mb-8">Procesador Interactivo</p>
              
              <div className="grid grid-cols-2 gap-4 text-left mb-10">
                 <label className="flex flex-col gap-1 text-sm font-semibold text-nebula-text">
                  Programa Base:
                  <select value={config.programa} onChange={(e) => setConfig({...config, tipoEntrada: 'ejemplo', programa: e.target.value})} className="bg-nebula-bg border border-nebula-border rounded-lg px-3 py-2 text-sm outline-none focus:border-nebula-primary">
                    <option value="BASICO_SIN_RIESGOS">Básico (Sin riesgos)</option>
                    <option value="RIESGO_DATOS_RAW">Riesgo de Datos (RAW)</option>
                    <option value="RIESGO_LOAD_USE">Riesgo Load-Use</option>
                    <option value="RIESGO_CONTROL_BUCLE">Bucle (Control)</option>
                  </select>
                </label>
                <label className="flex flex-col gap-1 text-sm font-semibold text-nebula-text">
                  Modo:
                  <select value={config.modo} onChange={(e) => setConfig({...config, modo: e.target.value})} className="bg-nebula-bg border border-nebula-border rounded-lg px-3 py-2 text-sm outline-none focus:border-nebula-primary">
                    <option value="PIPELINE">Pipeline (5 Etapas)</option>
                    <option value="SIN_PIPELINE">Secuencial</option>
                  </select>
                </label>
              </div>

              <div className="flex flex-col gap-4 items-center">
                <Button onClick={handleIngresar} variant="primary">
                  {cargandoActivo === 'inicio' ? 'Iniciando Hardware...' : 'Ingresar al Laboratorio'}
                </Button>
              </div>

              {/* CRÉDITOS */}
              <motion.p
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                transition={{ delay: 0.9, duration: 0.8 }}
                className="mt-8 pt-5 border-t border-slate-200/70 text-xs text-slate-400 tracking-widest"
              >
                Hecho por: <span className="font-semibold text-slate-500">Vita</span>
                {' · '}
                <span className="font-semibold text-slate-500">Aleslul</span>
                {' · '}
                <span className="font-semibold text-slate-500">Carlitos</span>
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
                <motion.div variants={elevacion} initial="oculto" animate="visible" transition={{ ...fisicaSuave, delay: initialLabLoad ? 1.5 : 0.1 }} className="h-full">
                  <ControlPanel onEjecutarPaso={avanzarCiclo} onEjecutarTodo={ejecutarTodo} onReiniciar={handleBotonReiniciar} cargandoActivo={cargandoActivo} config={config} onConfigChange={handleCambiarConfiguracion} />
                </motion.div>
              }
              statePanel={
                <motion.div variants={elevacion} initial="oculto" animate="visible" transition={{ ...fisicaSuave, delay: initialLabLoad ? 0.5 : 0.1 }} className="h-full">
                  <StatePanel estado={estado} />
                </motion.div>
              }
            >
              
              {isFocusMode && (
                <motion.div variants={elevacion} initial="oculto" animate="visible" transition={{ ...fisicaSuave, delay: 0.1 }} className="absolute top-6 right-6 z-50 flex flex-col gap-3 bg-white/80 backdrop-blur-md p-5 rounded-2xl shadow-2xl border border-slate-200">
                  <h3 className="text-xs font-bold text-nebula-primary uppercase tracking-widest text-center mb-1">Controles</h3>
                  <Button variant="accent" onClick={avanzarCiclo} disabled={cargandoActivo !== null}>{cargandoActivo === '⏭ Siguiente paso' ? '...' : 'Paso'}</Button>
                  <Button variant="secondary" onClick={handleBotonReiniciar} disabled={cargandoActivo !== null}>{cargandoActivo === 'Reset' ? '...' : 'Reset'}</Button>
                  <hr className="border-slate-200 my-1"/>
                  <Button variant="secondary" onClick={() => { setIsFocusMode(false); setInitialLabLoad(false); }}>Salir</Button>
                </motion.div>
              )}

              <div className={`flex flex-col h-full ${isFocusMode ? '' : 'gap-4'}`}>
                
                {!isFocusMode && (
                  <motion.div initial={{ opacity: 0, y: -10 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.4 }} className="flex justify-between items-center shrink-0">
                    <h2 className="text-xl font-bold text-nebula-text">Lab Principal</h2>
                    <div className="flex gap-3">
                      <button 
                        onClick={() => setShowComparison(true)} 
                        className="px-6 py-2.5 rounded-full text-sm font-semibold tracking-wide transition-all duration-300 ease-in-out shadow-sm bg-purple-100 hover:bg-purple-200 text-purple-800 border border-purple-200 hover:scale-105 active:scale-95 cursor-pointer"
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
                
                {error && (<div className="bg-red-100 border border-red-300 text-red-700 px-4 py-3 rounded-lg text-sm font-bold shadow-sm">Error: {error}</div>)}

                <motion.div variants={elevacion} initial="oculto" animate="visible" transition={{ ...fisicaSuave, delay: isFocusMode ? 0.1 : (initialLabLoad ? 2.0 : 0.1) }} className={`flex-1 overflow-hidden ${isFocusMode ? 'h-full shadow-2xl rounded-2xl' : 'min-h-[560px]'}`}>
                  <DatapathCanvas estado={estado} modo={config.modo} />
                </motion.div>

                {!isFocusMode && (
                  <motion.div variants={elevacion} initial="oculto" animate="visible" transition={{ ...fisicaSuave, delay: initialLabLoad ? 1.0 : 0.1 }} className="shrink-0 flex flex-col gap-4">
                    <PipelineView estado={estado} modo={config.modo} />
                    <TerminalLog cycle={estado?.ciclosReloj || 0} eventos={estado?.eventosCiclo || ["Esperando inicio de reloj..."]} />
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
          <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={{ duration: 0.3 }} className="absolute bottom-10 right-10 z-50">
            <Button onClick={handleTerminarCinematica} variant="secondary" className="bg-white/50 backdrop-blur-md border border-slate-200 shadow-xl">
              Saltar Animación
            </Button>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}

export default App;