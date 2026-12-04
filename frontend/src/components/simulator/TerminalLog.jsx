import { useState, useEffect, useRef } from 'react';

export default function TerminalLog({ cycle, eventos }) {
  // Estado local para acumular todo el historial de la simulación
  const [historial, setHistorial] = useState([]);
  const scrollRef = useRef(null);

  useEffect(() => {
    setHistorial(prev => {
      // Si el ciclo es 0 (se reinició o recién entró), limpiamos el historial
      if (cycle === 0) {
        return [{ ciclo: 0, eventos: ["Esperando inicio de reloj..."] }];
      }
      
      // Evitamos duplicar la entrada si React re-renderiza el mismo ciclo
      const prevCiclos = prev.map(p => p.ciclo);
      if (prevCiclos.includes(cycle)) {
         return prev.map(p => p.ciclo === cycle ? { ciclo: cycle, eventos } : p);
      }
      
      // Añadimos el nuevo ciclo al historial existente
      return [...prev, { ciclo: cycle, eventos }];
    });
  }, [cycle, eventos]);

  // Auto-scroll hacia abajo cada vez que el historial crezca
  useEffect(() => {
    if (scrollRef.current) {
      scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
    }
  }, [historial]);

  // Asignamos colores según la importancia del evento arquitectónico
  const getColorClase = (texto) => {
    const t = texto.toUpperCase();
    if (t.includes('RIESGO') || t.includes('STALL') || t.includes('FLUSH') || t.includes('FALLO')) {
      return 'text-red-400 font-bold';
    }
    if (t.includes('FORWARDING')) {
      return 'text-cyan-400 font-bold';
    }
    if (t.includes('PREDICCIÓN CORRECTA')) {
      return 'text-emerald-300 font-semibold';
    }
    return 'text-green-400'; // Ejecución normal
  };

  return (
    // Aumentamos la altura de h-36 a h-72 (el doble) para ver más historial a la vez
    <div className="bg-slate-900 rounded-xl p-4 h-72 border-t-4 border-nebula-primary shadow-lg flex flex-col">
      
      <div className="flex justify-between items-center border-b border-slate-700 pb-2 mb-2 shrink-0">
        <span className="text-[11px] font-bold text-slate-400 uppercase tracking-widest">
          Auditoría Global de Eventos
        </span>
        <span className="text-[10px] font-mono text-slate-500 bg-slate-800 px-2 py-1 rounded">
          Historial Completo
        </span>
      </div>
      
      <div ref={scrollRef} className="flex-1 overflow-y-auto custom-scrollbar flex flex-col gap-4 pr-2 scroll-smooth">
        {historial.map((bloque, i) => (
          <div key={i} className="flex flex-col gap-1.5">
            <span className="text-[10px] font-bold text-slate-500 border-b border-slate-800/50 inline-block w-full pb-1">
              --- CICLO {bloque.ciclo} ---
            </span>
            {bloque.eventos.map((evento, idx) => (
              <div key={idx} className="font-mono text-xs flex items-start leading-relaxed">
                <span className="text-slate-600 mr-2 shrink-0">{'>'}</span>
                <span className={getColorClase(evento)}>
                  {evento}
                </span>
              </div>
            ))}
          </div>
        ))}
      </div>
      
    </div>
  );
}