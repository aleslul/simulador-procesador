import Header from './Header';

export default function Layout({ children, controlPanel, statePanel, cicloActual, isFocusMode }) {
  
  // Si estamos en Modo Enfoque, ocultamos todo y dejamos solo el lienzo central
  if (isFocusMode) {
    return (
      <div className="h-screen w-screen bg-nebula-bg flex flex-col overflow-hidden relative">
        <main className="flex-1 overflow-hidden p-4">
          {children}
        </main>
      </div>
    );
  }

  // Layout Normal
  return (
    <div className="h-screen w-screen bg-nebula-bg flex flex-col overflow-hidden">
      <Header ciclo={cicloActual} />
      <div className="flex flex-1 overflow-hidden">
        <aside className="w-72 bg-nebula-surface border-r border-nebula-border p-5 flex flex-col overflow-y-auto custom-scrollbar">
          {controlPanel}
        </aside>
        <main className="flex-1 p-6 overflow-auto">
          {children}
        </main>
        <aside className="w-80 bg-nebula-surface border-l border-nebula-border p-5 flex flex-col overflow-hidden">
          {statePanel}
        </aside>
      </div>
    </div>
  );
}