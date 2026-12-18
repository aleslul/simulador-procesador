import { useState } from 'react';
import Button from '../common/Button';
import MipsEditor from './MipsEditor';

export default function ControlPanel({
  onEjecutarPaso,
  onPasoAtras,
  onEjecutarHastaCiclo,
  onConfigurarDepuracion,
  onEjecutarTodo,
  onReiniciar,
  reproduciendo,
  velocidadMs,
  onVelocidadChange,
  onAlternarAutoplay,
  cargandoActivo,
  erroresEnsamblado = [],
  config,
  onConfigChange,
}) {
  const isAnyLoading = cargandoActivo !== null;

  const [borradores, setBorradores] = useState({});
  const [cicloObjetivo, setCicloObjetivo] = useState('5');
  const [bpTexto, setBpTexto] = useState('');
  const [wpRegTexto, setWpRegTexto] = useState('');

  const valorCampo = (campo) => (borradores[campo] !== undefined ? borradores[campo] : config[campo]);

  const handleSelectChange = (e) => {
    const { name, value, type, checked } = e.target;
    const newValue = type === 'checkbox' ? checked : value;
    onConfigChange({ ...config, [name]: newValue });
  };

  const handleLocalInputChange = (e) => {
    setBorradores((prev) => ({ ...prev, [e.target.name]: e.target.value }));
  };

  const handleLocalInputBlur = (e) => {
    const { name, value } = e.target;
    const numValue = value === '' ? '' : Number(value);
    setBorradores((prev) => {
      const next = { ...prev };
      delete next[name];
      return next;
    });
    if (numValue !== config[name]) {
      onConfigChange({ ...config, [name]: numValue });
    }
  };

  const handleLocalInputKeyDown = (e) => {
    if (e.key === 'Enter') e.target.blur();
  };

  const aplicarDepuracion = () => {
    if (!onConfigurarDepuracion) return;
    const parseNums = (txt) =>
      txt
        .split(/[\s,]+/)
        .map((s) => s.trim())
        .filter(Boolean)
        .map((s) => Number(s))
        .filter((n) => Number.isInteger(n) && n >= 0);

    onConfigurarDepuracion({
      breakpointsPc: parseNums(bpTexto),
      watchpointsRegistro: parseNums(wpRegTexto),
      watchpointsMemoria: [],
    });
  };

  const isMemoryOp = config.operacion === 'LW' || config.operacion === 'SW';

  return (
    <div className="flex flex-col gap-5">
      {/* Control de Ejecución + Autoplay + Paso Atrás */}
      <section aria-label="Control de ejecución" className="flex flex-col gap-2.5">
        <h4 className="text-xs font-bold text-nebula-primary uppercase tracking-widest border-b border-nebula-border pb-2">
          Control de Ejecución
        </h4>
        <div className="grid grid-cols-2 gap-2">
          <Button variant="secondary" onClick={onPasoAtras} disabled={isAnyLoading || reproduciendo}>
            ⏮ Atrás
          </Button>
          <Button variant="accent" onClick={onEjecutarPaso} disabled={isAnyLoading || reproduciendo}>
            {cargandoActivo === 'paso' ? '...' : '⏭ Paso'}
          </Button>
        </div>

        {/* Autoplay (4.4) */}
        <div className="flex items-center gap-2">
          <Button
            variant={reproduciendo ? 'secondary' : 'primary'}
            onClick={onAlternarAutoplay}
            disabled={cargandoActivo === 'inicio' || cargandoActivo === 'todo'}
            className="flex-1"
          >
            {reproduciendo ? '⏸ Pausar' : '▶ Autoplay'}
          </Button>
          <select
            aria-label="Velocidad de reproducción"
            value={velocidadMs}
            onChange={(e) => onVelocidadChange && onVelocidadChange(Number(e.target.value))}
            className="bg-nebula-bg border border-nebula-border rounded-lg px-2 py-2 text-xs font-bold text-slate-700 outline-none focus-visible:ring-2 focus-visible:ring-nebula-primary"
          >
            <option value={1000}>0.5x</option>
            <option value={500}>1x</option>
            <option value={250}>2x</option>
            <option value={100}>5x</option>
          </select>
        </div>

        <Button variant="primary" onClick={() => onEjecutarTodo(10000)} disabled={isAnyLoading || reproduciendo}>
          {cargandoActivo === 'todo' ? 'Procesando...' : '⏩ Ejecutar Todo'}
        </Button>
        <Button variant="secondary" onClick={onReiniciar} disabled={isAnyLoading}>
          {cargandoActivo === 'reiniciar' ? 'Reiniciando...' : 'Reiniciar Estado'}
        </Button>

        {/* Depuración: Ir al ciclo N + Breakpoints/Watchpoints (4.3) */}
        <details className="bg-nebula-bg p-2.5 rounded-lg border border-nebula-border text-xs">
          <summary className="font-bold text-slate-700 cursor-pointer select-none">
            Depuración (Ciclo N / Breakpoints)
          </summary>
          <div className="mt-2.5 flex flex-col gap-2">
            <div className="flex gap-1.5">
              <input
                type="number"
                min="0"
                aria-label="Ciclo objetivo"
                value={cicloObjetivo}
                onChange={(e) => setCicloObjetivo(e.target.value)}
                className="w-20 bg-white border border-nebula-border rounded px-2 py-1 font-mono text-xs"
                placeholder="Ciclo"
              />
              <button
                type="button"
                onClick={() => onEjecutarHastaCiclo && onEjecutarHastaCiclo(Number(cicloObjetivo) || 0)}
                disabled={isAnyLoading}
                className="flex-1 bg-slate-800 hover:bg-slate-700 text-white font-bold rounded px-2 py-1 text-xs cursor-pointer"
              >
                Ir a ciclo N
              </button>
            </div>
            <label className="flex flex-col gap-1 text-[11px] font-semibold text-slate-700">
              Breakpoints PC (bytes, ej. 8, 12):
              <input
                type="text"
                value={bpTexto}
                onChange={(e) => setBpTexto(e.target.value)}
                className="bg-white border border-nebula-border rounded px-2 py-1 font-mono text-xs"
                placeholder="8, 12"
              />
            </label>
            <label className="flex flex-col gap-1 text-[11px] font-semibold text-slate-700">
              Watchpoint Reg (índice 1-31, ej. 8=$t0):
              <input
                type="text"
                value={wpRegTexto}
                onChange={(e) => setWpRegTexto(e.target.value)}
                className="bg-white border border-nebula-border rounded px-2 py-1 font-mono text-xs"
                placeholder="8, 9"
              />
            </label>
            <button
              type="button"
              onClick={aplicarDepuracion}
              className="bg-indigo-600 hover:bg-indigo-700 text-white font-bold rounded px-2 py-1 text-xs cursor-pointer"
            >
              Aplicar Break/Watchpoints
            </button>
          </div>
        </details>
      </section>

      {/* Entrada de código MIPS */}
      <section aria-label="Código MIPS-32" className="flex flex-col gap-3">
        <h4 className="text-xs font-bold text-nebula-primary uppercase tracking-widest border-b border-nebula-border pb-2">
          Código MIPS-32
        </h4>

        <div role="tablist" aria-label="Tipo de entrada de programa" className="flex bg-nebula-bg p-1 rounded-lg border border-nebula-border">
          {[
            { id: 'ejemplo', label: 'Ejemplos' },
            { id: 'operacion', label: 'Operación' },
            { id: 'editor', label: 'Editor' },
          ].map((tab) => (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={config.tipoEntrada === tab.id}
              onClick={() => onConfigChange({ ...config, tipoEntrada: tab.id }, tab.id === 'editor')}
              className={`flex-1 text-xs font-bold py-1.5 rounded-md transition-colors cursor-pointer ${
                config.tipoEntrada === tab.id
                  ? 'bg-nebula-surface text-nebula-primary shadow-sm'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        {config.tipoEntrada === 'ejemplo' && (
          <select
            aria-label="Programa de ejemplo"
            name="programa"
            value={config.programa}
            onChange={handleSelectChange}
            disabled={isAnyLoading}
            className="bg-nebula-bg border border-nebula-border rounded-lg px-3 py-2 text-sm outline-none focus-visible:ring-2 focus-visible:ring-nebula-primary"
          >
            <option value="BASICO_SIN_RIESGOS">1. Básico (Sin riesgos)</option>
            <option value="RIESGO_DATOS_RAW">2. Riesgo de Datos (RAW)</option>
            <option value="RIESGO_LOAD_USE">3. Riesgo Load-Use</option>
            <option value="LOAD_USE_REORDENADO">4. Load-Use Reordenado</option>
            <option value="RIESGO_CONTROL_BUCLE">5. Bucle (Control)</option>
            <option value="RIESGO_ESTRUCTURAL">6. Riesgo Estructural</option>
            <option value="FUNCION_PILA_FACTORIAL">7. Factorial Recursivo (Pila/SYSCALL)</option>
          </select>
        )}

        {config.tipoEntrada === 'operacion' && (
          <div className="flex flex-col gap-3 bg-nebula-bg p-3 rounded-lg border border-nebula-border">
            <label className="flex flex-col gap-1 text-[11px] font-bold text-slate-700 uppercase">
              Instrucción MIPS:
              <select
                name="operacion"
                value={config.operacion}
                onChange={handleSelectChange}
                disabled={isAnyLoading}
                className="bg-nebula-surface border border-nebula-border rounded-md px-2 py-1.5 outline-none focus-visible:ring-2 focus-visible:ring-nebula-primary text-sm font-semibold text-nebula-purple"
              >
                <option value="ADD">ADD (Suma)</option>
                <option value="SUB">SUB (Resta)</option>
                <option value="AND">AND (Y lógico)</option>
                <option value="OR">OR (O lógico)</option>
                <option value="SLT">SLT (Menor que)</option>
                <option value="ADDI">ADDI (Suma Inmediato)</option>
                <option value="BEQ">BEQ (Salto si igual)</option>
                <option value="BNE">BNE (Salto si diferente)</option>
                <option value="LW">LW (Cargar de Memoria)</option>
                <option value="SW">SW (Guardar en Memoria)</option>
              </select>
            </label>

            <div className="grid grid-cols-2 gap-2 mt-1">
              <label className="flex flex-col gap-1 text-[10px] font-bold text-slate-700 uppercase">
                {isMemoryOp ? 'Valor Inicial' : 'Valor A'}
                <input
                  type="number"
                  name="valA"
                  value={valorCampo('valA')}
                  onChange={handleLocalInputChange}
                  onBlur={handleLocalInputBlur}
                  onKeyDown={handleLocalInputKeyDown}
                  disabled={isAnyLoading}
                  className="bg-nebula-surface border border-nebula-border rounded px-2 py-1 outline-none font-mono text-sm"
                />
              </label>

              {isMemoryOp ? (
                <label className="flex flex-col gap-1 text-[10px] font-bold text-slate-700 uppercase">
                  Dirección (Múltiplo 4)
                  <input
                    type="number"
                    step="4"
                    min="0"
                    name="direccion"
                    value={valorCampo('direccion')}
                    onChange={handleLocalInputChange}
                    onBlur={handleLocalInputBlur}
                    onKeyDown={handleLocalInputKeyDown}
                    disabled={isAnyLoading}
                    className="bg-nebula-surface border border-nebula-border rounded px-2 py-1 outline-none font-mono text-sm"
                  />
                </label>
              ) : (
                <label className="flex flex-col gap-1 text-[10px] font-bold text-slate-700 uppercase">
                  Valor B {config.operacion === 'ADDI' ? '(Inmediato)' : ''}
                  <input
                    type="number"
                    name="valB"
                    value={valorCampo('valB')}
                    onChange={handleLocalInputChange}
                    onBlur={handleLocalInputBlur}
                    onKeyDown={handleLocalInputKeyDown}
                    disabled={isAnyLoading}
                    className="bg-nebula-surface border border-nebula-border rounded px-2 py-1 outline-none font-mono text-sm"
                  />
                </label>
              )}
            </div>
          </div>
        )}

        {config.tipoEntrada === 'editor' && (
          <MipsEditor
            valor={config.codigoPersonalizado}
            onChange={(nuevoCodigo) => onConfigChange({ ...config, codigoPersonalizado: nuevoCodigo }, true)}
            onCargar={() => onConfigChange({ ...config, tipoEntrada: 'editor' }, false)}
            errores={erroresEnsamblado}
            disabled={isAnyLoading}
          />
        )}
      </section>

      {/* Configuración de Arquitectura */}
      <section aria-label="Arquitectura del procesador" className="flex flex-col gap-3">
        <h4 className="text-xs font-bold text-nebula-primary uppercase tracking-widest border-b border-nebula-border pb-2">
          Arquitectura
        </h4>
        <label className="flex flex-col gap-1 text-xs font-bold text-slate-700">
          Modo de Ejecución:
          <select
            name="modo"
            value={config.modo}
            onChange={handleSelectChange}
            disabled={isAnyLoading}
            className="bg-nebula-bg border border-nebula-border rounded-lg px-2.5 py-2 text-sm outline-none focus-visible:ring-2 focus-visible:ring-nebula-primary"
          >
            <option value="PIPELINE">Pipeline (5 Etapas)</option>
            <option value="SIN_PIPELINE">Secuencial (5 ciclos/inst)</option>
            <option value="MULTICICLO">Multiciclo Real (3-5 ciclos)</option>
            <option value="MONOCICLO">Monociclo (1 ciclo largo)</option>
          </select>
        </label>

        <label className="flex flex-col gap-1 text-xs font-bold text-slate-700">
          Unidad de Control:
          <select
            name="tipoUnidadControl"
            value={config.tipoUnidadControl}
            onChange={handleSelectChange}
            disabled={isAnyLoading}
            className="bg-nebula-bg border border-nebula-border rounded-lg px-2.5 py-1.5 text-sm outline-none focus-visible:ring-2 focus-visible:ring-nebula-primary"
          >
            <option value="CABLEADA">Cableada (Hardwired)</option>
            <option value="MICROPROGRAMADA">Microprogramada (ROM)</option>
          </select>
        </label>

        <label className="flex flex-col gap-1 text-xs font-bold text-slate-700">
          Predictor de Saltos:
          <select
            name="prediccion"
            value={config.prediccion}
            onChange={handleSelectChange}
            disabled={isAnyLoading}
            className="bg-nebula-bg border border-nebula-border rounded-lg px-2.5 py-1.5 text-sm outline-none focus-visible:ring-2 focus-visible:ring-nebula-primary"
          >
            <option value="SIEMPRE_NO_TOMADO">Estático: No Tomado</option>
            <option value="SIEMPRE_TOMADO">Estático: Tomado</option>
            <option value="DINAMICA_1BIT">Dinámico 1 bit</option>
            <option value="DINAMICA_2BIT">Dinámico 2 bits</option>
            <option value="GSHARE">gshare (GHR XOR PC)</option>
            <option value="CORRELACIONADO">Correlacionado (m,2)</option>
            <option value="TORNEO">Torneo (Local vs gshare)</option>
          </select>
        </label>

        <div className="flex flex-col gap-1.5 bg-nebula-bg p-2.5 rounded-lg border border-nebula-border text-xs font-medium text-slate-800">
          {[
            { name: 'forwarding', label: 'Forwarding (EX/MEM/WB/MEM→MEM)' },
            { name: 'deteccionRiesgos', label: 'Detección de Riesgos (Stalls)' },
            { name: 'resolucionSaltoEnId', label: 'Resolución de Saltos en ID' },
            { name: 'delaySlot', label: 'Branch Delay Slot' },
            { name: 'btb', label: 'Branch Target Buffer (BTB en IF)' },
            { name: 'memoriaUnificada', label: 'Memoria Unificada (Von Neumann)' },
            { name: 'escrituraMediaCiclo', label: 'Escritura RF a Medio Ciclo' },
            { name: 'cacheHabilitada', label: 'Caché L1 (I-Cache + D-Cache)' },
          ].map((item) => (
            <label key={item.name} className="flex items-center gap-2.5 cursor-pointer hover:text-nebula-primary">
              <input
                type="checkbox"
                name={item.name}
                checked={Boolean(config[item.name])}
                onChange={handleSelectChange}
                disabled={isAnyLoading}
                className="accent-nebula-primary w-3.5 h-3.5"
              />
              <span>{item.label}</span>
            </label>
          ))}
        </div>
      </section>
    </div>
  );
}
