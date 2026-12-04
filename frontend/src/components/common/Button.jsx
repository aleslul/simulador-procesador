export default function Button({ children, onClick, variant = 'primary', disabled = false }) {
  // Clases base súper limpias
  const baseStyles = "px-6 py-2.5 rounded-full text-sm font-semibold tracking-wide transition-all duration-300 ease-in-out shadow-sm";
  
  // Usamos los modificadores nativos de Tailwind para disabled (disabled:opacity-60, etc)
  const stateStyles = "cursor-pointer hover:scale-105 active:scale-95 disabled:opacity-60 disabled:cursor-not-allowed disabled:hover:scale-100 disabled:active:scale-100";

  // Diccionario de variantes
  const variants = {
    primary: "bg-nebula-primary text-nebula-surface hover:shadow-md hover:bg-nebula-primary/90",
    secondary: "bg-nebula-purple/20 text-nebula-purple hover:bg-nebula-purple/30",
    accent: "bg-nebula-accent/40 text-nebula-text hover:bg-nebula-accent/60"
  };

  return (
    <button 
      onClick={onClick} 
      disabled={disabled}
      className={`${baseStyles} ${stateStyles} ${variants[variant]}`}
    >
      {children}
    </button>
  );
}