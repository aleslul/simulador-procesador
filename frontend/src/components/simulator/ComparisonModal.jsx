import { useState, useEffect } from 'react';
import { simuladorAPI } from '../../services/api';
import Button from '../common/Button';
import { exportarCSV, exportarTablaPNG, exportarTablaPDF } from '../../utils/exportar';

function construirProgramaDesdeOperacion(config) {
  const a = config.valA === '' ? 0 : config.valA;
  const b = config.valB === '' ? 0 : config.valB;
  const dir = config.direccion === '' ? 0 : config.direccion;

  switch (config.operacion) {
    case 'SUB':
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nSUB $t2, $t0, $t1`;
    case 'AND':
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nAND $t2, $t0, $t1`;
    case 'OR':
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nOR $t2, $t0, $t1`;
    case 'SLT':
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nSLT $t2, $t0, $t1`;
    case 'ADDI':
      return `.REG $t0 ${a}\nADDI $t1, $t0, ${b}`;
    case 'BEQ':
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nBEQ $t0, $t1, FIN\nADDI $t2, $zero, 1\nFIN: ADDI $t2, $zero, 2`;
    case 'BNE':
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nBNE $t0, $t1, FIN\nADDI $t2, $zero, 1\nFIN: ADDI $t2, $zero, 2`;
    case 'LW':
      return `.DATO ${dir} ${a}\nLW $t0, ${dir}($zero)`;
    case 'SW':
      return `.REG $t0 ${a}\nSW $t0, ${dir}($zero)`;
    case 'ADD':
    default:
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nADD $t2, $t0, $t1`;
  }
}

const ESCENARIOS_AVANZADOS = [
  {
    id: 'monociclo',
    nombre: 'Monociclo (10 ns)',
    periodoRelojNs: 10.0,
    configuracion: { modo: 'MONOCICLO', forwardingHabilitado: false, deteccionRiesgosHabilitada: false },
  },
  {
    id: 'multiciclo',
    nombre: 'Multiciclo Cableado (2.5 ns)',
    periodoRelojNs: 2.5,
    configuracion: { modo: 'MULTICICLO', tipoUnidadControl: 'CABLEADA' },
  },
  {
    id: 'microprogramado',
    nombre: 'Multiciclo Microprogramado ROM (2.88 ns)',
    periodoRelojNs: 2.88,
    configuracion: { modo: 'MULTICICLO', tipoUnidadControl: 'MICROPROGRAMADA' },
  },
  {
    id: 'pipeline_fwd',
    nombre: 'Pipeline + Forwarding (2.0 ns)',
    periodoRelojNs: 2.0,
    configuracion: { modo: 'PIPELINE', forwardingHabilitado: true, deteccionRiesgosHabilitada: true },
  },
  {
    id: 'pipeline_gshare',
    nombre: 'Pipeline + BTB + gshare (2.0 ns)',
    periodoRelojNs: 2.0,
    configuracion: {
      modo: 'PIPELINE',
      forwardingHabilitado: true,
      deteccionRiesgosHabilitada: true,
      prediccionSaltos: 'GSHARE',
      btbHabilitada: true,
    },
  },
  {
    id: 'pipeline_cache',
    nombre: 'Pipeline + Caché L1 I/D (2.0 ns)',
    periodoRelojNs: 2.0,
    configuracion: {
      modo: 'PIPELINE',
      forwardingHabilitado: true,
      deteccionRiesgosHabilitada: true,
      cacheInstrucciones: {
        habilitada: true, tamanoBytes: 256, tamanoBloqueBytes: 16, asociatividad: 2,
        politicaReemplazo: 'LRU', politicaEscritura: 'WRITE_BACK', penalizacionFalloCiclos: 4,
      },
      cacheDatos: {
        habilitada: true, tamanoBytes: 256, tamanoBloqueBytes: 16, asociatividad: 2,
        politicaReemplazo: 'LRU', politicaEscritura: 'WRITE_BACK', penalizacionFalloCiclos: 4,
      },
    },
  },
];

export default function ComparisonModal({ config, onClose }) {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [modoAvanzado, setModoAvanzado] = useState(false);
  const [seleccionados, setSeleccionados] = useState(() =>
    ESCENARIOS_AVANZADOS.map((e) => e.id)
  );

  useEffect(() => {
    const onKey = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  useEffect(() => {
    const fetchComparativa = async () => {
      setLoading(true);
      setError(null);
      try {
        const baseFuente =
          config.tipoEntrada === 'ejemplo'
            ? { ejemplo: config.programa }
            : config.tipoEntrada === 'editor'
              ? { programa: config.codigoPersonalizado }
              : { programa: construirProgramaDesdeOperacion(config) };

        let resultados;
        if (modoAvanzado) {
          const escenarios = ESCENARIOS_AVANZADOS.filter((e) => seleccionados.includes(e.id)).map((e) => ({
            nombre: e.nombre,
            periodoRelojNs: e.periodoRelojNs,
            configuracion: {
              ...e.configuracion,
              escrituraMediaCiclo: config.escrituraMediaCiclo,
            },
          }));
          resultados = await simuladorAPI.compararPersonalizado({
            ...baseFuente,
            escenarios,
          });
        } else {
          resultados = await simuladorAPI.compararRendimiento({
            ...baseFuente,
            escrituraMediaCiclo: config.escrituraMediaCiclo,
            tipoUnidadControl: config.tipoUnidadControl,
          });
        }
        setData(resultados);
      } catch (err) {
        setError(err.message);
      } finally {
        setLoading(false);
      }
    };
    fetchComparativa();
  }, [config, modoAvanzado, seleccionados]);

  const toggleEscenario = (id) => {
    setSeleccionados((prev) => {
      if (prev.includes(id)) {
        return prev.length > 1 ? prev.filter((x) => x !== id) : prev;
      }
      return [...prev, id];
    });
  };

  const construirDatosExport = () => {
    const encabezados = [
      'Escenario', 'Ciclos', 'CPI', 'Periodo(ns)', 'Tiempo(ns)', 'Speedup', 'Burbujas', 'Flushes', 'Forwardings', 'Predictor(%)',
    ];
    const filas = (data || []).map((row) => [
      row.escenario,
      row.ciclosTotales,
      row.cpi.toFixed(2),
      row.periodoRelojNs != null ? row.periodoRelojNs.toFixed(2) : '-',
      row.tiempoEjecucionNs != null ? row.tiempoEjecucionNs.toFixed(1) : '-',
      row.speedupVsSinPipeline ? `${row.speedupVsSinPipeline.toFixed(2)}x` : '-',
      row.burbujas,
      row.flushes,
      row.forwardings,
      row.precisionPredictor > 0 ? `${row.precisionPredictor}%` : '-',
    ]);
    return { encabezados, filas };
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Análisis de Rendimiento"
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 backdrop-blur-sm p-6"
    >
      <div className="bg-nebula-surface w-full max-w-6xl rounded-2xl shadow-2xl border border-nebula-border overflow-hidden flex flex-col max-h-[90vh]">
        <div className="flex flex-wrap justify-between items-center gap-3 p-5 border-b border-nebula-border bg-nebula-bg/50">
          <div>
            <h2 className="text-xl font-bold text-nebula-primary">Análisis de Rendimiento</h2>
            <p className="text-xs font-semibold text-slate-600 mt-1">
              Comparativa de ciclos, CPI, tiempo de CPU y caché entre arquitecturas MIPS-32
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setModoAvanzado((v) => !v)}
              className="px-3 py-1.5 rounded-lg text-xs font-bold border border-indigo-300 bg-indigo-50 text-indigo-800 hover:bg-indigo-100 cursor-pointer"
            >
              {modoAvanzado ? 'Ver 6 Escenarios Clásicos' : 'Personalizar Escenarios (4.6)'}
            </button>
            {data && (
              <>
                <button
                  type="button"
                  onClick={() => {
                    const { encabezados, filas } = construirDatosExport();
                    exportarCSV(encabezados, filas, 'comparativa-mips.csv');
                  }}
                  className="px-2.5 py-1.5 rounded-lg text-xs font-bold bg-slate-100 hover:bg-slate-200 text-slate-800 border border-slate-300 cursor-pointer"
                >
                  CSV
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const { encabezados, filas } = construirDatosExport();
                    exportarTablaPNG('Comparativa de Rendimiento MIPS-32', encabezados, filas, 'comparativa-mips.png');
                  }}
                  className="px-2.5 py-1.5 rounded-lg text-xs font-bold bg-slate-100 hover:bg-slate-200 text-slate-800 border border-slate-300 cursor-pointer"
                >
                  PNG
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const { encabezados, filas } = construirDatosExport();
                    exportarTablaPDF('Comparativa de Rendimiento MIPS-32', encabezados, filas);
                  }}
                  className="px-2.5 py-1.5 rounded-lg text-xs font-bold bg-slate-100 hover:bg-slate-200 text-slate-800 border border-slate-300 cursor-pointer"
                >
                  PDF
                </button>
              </>
            )}
            <Button onClick={onClose} variant="secondary">Cerrar</Button>
          </div>
        </div>

        {modoAvanzado && (
          <div className="px-6 py-3 bg-slate-50 border-b border-nebula-border flex flex-wrap gap-3 text-xs">
            {ESCENARIOS_AVANZADOS.map((esc) => (
              <label key={esc.id} className="flex items-center gap-1.5 font-semibold text-slate-700 cursor-pointer">
                <input
                  type="checkbox"
                  checked={seleccionados.includes(esc.id)}
                  onChange={() => toggleEscenario(esc.id)}
                  className="accent-nebula-primary"
                />
                {esc.nombre}
              </label>
            ))}
          </div>
        )}

        <div className="p-6 overflow-auto custom-scrollbar flex-1">
          {loading ? (
            <div className="h-64 flex items-center justify-center text-nebula-purple font-bold animate-pulse">
              ⏳ Analizando escenarios arquitectónicos...
            </div>
          ) : error ? (
            <div role="alert" className="bg-red-50 text-red-700 p-4 rounded-lg font-bold border border-red-200">
              Error al analizar: {error}
            </div>
          ) : (
            <table className="w-full text-sm text-left">
              <thead className="text-xs text-nebula-primary uppercase bg-nebula-bg border-b border-nebula-border">
                <tr>
                  <th className="px-3 py-3 rounded-tl-lg">Escenario Evaluado</th>
                  <th className="px-3 py-3 text-center">Ciclos</th>
                  <th className="px-3 py-3 text-center">CPI</th>
                  <th className="px-3 py-3 text-center">Tiempo CPU</th>
                  <th className="px-3 py-3 text-center">Speedup</th>
                  <th className="px-3 py-3 text-center">Burbujas</th>
                  <th className="px-3 py-3 text-center">Flushes</th>
                  <th className="px-3 py-3 text-center">Fwd</th>
                  <th className="px-3 py-3 text-center rounded-tr-lg">Predictor / Caché</th>
                </tr>
              </thead>
              <tbody>
                {data.map((row, idx) => (
                  <tr key={idx} className="border-b border-nebula-border/50 hover:bg-nebula-bg/50 transition-colors">
                    <td className="px-3 py-3.5 font-bold text-slate-800">
                      <span className="flex items-center gap-2">
                        <span className={`w-2 h-2 rounded-full ${idx === 0 ? 'bg-slate-500' : 'bg-nebula-accent'}`}></span>
                        {row.escenario}
                      </span>
                    </td>
                    <td className="px-3 py-3.5 text-center font-mono font-bold">{row.ciclosTotales}</td>
                    <td className="px-3 py-3.5 text-center font-mono">{row.cpi.toFixed(2)}</td>
                    <td className="px-3 py-3.5 text-center font-mono font-bold text-emerald-700">
                      {row.tiempoEjecucionNs != null ? `${row.tiempoEjecucionNs.toFixed(1)} ns` : '-'}
                    </td>
                    <td className="px-3 py-3.5 text-center font-mono font-bold text-nebula-purple">
                      {row.speedupVsSinPipeline ? `${row.speedupVsSinPipeline.toFixed(2)}x` : '-'}
                    </td>
                    <td className="px-3 py-3.5 text-center font-mono">
                      <span className={row.burbujas > 0 ? 'text-red-700 font-bold' : 'text-slate-500'}>{row.burbujas}</span>
                    </td>
                    <td className="px-3 py-3.5 text-center font-mono">
                      <span className={row.flushes > 0 ? 'text-red-700 font-bold' : 'text-slate-500'}>{row.flushes}</span>
                    </td>
                    <td className="px-3 py-3.5 text-center font-mono">
                      <span className={row.forwardings > 0 ? 'text-cyan-700 font-bold' : 'text-slate-500'}>{row.forwardings}</span>
                    </td>
                    <td className="px-3 py-3.5 text-center font-mono text-xs">
                      {row.precisionPredictor > 0 ? `${row.precisionPredictor}%` : '-'}
                      {row.tasaAciertosDCache != null && (
                        <div className="text-[10px] text-amber-800 font-bold">
                          I:{row.tasaAciertosICache}% D:{row.tasaAciertosDCache}%
                        </div>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      </div>
    </div>
  );
}
