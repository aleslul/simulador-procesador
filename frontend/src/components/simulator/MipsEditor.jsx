import { useState, useMemo } from 'react';
import Button from '../common/Button';

const MNEMONICOS_MIPS = [
  'ADD', 'ADDU', 'SUB', 'SUBU', 'AND', 'OR', 'XOR', 'NOR', 'SLT', 'SLTU',
  'SLL', 'SRL', 'SRA', 'ADDI', 'ADDIU', 'SLTI', 'ANDI', 'ORI', 'XORI', 'LUI',
  'LW', 'LH', 'LHU', 'LB', 'LBU', 'SW', 'SH', 'SB',
  'BEQ', 'BNE', 'BLEZ', 'BGTZ', 'BLTZ', 'BGEZ', 'J', 'JAL', 'JR', 'JALR',
  'MULT', 'DIV', 'MFHI', 'MFLO', 'SYSCALL', 'NOP',
  'LI', 'MOVE', 'LA', 'BLT', 'BGT', 'BLE', 'BGE',
  '.text', '.data', '.word', '.space', '.asciiz', '.globl', '.DATO', '.REG',
];

const REGISTROS_MIPS = [
  '$zero', '$at', '$v0', '$v1', '$a0', '$a1', '$a2', '$a3',
  '$t0', '$t1', '$t2', '$t3', '$t4', '$t5', '$t6', '$t7', '$t8', '$t9',
  '$s0', '$s1', '$s2', '$s3', '$s4', '$s5', '$s6', '$s7',
  '$gp', '$sp', '$fp', '$ra',
];

const TODOS_SUGERENCIAS = [...MNEMONICOS_MIPS, ...REGISTROS_MIPS];

function resaltarLinea(linea) {
  const idxHash = linea.indexOf('#');
  const idxSemi = linea.indexOf(';');
  const idxSlash = linea.indexOf('//');
  const cortes = [idxHash, idxSemi, idxSlash].filter((i) => i >= 0);
  const corte = cortes.length > 0 ? Math.min(...cortes) : linea.length;

  const codigo = linea.slice(0, corte);
  const comentario = linea.slice(corte);

  const tokens = codigo.split(/(\s+|,|\(|\))/g);
  return (
    <>
      {tokens.map((tok, i) => {
        if (!tok) return null;
        if (/^\$[a-zA-Z0-9]+$/.test(tok)) {
          return <span key={i} className="text-purple-700 font-bold">{tok}</span>;
        }
        if (/^\.[a-zA-Z]+$/.test(tok)) {
          return <span key={i} className="text-amber-700 font-bold">{tok}</span>;
        }
        if (/^[A-Za-z_][A-Za-z0-9_]*:$/.test(tok)) {
          return <span key={i} className="text-emerald-700 font-bold">{tok}</span>;
        }
        if (MNEMONICOS_MIPS.includes(tok.toUpperCase())) {
          return <span key={i} className="text-blue-700 font-bold">{tok}</span>;
        }
        if (/^-?(0[xX][0-9a-fA-F]+|\d+)$/.test(tok)) {
          return <span key={i} className="text-teal-700">{tok}</span>;
        }
        return <span key={i} className="text-slate-800">{tok}</span>;
      })}
      {comentario && <span className="text-slate-500 italic">{comentario}</span>}
    </>
  );
}

/**
 * Editor de código ensamblador MIPS-32 con resaltado, errores por línea y autocompletado (4.5).
 */
export default function MipsEditor({ valor, onChange, onCargar, errores = [], disabled = false }) {
  const [cursorPos, setCursorPos] = useState(0);
  const [mostrarSugerencias, setMostrarSugerencias] = useState(false);

  const mapaErrores = useMemo(() => {
    const mapa = new Map();
    errores.forEach((e) => {
      if (e.linea > 0) {
        const prev = mapa.get(e.linea) || [];
        prev.push(e.mensaje);
        mapa.set(e.linea, prev);
      }
    });
    return mapa;
  }, [errores]);

  const lineas = useMemo(() => (valor || '').split('\n'), [valor]);

  const { prefijo, sugerencias } = useMemo(() => {
    const antes = (valor || '').slice(0, cursorPos);
    const match = antes.match(/([.$A-Za-z0-9_]+)$/);
    if (!match) return { prefijo: '', sugerencias: [] };
    const pref = match[1];
    if (pref.length < 1) return { prefijo: '', sugerencias: [] };
    const upper = pref.toUpperCase();
    const lista = TODOS_SUGERENCIAS.filter(
      (s) => s.toUpperCase().startsWith(upper) && s.toUpperCase() !== upper
    ).slice(0, 6);
    return { prefijo: pref, sugerencias: lista };
  }, [valor, cursorPos]);

  const aplicarSugerencia = (sug) => {
    const inicio = cursorPos - prefijo.length;
    const nuevoTexto = valor.slice(0, inicio) + sug + valor.slice(cursorPos);
    onChange(nuevoTexto);
    setCursorPos(inicio + sug.length);
    setMostrarSugerencias(false);
  };

  const handleKeyDown = (e) => {
    if (e.key === 'Tab' && mostrarSugerencias && sugerencias.length > 0) {
      e.preventDefault();
      aplicarSugerencia(sugerencias[0]);
    } else if (e.key === 'Escape') {
      setMostrarSugerencias(false);
    }
  };

  return (
    <div className="flex flex-col gap-2">
      <div className="relative rounded-lg border border-nebula-border bg-white overflow-hidden">
        <div className="flex max-h-56 overflow-auto font-mono text-xs leading-5">
          {/* Numeración y marcadores de error por línea */}
          <div
            aria-hidden="true"
            className="select-none bg-slate-100 border-r border-slate-200 px-2 py-2 text-right text-slate-500 shrink-0"
          >
            {lineas.map((_, idx) => {
              const num = idx + 1;
              const errs = mapaErrores.get(num);
              return (
                <div
                  key={num}
                  title={errs ? errs.join(' | ') : undefined}
                  className={errs ? 'text-red-700 font-bold bg-red-100 px-1 rounded' : 'px-1'}
                >
                  {num}
                </div>
              );
            })}
          </div>

          {/* Área editable */}
          <div className="relative flex-1 min-w-0">
            <textarea
              aria-label="Editor de código ensamblador MIPS-32"
              value={valor}
              onChange={(e) => {
                onChange(e.target.value);
                setCursorPos(e.target.selectionStart || 0);
                setMostrarSugerencias(true);
              }}
              onClick={(e) => setCursorPos(e.target.selectionStart || 0)}
              onKeyUp={(e) => setCursorPos(e.target.selectionStart || 0)}
              onKeyDown={handleKeyDown}
              spellCheck={false}
              disabled={disabled}
              rows={Math.max(8, Math.min(12, lineas.length))}
              className="w-full h-full p-2 font-mono text-xs leading-5 bg-white text-slate-900 outline-none resize-none focus-visible:ring-2 focus-visible:ring-nebula-primary"
              placeholder=".text&#10;LI $t0, 5&#10;ADDI $t1, $t0, 10"
            />
          </div>
        </div>

        {/* Autocompletado de mnemónicos/registros */}
        {mostrarSugerencias && sugerencias.length > 0 && (
          <div
            role="listbox"
            aria-label="Sugerencias de autocompletado MIPS"
            className="flex flex-wrap gap-1 border-t border-slate-200 bg-slate-50 px-2 py-1.5"
          >
            <span className="text-[10px] font-bold text-slate-500 mr-1 self-center">Tab:</span>
            {sugerencias.map((sug) => (
              <button
                key={sug}
                type="button"
                onClick={() => aplicarSugerencia(sug)}
                className="px-2 py-0.5 text-[11px] font-mono font-bold rounded bg-blue-50 text-blue-800 border border-blue-200 hover:bg-blue-100 cursor-pointer"
              >
                {sug}
              </button>
            ))}
          </div>
        )}

        {/* Vista previa con resaltado de sintaxis */}
        <details className="border-t border-slate-200 bg-slate-50/70">
          <summary className="px-2 py-1 text-[10px] font-bold uppercase tracking-wider text-slate-600 cursor-pointer">
            Vista resaltada ({lineas.length} líneas)
          </summary>
          <div className="p-2 font-mono text-[11px] leading-5 max-h-32 overflow-auto bg-white">
            {lineas.map((lin, idx) => {
              const num = idx + 1;
              const tieneError = mapaErrores.has(num);
              return (
                <div
                  key={num}
                  className={tieneError ? 'bg-red-50 border-l-2 border-red-600 pl-1.5' : 'pl-1.5'}
                >
                  <span className="text-slate-400 mr-2 select-none">{num}.</span>
                  {resaltarLinea(lin)}
                </div>
              );
            })}
          </div>
        </details>
      </div>

      {errores.length > 0 && (
        <div
          role="alert"
          className="rounded-lg border border-red-300 bg-red-50 p-2 text-xs text-red-800 flex flex-col gap-1"
        >
          <span className="font-bold">Errores de ensamblado ({errores.length}):</span>
          {errores.map((e, i) => (
            <div key={i} className="font-mono text-[11px]">
              {e.linea > 0 ? `Línea ${e.linea}: ` : ''}{e.mensaje}
            </div>
          ))}
        </div>
      )}

      <Button variant="primary" onClick={onCargar} disabled={disabled}>
        Ensamblar y Cargar
      </Button>
    </div>
  );
}
