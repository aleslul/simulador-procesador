import Button from '../common/Button';

export default function SpaceTimeModal({ estado, onClose, embedded = false }) {
  const rawData = Array.isArray(estado?.diagramaEspacioTiempo) ? estado.diagramaEspacioTiempo : [];
  const hasData = rawData.length > 0;

  let maxCiclos = 10;
  if (hasData) {
    rawData.forEach(row => {
       if (Array.isArray(row.ciclos) && row.ciclos.length > maxCiclos) {
         maxCiclos = row.ciclos.length;
       }
    });
  }

  const columnas = Array.from({ length: maxCiclos }, (_, i) => i + 1);

  const getBadgeClass = (stage) => {
    if (!stage) return 'bg-transparent border-transparent';
    const s = String(stage).toUpperCase().trim();
    switch (s) {
      case 'IF': return 'bg-[#365f9c] text-white border-[#2b4c7d]'; 
      case 'ID': return 'bg-[#6a4c8a] text-white border-[#553d6e]';
      case 'EX': return 'bg-[#1a7f6f] text-white border-[#156659]';
      case 'MEM': return 'bg-[#9c5a24] text-white border-[#7d481d]';
      case 'WB': return 'bg-[#3b5372] text-white border-[#2f425b]';
      case 'STALL': return 'bg-[#d64550] text-white border-[#ab3740]';
      case 'FLUSH': return 'bg-pink-500 text-white border-pink-700';
      default: return 'bg-transparent border-transparent text-slate-500';
    }
  };

  const contenidoTabla = (
    <div className="p-4 overflow-auto custom-scrollbar bg-white rounded-xl border border-nebula-border max-h-[340px]">
      {!hasData ? (
        <div className="flex flex-col items-center justify-center min-h-[180px] w-full bg-slate-50 rounded-xl border-2 border-dashed border-slate-200 p-4">
          <h3 className="text-base font-bold text-nebula-primary mb-1">Sin datos de ejecución</h3>
          <p className="text-xs text-slate-500 text-center max-w-md">
            Usa los botones "Ejecutar Paso" o "Ejecutar Todo" en el simulador para poblar este diagrama.
          </p>
        </div>
      ) : (
        <table className="w-full text-sm text-center border-collapse">
          <thead>
            <tr>
              <th className="px-4 py-2.5 text-left font-bold text-slate-700 border-b-2 border-slate-200 min-w-[200px] sticky left-0 bg-white z-20">
                Instrucción
              </th>
              {columnas.map(c => (
                <th key={c} className="px-2 py-2.5 font-black text-slate-700 border-b-2 border-slate-200 min-w-[40px]">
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
                  <td className="px-4 py-2.5 text-left font-mono font-bold text-slate-600 whitespace-nowrap sticky left-0 bg-white z-10">
                    {instruccionTexto}
                  </td>
                  {columnas.map((_, colIndex) => {
                    const stage = ciclosArray[colIndex];
                    const hasStage = stage && String(stage).trim() !== "";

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
    <div className="fixed inset-0 z-[60] flex items-center justify-center bg-slate-900/70 backdrop-blur-md p-6">
      <div className="bg-nebula-surface w-full max-w-5xl rounded-2xl shadow-2xl border border-nebula-border overflow-hidden flex flex-col min-h-[50vh] max-h-[90vh]">
        <div className="flex justify-between items-center p-5 border-b border-nebula-border bg-nebula-bg/50 shrink-0">
          <div>
            <h2 className="text-xl font-bold text-nebula-primary">Diagrama Espacio-Tiempo</h2>
            <p className="text-xs font-semibold text-nebula-text/70 mt-1">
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