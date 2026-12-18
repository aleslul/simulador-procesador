import { useEffect } from 'react';
import Button from '../common/Button';
import { exportarCSV, exportarTablaPNG, exportarTablaPDF } from '../../utils/exportar';

export default function SpaceTimeModal({ estado, onClose, embedded = false }) {
  const rawData = Array.isArray(estado?.diagramaEspacioTiempo) ? estado.diagramaEspacioTiempo : [];
  const hasData = rawData.length > 0;

  useEffect(() => {
    if (embedded || !onClose) return undefined;
    const onKey = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [embedded, onClose]);

  let maxCiclos = 10;
  if (hasData) {
    rawData.forEach((row) => {
      if (Array.isArray(row.ciclos) && row.ciclos.length > maxCiclos) {
        maxCiclos = row.ciclos.length;
      }
    });
  }

  const columnas = Array.from({ length: maxCiclos }, (_, i) => i + 1);

  const construirDatosExport = () => {
    const encabezados = ['Instrucción', ...columnas.map((c) => `C${c}`)];
    const filas = rawData.map((row, idx) => {
      const ciclosArray = Array.isArray(row.ciclos) ? row.ciclos : [];
      return [
        row.inst || `Inst. ${idx + 1}`,
        ...columnas.map((_, colIdx) => ciclosArray[colIdx] || ''),
      ];
    });
    return { encabezados, filas };
  };

  const handleExportCSV = () => {
    const { encabezados, filas } = construirDatosExport();
    exportarCSV(encabezados, filas, 'diagrama-espacio-tiempo.csv');
  };

  const handleExportPNG = () => {
    const { encabezados, filas } = construirDatosExport();
    exportarTablaPNG('Diagrama Espacio-Tiempo MIPS-32', encabezados, filas, 'diagrama-espacio-tiempo.png');
  };

  const handleExportPDF = () => {
    const { encabezados, filas } = construirDatosExport();
    exportarTablaPDF('Diagrama Espacio-Tiempo MIPS-32', encabezados, filas);
  };

  const getBadgeClass = (stage) => {
    if (!stage) return 'bg-transparent border-transparent';
    const s = String(stage).toUpperCase().trim();
    switch (s) {
      case 'IF': return 'bg-[#2c528c] text-white border-[#1f3d6b]';
      case 'ID': return 'bg-[#5c3d7a] text-white border-[#472e5f]';
      case 'EX': return 'bg-[#146e5f] text-white border-[#0e5247]';
      case 'MEM': return 'bg-[#8f4e1b] text-white border-[#6e3b14]';
      case 'WB': return 'bg-[#334b68] text-white border-[#25374d]';
      case 'STALL': return 'bg-[#c53030] text-white border-[#9b2c2c]';
      case 'FLUSH': return 'bg-[#be185d] text-white border-[#9d174d]';
      case 'CACHE': return 'bg-[#b45309] text-white border-[#92400e]';
      case 'UROM': return 'bg-[#4338ca] text-white border-[#3730a3]';
      case 'SC': return 'bg-[#0f766e] text-white border-[#115e59]';
      default: return 'bg-transparent border-transparent text-slate-700';
    }
  };

  const barraExportacion = hasData && (
    <div className="flex flex-wrap justify-end gap-2 mb-2">
      <button
        type="button"
        onClick={handleExportCSV}
        className="px-2.5 py-1 text-xs font-bold rounded bg-slate-100 hover:bg-slate-200 text-slate-800 border border-slate-300 cursor-pointer"
      >
        Exportar CSV
      </button>
      <button
        type="button"
        onClick={handleExportPNG}
        className="px-2.5 py-1 text-xs font-bold rounded bg-slate-100 hover:bg-slate-200 text-slate-800 border border-slate-300 cursor-pointer"
      >
        Exportar PNG
      </button>
      <button
        type="button"
        onClick={handleExportPDF}
        className="px-2.5 py-1 text-xs font-bold rounded bg-slate-100 hover:bg-slate-200 text-slate-800 border border-slate-300 cursor-pointer"
      >
        Exportar PDF
      </button>
    </div>
  );

  const contenidoTabla = (
    <div className="p-4 overflow-auto custom-scrollbar bg-white rounded-xl border border-nebula-border max-h-[340px]">
      {barraExportacion}
      {!hasData ? (
        <div className="flex flex-col items-center justify-center min-h-[180px] w-full bg-slate-50 rounded-xl border-2 border-dashed border-slate-300 p-4">
          <h3 className="text-base font-bold text-nebula-primary mb-1">Sin datos de ejecución</h3>
          <p className="text-xs text-slate-600 text-center max-w-md">
            Usa los botones &quot;Paso&quot;, &quot;Autoplay&quot; o &quot;Ejecutar Todo&quot; en el simulador para poblar este diagrama.
          </p>
        </div>
      ) : (
        <table className="w-full text-sm text-center border-collapse">
          <thead>
            <tr>
              <th className="px-4 py-2.5 text-left font-bold text-slate-800 border-b-2 border-slate-200 min-w-[200px] sticky left-0 bg-white z-20">
                Instrucción
              </th>
              {columnas.map((c) => (
                <th key={c} className="px-2 py-2.5 font-black text-slate-800 border-b-2 border-slate-200 min-w-[42px]">
                  {c}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rawData.map((row, rowIndex) => {
              const instruccionTexto = row.inst || `Inst. ${rowIndex + 1}`;
              const ciclosArray = Array.isArray(row.ciclos) ? row.ciclos : [];

              return (
                <tr key={rowIndex} className="border-b border-slate-100 hover:bg-slate-50 transition-colors">
                  <td className="px-4 py-2.5 text-left font-mono font-bold text-slate-700 whitespace-nowrap sticky left-0 bg-white z-10">
                    {instruccionTexto}
                  </td>
                  {columnas.map((_, colIndex) => {
                    const stage = ciclosArray[colIndex];
                    const hasStage = stage && String(stage).trim() !== '';

                    return (
                      <td key={colIndex} className="p-1">
                        {hasStage ? (
                          <div className={`w-full py-1.5 font-bold text-[11px] rounded flex items-center justify-center border shadow-sm tracking-wide ${getBadgeClass(stage)}`}>
                            {stage}
                          </div>
                        ) : (
                          <div className="w-full h-full min-h-[28px]"></div>
                        )}
                      </td>
                    );
                  })}
                </tr>
              );
            })}
          </tbody>
        </table>
      )}
    </div>
  );

  if (embedded) {
    return contenidoTabla;
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Diagrama Espacio-Tiempo"
      className="fixed inset-0 z-[60] flex items-center justify-center bg-slate-900/70 backdrop-blur-md p-6"
    >
      <div className="bg-nebula-surface w-full max-w-5xl rounded-2xl shadow-2xl border border-nebula-border overflow-hidden flex flex-col min-h-[50vh] max-h-[90vh]">
        <div className="flex justify-between items-center p-5 border-b border-nebula-border bg-nebula-bg/50 shrink-0">
          <div>
            <h2 className="text-xl font-bold text-nebula-primary">Diagrama Espacio-Tiempo</h2>
            <p className="text-xs font-semibold text-slate-600 mt-1">
              Visualización de la ejecución del pipeline
            </p>
          </div>
          <Button onClick={onClose} variant="secondary">Cerrar</Button>
        </div>
        <div className="p-6 overflow-auto custom-scrollbar bg-white flex-1">
          {contenidoTabla}
        </div>
      </div>
    </div>
  );
}
