import { useState, useEffect } from 'react';
import Button from '../common/Button';

export default function ControlPanel({ onEjecutarPaso, onEjecutarTodo, onReiniciar, cargandoActivo, config, onConfigChange }) {
  const isAnyLoading = cargandoActivo !== null;

  // ESTADO LOCAL: Permite escribir libremente sin que el input pierda el foco por recargar el backend
  const [localInput, setLocalInput] = useState({
    valA: config.valA,
    valB: config.valB,
    direccion: config.direccion
  });

  // Si cambia el modo desde afuera (ej. si reiniciamos), sincronizamos el estado local
  useEffect(() => {
    setLocalInput({
      valA: config.valA,
      valB: config.valB,
      direccion: config.direccion
    });
  }, [config.valA, config.valB, config.direccion]);

  // Manejador inmediato para los <select> y los checkbox
  const handleSelectChange = (e) => {
    const { name, value, type, checked } = e.target;
    const newValue = type === 'checkbox' ? checked : value;
    onConfigChange({ ...config, [name]: newValue });
  };

  // Manejadores para teclear rápido sin cortes
  const handleLocalInputChange = (e) => {
    setLocalInput({ ...localInput, [e.target.name]: e.target.value });
  };

  // Al salir de la cajita o dar Enter, se envía el dato final a Java
  const handleLocalInputBlur = (e) => {
    const { name, value } = e.target;
    const numValue = value === '' ? '' : Number(value);
    
    // Solo recarga si el valor realmente cambió
    if (numValue !== config[name]) {
      onConfigChange({ ...config, [name]: numValue });
    }
  };

  const handleLocalInputKeyDown = (e) => {
    if (e.key === 'Enter') {
      e.target.blur(); // Simula el click afuera para aplicar los cambios
    }
  };

  const isMemoryOp = config.operacion === 'LW' || config.operacion === 'SW';

  return (
    <div className="flex flex-col gap-6">
      <section className="flex flex-col gap-3">
        <h4 className="text-xs font-bold text-nebula-primary uppercase tracking-widest border-b border-nebula-border pb-2">
          Control de Ejecución
        </h4>
        <Button variant="accent" onClick={onEjecutarPaso} disabled={isAnyLoading}>
          {cargandoActivo === 'paso' ? ' Procesando...' : '⏭ Ejecutar Paso'}
        </Button>
        <Button variant="primary" onClick={onEjecutarTodo} disabled={isAnyLoading}>
          {cargandoActivo === 'todo' ? ' Procesando...' : '▶ Ejecutar Todo'}
        </Button>
        <Button variant="secondary" onClick={onReiniciar} disabled={isAnyLoading}>
          {cargandoActivo === 'reiniciar' ? ' Reiniciando...' : 'Reiniciar Estado'}
        </Button>
      </section>

      <section className="flex flex-col gap-4">
        <h4 className="text-xs font-bold text-nebula-primary uppercase tracking-widest border-b border-nebula-border pb-2">
          Código MIPS-32
        </h4>
        
        {/* Selector de tipo de entrada */}
        <div className="flex bg-nebula-bg p-1 rounded-lg border border-nebula-border">
          <button onClick={() => onConfigChange({...config, tipoEntrada: 'ejemplo'})} className={`flex-1 text-xs font-bold py-1.5 rounded-md transition-colors ${config.tipoEntrada === 'ejemplo' ? 'bg-nebula-surface text-nebula-primary shadow-sm' : 'text-nebula-text/60'}`}>Ejemplos</button>
          <button onClick={() => onConfigChange({...config, tipoEntrada: 'operacion'})} className={`flex-1 text-xs font-bold py-1.5 rounded-md transition-colors ${config.tipoEntrada === 'operacion' ? 'bg-nebula-surface text-nebula-primary shadow-sm' : 'text-nebula-text/60'}`}>Operación</button>
        </div>

        {/* Inputs dinámicos */}
        {config.tipoEntrada === 'ejemplo' ? (
          <select name="programa" value={config.programa} onChange={handleSelectChange} disabled={isAnyLoading} className="bg-nebula-bg border border-nebula-border rounded-lg px-3 py-2 text-sm outline-none focus:border-nebula-primary transition-all">
            <option value="BASICO_SIN_RIESGOS">1. Básico (Sin riesgos)</option>
            <option value="RIESGO_DATOS_RAW">2. Riesgo de Datos (RAW)</option>
            <option value="RIESGO_LOAD_USE">3. Riesgo Load-Use</option>
            <option value="RIESGO_CONTROL_BUCLE">4. Bucle (Control)</option>
          </select>
        ) : (
          <div className="flex flex-col gap-3 bg-nebula-bg p-3 rounded-lg border border-nebula-border transition-all">
            <label className="flex flex-col gap-1 text-[11px] font-bold text-nebula-text uppercase">
              Instrucción MIPS:
              <select name="operacion" value={config.operacion} onChange={handleSelectChange} disabled={isAnyLoading} className="bg-nebula-surface border border-nebula-border rounded-md px-2 py-1.5 outline-none focus:border-nebula-primary text-sm font-semibold text-nebula-purple">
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
              <label className="flex flex-col gap-1 text-[10px] font-bold text-nebula-text uppercase">
                {isMemoryOp ? 'Valor Inicial' : 'Valor A'}
                <input 
                  type="number" 
                  name="valA" 
                  value={localInput.valA} 
                  onChange={handleLocalInputChange} 
                  onBlur={handleLocalInputBlur}
                  onKeyDown={handleLocalInputKeyDown}
                  disabled={isAnyLoading} 
                  className="bg-nebula-surface border border-nebula-border rounded px-2 py-1 outline-none focus:border-nebula-primary font-mono text-sm text-nebula-text" 
                />
              </label>
              
              {isMemoryOp ? (
                <label className="flex flex-col gap-1 text-[10px] font-bold text-nebula-text uppercase">
                  Dirección (Múltiplo 4)
                  <input 
                    type="number" 
                    step="4" 
                    min="0" 
                    name="direccion" 
                    value={localInput.direccion} 
                    onChange={handleLocalInputChange} 
                    onBlur={handleLocalInputBlur}
                    onKeyDown={handleLocalInputKeyDown}
                    disabled={isAnyLoading} 
                    className="bg-nebula-surface border border-nebula-border rounded px-2 py-1 outline-none focus:border-nebula-primary font-mono text-sm text-nebula-text" 
                  />
                </label>
              ) : (
                <label className="flex flex-col gap-1 text-[10px] font-bold text-nebula-text uppercase">
                  Valor B {config.operacion === 'ADDI' ? '(Inmediato)' : ''}
                  <input 
                    type="number" 
                    name="valB" 
                    value={localInput.valB} 
                    onChange={handleLocalInputChange} 
                    onBlur={handleLocalInputBlur}
                    onKeyDown={handleLocalInputKeyDown}
                    disabled={isAnyLoading} 
                    className="bg-nebula-surface border border-nebula-border rounded px-2 py-1 outline-none focus:border-nebula-primary font-mono text-sm text-nebula-text" 
                  />
                </label>
              )}
            </div>
          </div>
        )}
      </section>

      <section className="flex flex-col gap-4">
        <h4 className="text-xs font-bold text-nebula-primary uppercase tracking-widest border-b border-nebula-border pb-2">
          Arquitectura
        </h4>
        <label className="flex flex-col gap-1 text-sm font-semibold text-nebula-text">
          Modo de Ejecución:
          <select name="modo" value={config.modo} onChange={handleSelectChange} disabled={isAnyLoading} className="bg-nebula-bg border border-nebula-border rounded-lg px-3 py-2 text-sm outline-none focus:border-nebula-primary transition-all">
            <option value="PIPELINE">Pipeline (5 Etapas)</option>
            <option value="SIN_PIPELINE">Secuencial</option>
          </select>
        </label>

        <div className="flex flex-col gap-2 bg-nebula-bg p-3 rounded-lg border border-nebula-border">
          <label className="flex items-center gap-3 text-sm font-medium text-nebula-text cursor-pointer hover:text-nebula-primary transition-colors">
            <input type="checkbox" name="forwarding" checked={config.forwarding} onChange={handleSelectChange} disabled={isAnyLoading} className="accent-nebula-primary w-4 h-4" />
            Forwarding Habilitado
          </label>
          <label className="flex items-center gap-3 text-sm font-medium text-nebula-text cursor-pointer hover:text-nebula-primary transition-colors">
            <input type="checkbox" name="deteccionRiesgos" checked={config.deteccionRiesgos} onChange={handleSelectChange} disabled={isAnyLoading} className="accent-nebula-primary w-4 h-4" />
            Detección de Riesgos
          </label>
        </div>
      </section>
    </div>
  );
}