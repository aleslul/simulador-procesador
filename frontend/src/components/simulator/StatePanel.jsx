import { useState } from 'react';

export default function StatePanel({ estado }) {
  const [activeTab, setActiveTab] = useState('registers');

  const registers = estado?.bancoRegistros || {};
  const memoryArray = estado?.memoriaDatos || [];
  const segmentedMemory = estado?.memoriaSegmentada || {};
  const iCache = estado?.cacheInstrucciones;
  const dCache = estado?.cacheDatos;
  const micro = estado?.microControl;
  const cp0 = estado?.cp0;
  const metricas = estado?.metricasDetalladas;
  const consola = Array.isArray(estado?.salidaConsola) ? estado.salidaConsola : [];

  return (
    <div className="flex flex-col h-full gap-4">
      <h4 className="text-xs font-bold text-nebula-purple uppercase tracking-widest border-b border-nebula-border pb-2 shrink-0">
        Estado Interno
      </h4>

      <div role="tablist" aria-label="Paneles de estado interno" className="flex bg-nebula-bg p-1 rounded-lg border border-nebula-border shrink-0">
        {[
          { id: 'registers', label: 'Registros' },
          { id: 'memory', label: 'Memoria' },
          { id: 'hardware', label: 'Caché / uROM' },
        ].map((tab) => (
          <button
            key={tab.id}
            type="button"
            role="tab"
            aria-selected={activeTab === tab.id}
            onClick={() => setActiveTab(tab.id)}
            className={`flex-1 text-[11px] font-bold py-1.5 rounded-md transition-colors cursor-pointer ${
              activeTab === tab.id
                ? 'bg-nebula-surface text-nebula-primary shadow-sm'
                : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      <div className="flex-1 overflow-y-auto custom-scrollbar pr-2">
        {activeTab === 'registers' && (
          <div className="flex flex-col gap-2">
            <div className="grid grid-cols-2 gap-2">
              <div className="flex justify-between items-center bg-indigo-50 border border-indigo-200 px-2 py-1.5 rounded text-xs font-mono">
                <span className="font-bold text-indigo-800">HI</span>
                <span className="font-bold text-indigo-900">{estado?.hi ?? 0}</span>
              </div>
              <div className="flex justify-between items-center bg-indigo-50 border border-indigo-200 px-2 py-1.5 rounded text-xs font-mono">
                <span className="font-bold text-indigo-800">LO</span>
                <span className="font-bold text-indigo-900">{estado?.lo ?? 0}</span>
              </div>
            </div>
            <div className="grid grid-cols-2 gap-2">
              {Object.entries(registers).map(([reg, val]) => (
                <div key={reg} className="flex justify-between items-center bg-nebula-bg border border-nebula-border px-2 py-1.5 rounded text-xs font-mono">
                  <span className="font-bold text-nebula-purple">{reg}</span>
                  <span className={val !== 0 ? 'text-teal-700 font-bold' : 'text-slate-600'}>
                    {val}
                  </span>
                </div>
              ))}
            </div>
          </div>
        )}

        {activeTab === 'memory' && (
          <div className="flex flex-col gap-2">
            {Object.entries(segmentedMemory).length > 0 && (
              <div className="mb-1 flex flex-col gap-1.5">
                <span className="text-[10px] font-bold uppercase tracking-wider text-indigo-700">
                  Segmentos (.data / pila)
                </span>
                {Object.entries(segmentedMemory).map(([hexAddr, val]) => (
                  <div key={hexAddr} className="flex justify-between items-center bg-indigo-50/70 border border-indigo-200 px-3 py-1.5 rounded text-xs font-mono">
                    <span className="font-bold text-indigo-800">{hexAddr}</span>
                    <span className="font-bold text-slate-800">{val}</span>
                  </div>
                ))}
              </div>
            )}
            {memoryArray.map((val, index) => {
              const addr = index * 4;
              if (index > 15 && val === 0) return null;
              return (
                <div key={addr} className="flex justify-between items-center bg-nebula-bg border border-nebula-border px-3 py-2 rounded text-xs font-mono">
                  <span className="font-bold text-nebula-purple">MEM[{addr}]</span>
                  <span className={val !== 0 ? 'text-teal-700 font-bold' : 'text-slate-600'}>
                    {val}
                  </span>
                </div>
              );
            })}
          </div>
        )}

        {activeTab === 'hardware' && (
          <div className="flex flex-col gap-3 text-xs">
            {/* Métricas de tiempo CPU */}
            {metricas && (
              <div className="bg-nebula-bg border border-nebula-border rounded-lg p-2.5 flex flex-col gap-1">
                <span className="text-[10px] font-bold uppercase tracking-wider text-nebula-primary">
                  Tiempo de CPU y Reloj
                </span>
                <div className="flex justify-between font-mono">
                  <span>Periodo / Frec:</span>
                  <span className="font-bold">{metricas.periodoRelojNs} ns ({metricas.frecuenciaMhz} MHz)</span>
                </div>
                <div className="flex justify-between font-mono">
                  <span>Tiempo CPU:</span>
                  <span className="font-bold text-emerald-700">{metricas.tiempoEjecucionNs} ns</span>
                </div>
              </div>
            )}

            {/* Caché I/D */}
            {[iCache, dCache].filter(Boolean).map((c) => (
              <div key={c.nombre} className="bg-nebula-bg border border-nebula-border rounded-lg p-2.5 flex flex-col gap-1">
                <div className="flex justify-between items-center">
                  <span className="text-[10px] font-bold uppercase tracking-wider text-amber-800">{c.nombre}</span>
                  <span className={`text-[10px] font-bold px-1.5 py-0.5 rounded ${c.habilitada ? 'bg-emerald-100 text-emerald-800' : 'bg-slate-200 text-slate-600'}`}>
                    {c.habilitada ? 'ACTIVA' : 'OFF'}
                  </span>
                </div>
                {c.habilitada && (
                  <div className="font-mono text-[11px] flex flex-col gap-0.5 text-slate-700">
                    <div>{c.tamanoBytes}B | Bloque {c.tamanoBloqueBytes}B | {c.asociatividad}-way | {c.politicaReemplazo}/{c.politicaEscritura}</div>
                    <div>Hits: <b>{c.aciertos}</b> / Misses: <b>{c.fallos}</b> ({c.tasaAciertosPorcentaje}%)</div>
                    <div>Stalls: <b>{c.ciclosStallTotales}</b> | Write-Backs: <b>{c.writeBacks}</b></div>
                  </div>
                )}
              </div>
            ))}

            {/* Unidad Microprogramada */}
            {micro && (
              <div className="bg-indigo-50 border border-indigo-200 rounded-lg p-2.5 flex flex-col gap-1">
                <span className="text-[10px] font-bold uppercase tracking-wider text-indigo-800">
                  ROM Microprogramada (uPC={micro.microPc})
                </span>
                <div className="font-mono text-[11px] text-indigo-950 font-bold">
                  {micro.etiquetaActual} ({micro.secuenciamiento})
                </div>
                <div className="font-mono text-[11px] text-slate-700">{micro.microInstruccionActual}</div>
                <div className="text-[10px] text-slate-600">Microinst. ejecutadas: {micro.microInstruccionesEjecutadas}</div>
              </div>
            )}

            {/* CP0 */}
            {cp0 && cp0.excCode > 0 && (
              <div className="bg-red-50 border border-red-200 rounded-lg p-2.5 font-mono text-[11px] text-red-900">
                <div className="font-bold">CP0 Excepción (Code={cp0.excCode})</div>
                <div>EPC: {cp0.epc} | BadVAddr: {cp0.badVAddr}</div>
              </div>
            )}

            {/* Consola SYSCALL */}
            {consola.length > 0 && (
              <div className="bg-slate-900 text-emerald-300 rounded-lg p-2.5 font-mono text-[11px]">
                <div className="text-[10px] uppercase text-slate-400 font-bold mb-1">Consola SYSCALL</div>
                {consola.map((linea, i) => (
                  <div key={i}>{linea}</div>
                ))}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
