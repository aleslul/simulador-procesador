export default function Header({ ciclo = 0 }) {
  return (
    <header className="bg-nebula-surface border-b border-nebula-border h-16 flex items-center px-6 justify-between shrink-0 z-10 shadow-sm">
      <div className="flex items-center gap-3">
        <span className="text-2xl font-bold text-nebula-primary tracking-tight">MIPS LAB 3D</span>
        <span className="text-xs font-semibold text-nebula-purple px-2 py-1 bg-nebula-bg rounded-md border border-nebula-border">
          MIPS-32
        </span>
      </div>
      
      <div className="flex items-center gap-6 text-sm">
        <div className="flex items-center gap-2">
          <span className="text-nebula-text/70">Estado:</span>
          <span className="text-nebula-accent font-bold flex items-center gap-1.5">
            <span className="w-2 h-2 rounded-full bg-nebula-accent animate-pulse"></span>
            En línea
          </span>
        </div>
        <div className="flex items-center gap-2 bg-nebula-bg px-3 py-1.5 rounded-lg border border-nebula-border">
          <span className="text-nebula-text/70">Ciclo:</span>
          {/* Aquí inyectamos la variable que nos pasará App.jsx */}
          <span className="font-mono font-bold text-nebula-purple">{ciclo}</span>
        </div>
      </div>
    </header>
  );
}