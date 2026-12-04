import { useState } from 'react';

export default function StatePanel({ estado }) {
  const [activeTab, setActiveTab] = useState('registers');

  // Si 'estado' es nulo (aún no se carga), usamos diccionarios vacíos
  const registers = estado?.bancoRegistros || {};
  
  // La memoria viene como un arreglo de enteros, lo mapearemos a direcciones
  const memoryArray = estado?.memoriaDatos || [];

  return (
    <div className="flex flex-col h-full gap-4">
      <h4 className="text-xs font-bold text-nebula-purple uppercase tracking-widest border-b border-nebula-border pb-2 shrink-0">
        Estado Interno
      </h4>
      
      <div className="flex bg-nebula-bg p-1 rounded-lg border border-nebula-border shrink-0">
        <button 
          onClick={() => setActiveTab('registers')}
          className={`flex-1 text-xs font-bold py-1.5 rounded-md transition-colors cursor-pointer
            ${activeTab === 'registers' ? 'bg-nebula-surface text-nebula-primary shadow-sm' : 'text-nebula-text/60 hover:text-nebula-text'}`}
        >
          Registros
        </button>
        <button 
          onClick={() => setActiveTab('memory')}
          className={`flex-1 text-xs font-bold py-1.5 rounded-md transition-colors cursor-pointer
            ${activeTab === 'memory' ? 'bg-nebula-surface text-nebula-primary shadow-sm' : 'text-nebula-text/60 hover:text-nebula-text'}`}
        >
          Memoria
        </button>
      </div>

      <div className="flex-1 overflow-y-auto custom-scrollbar pr-2">
        {activeTab === 'registers' ? (
          <div className="grid grid-cols-2 gap-2">
            {/* Iteramos sobre el mapa real de registros del backend */}
            {Object.entries(registers).map(([reg, val]) => (
              <div key={reg} className="flex justify-between items-center bg-nebula-bg border border-nebula-border px-2 py-1.5 rounded text-xs font-mono">
                <span className="font-bold text-nebula-purple">{reg}</span>
                <span className={val !== 0 ? 'text-nebula-accent font-bold' : 'text-nebula-text/60'}>
                  {val}
                </span>
              </div>
            ))}
          </div>
        ) : (
          <div className="flex flex-col gap-2">
            {/* Convertimos el arreglo en direcciones múltiplos de 4 */}
            {memoryArray.map((val, index) => {
              const addr = index * 4;
              // Para no saturar la vista, solo mostramos las primeras 16 direcciones o las que tengan valores
              if (index > 15 && val === 0) return null; 
              
              return (
                <div key={addr} className="flex justify-between items-center bg-nebula-bg border border-nebula-border px-3 py-2 rounded text-xs font-mono">
                  <span className="font-bold text-nebula-purple">MEM[{addr}]</span>
                  <span className={val !== 0 ? 'text-nebula-accent font-bold' : 'text-nebula-text/60'}>
                    {val}
                  </span>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}