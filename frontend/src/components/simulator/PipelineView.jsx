export default function PipelineView({ estado, modo }) {
  // --- VISTA SECUENCIAL ---
  if (modo === 'SIN_PIPELINE') {
    // Extraemos en qué etapa se quedó el backend según el texto del resumen
    const resumen = estado?.datapath?.resumen || 'Esperando inicio...';
    const etapaActiva = resumen.includes('IF') ? 'FETCH' :
                        resumen.includes('ID') ? 'DECODE' :
                        resumen.includes('EX') ? 'EXECUTE' :
                        resumen.includes('MEM') ? 'MEMORY' :
                        resumen.includes('WB') ? 'WRITE-BACK' : 'IDLE';

    return (
      <div className="w-full bg-nebula-surface/50 rounded-xl border border-nebula-border p-4 flex flex-col gap-3">
        <div className="flex justify-between items-center">
          <h3 className="text-xs font-bold text-nebula-primary uppercase tracking-widest bg-nebula-bg px-3 py-1.5 rounded-lg border border-nebula-border shadow-sm">
            Modo Secuencial Activo
          </h3>
        </div>
        <div className="flex gap-3 h-full min-h-[120px] items-center justify-center bg-nebula-surface border-2 border-nebula-purple/30 rounded-lg p-6 shadow-inner">
           <div className="flex flex-col items-center gap-2">
              <span className="text-sm font-bold text-nebula-text/50 uppercase">Instrucción en proceso</span>
              <span className="text-2xl font-black text-nebula-primary">{etapaActiva}</span>
           </div>
        </div>
      </div>
    );
  }

  // --- VISTA PIPELINE (Tu código original intacto) ---
  const stages = [
    { id: 'IF/ID', name: 'Decode', data: estado?.ifId },
    { id: 'ID/EX', name: 'Execute', data: estado?.idEx },
    { id: 'EX/MEM', name: 'Memory', data: estado?.exMem },
    { id: 'MEM/WB', name: 'Write Back', data: estado?.memWb }
  ];

  return (
    <div className="w-full bg-nebula-surface/50 rounded-xl border border-nebula-border p-4 relative flex flex-col gap-3">
      <div className="flex justify-between items-center">
        <h3 className="text-xs font-bold text-nebula-primary uppercase tracking-widest bg-nebula-bg px-3 py-1.5 rounded-lg border border-nebula-border shadow-sm">
          Registros del Pipeline
        </h3>
        <span className="text-xs font-semibold text-nebula-text/60">Instrucciones en tránsito</span>
      </div>

      <div className="flex gap-3 h-full min-h-[120px]">
        {stages.map((stage) => {
          const isBubble = !stage.data || stage.data.burbuja;
          const instructionText = stage.data?.instruccion || 'VACÍO';

          return (
            <div key={stage.id} className={`flex-1 flex flex-col rounded-lg border-2 p-3 transition-all duration-300 shadow-sm relative overflow-hidden ${isBubble ? 'bg-red-50/50 border-red-200/60 opacity-80' : 'bg-nebula-surface border-nebula-border hover:border-nebula-primary/50'}`}>
              <div className="flex justify-between items-center border-b border-nebula-border/50 pb-2 mb-2">
                <span className={`font-black text-lg ${isBubble ? 'text-red-400' : 'text-nebula-purple'}`}>{stage.id}</span>
                <span className="text-[10px] font-bold text-nebula-text/40 uppercase text-right leading-tight">{stage.name}</span>
              </div>
              <div className="flex-1 flex items-center justify-center">
                <span className={`font-mono text-sm font-bold text-center ${isBubble ? 'text-red-500/70' : 'text-nebula-text'}`}>
                  {isBubble ? 'STALL / VACÍO' : instructionText}
                </span>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}