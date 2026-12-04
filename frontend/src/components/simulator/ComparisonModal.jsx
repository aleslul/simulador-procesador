import { useState, useEffect } from 'react';
import { simuladorAPI } from '../../services/api';
import Button from '../common/Button';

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
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nBEQ $t0, $t1, 1\nADDI $t2, $zero, 1\nADDI $t2, $zero, 2`;
    case 'BNE':
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nBNE $t0, $t1, 1\nADDI $t2, $zero, 1\nADDI $t2, $zero, 2`;
    case 'LW':
      return `.DATO ${dir} ${a}\nLW $t0, ${dir}($zero)`;
    case 'SW':
      return `.REG $t0 ${a}\nSW $t0, ${dir}($zero)`;
    case 'ADD':
    default:
      return `.REG $t0 ${a}\n.REG $t1 ${b}\nADD $t2, $t0, $t1`;
  }
}

export default function ComparisonModal({ config, onClose }) {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    const fetchComparativa = async () => {
      setLoading(true);
      setError(null);
      try {
        const payload =
          config.tipoEntrada === 'ejemplo'
            ? { ejemplo: config.programa }
            : {
                operacion: config.operacion,
                a: config.valA === '' ? 0 : config.valA,
                b: config.valB === '' ? 0 : config.valB,
                direccion: config.direccion === '' ? 0 : config.direccion,
                programa: construirProgramaDesdeOperacion(config),
              };

        const resultados = await simuladorAPI.compararRendimiento(payload);
        setData(resultados);
      } catch (err) {
        setError(err.message);
      } finally {
        setLoading(false);
      }
    };
    fetchComparativa();
  }, [config]);

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 backdrop-blur-sm p-6 animate-in fade-in duration-300">
      <div className="bg-nebula-surface w-full max-w-6xl rounded-2xl shadow-2xl border border-nebula-border overflow-hidden flex flex-col max-h-[90vh]">
        <div className="flex justify-between items-center p-5 border-b border-nebula-border bg-nebula-bg/50">
          <div>
            <h2 className="text-xl font-bold text-nebula-primary">Análisis de Rendimiento</h2>
            <p className="text-xs font-semibold text-nebula-text/70 mt-1">
              Comparativa de métricas en diferentes arquitecturas MIPS-32
            </p>
          </div>
          <Button onClick={onClose} variant="secondary"> Cerrar</Button>
        </div>

        <div className="p-6 overflow-auto custom-scrollbar flex-1">
          {loading ? (
            <div className="h-64 flex items-center justify-center text-nebula-purple font-bold animate-pulse">
              ⏳ Analizando escenarios arquitectónicos...
            </div>
          ) : error ? (
            <div className="bg-red-50 text-red-500 p-4 rounded-lg font-bold border border-red-200">
              Error al analizar: {error}
            </div>
          ) : (
            <table className="w-full text-sm text-left">
              <thead className="text-xs text-nebula-primary uppercase bg-nebula-bg border-b border-nebula-border">
                <tr>
                  <th className="px-4 py-3 rounded-tl-lg">Escenario Evaluado</th>
                  <th className="px-4 py-3 text-center">Ciclos</th>
                  <th className="px-4 py-3 text-center">CPI</th>
                  <th className="px-4 py-3 text-center">Speedup</th>
                  <th className="px-4 py-3 text-center">Burbujas (Stalls)</th>
                  <th className="px-4 py-3 text-center">Flushes</th>
                  <th className="px-4 py-3 text-center">Forwardings</th>
                  <th className="px-4 py-3 text-center rounded-tr-lg">Precisión Predictor</th>
                </tr>
              </thead>
              <tbody>
                {data.map((row, idx) => (
                  <tr key={idx} className="border-b border-nebula-border/50 hover:bg-nebula-bg/50 transition-colors">
                    <td className="px-4 py-4 font-bold text-nebula-text">
                      <span className="flex items-center gap-2">
                        {idx === 0 && <span className="w-2 h-2 rounded-full bg-slate-400"></span>}
                        {idx > 0 && <span className="w-2 h-2 rounded-full bg-nebula-accent"></span>}
                        {row.escenario}
                      </span>
                    </td>
                    <td className="px-4 py-4 text-center font-mono font-bold">{row.ciclosTotales}</td>
                    <td className="px-4 py-4 text-center font-mono">{row.cpi.toFixed(2)}</td>
                    <td className="px-4 py-4 text-center font-mono font-bold text-nebula-purple">
                      {row.speedupVsSinPipeline ? `${row.speedupVsSinPipeline.toFixed(2)}x` : '-'}
                    </td>
                    <td className="px-4 py-4 text-center font-mono">
                      <span className={row.burbujas > 0 ? 'text-red-400 font-bold' : 'text-slate-400'}>{row.burbujas}</span>
                    </td>
                    <td className="px-4 py-4 text-center font-mono">
                      <span className={row.flushes > 0 ? 'text-red-400 font-bold' : 'text-slate-400'}>{row.flushes}</span>
                    </td>
                    <td className="px-4 py-4 text-center font-mono">
                      <span className={row.forwardings > 0 ? 'text-cyan-500 font-bold' : 'text-slate-400'}>{row.forwardings}</span>
                    </td>
                    <td className="px-4 py-4 text-center font-mono">
                      {row.precisionPredictor > 0 ? `${row.precisionPredictor}%` : '-'}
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