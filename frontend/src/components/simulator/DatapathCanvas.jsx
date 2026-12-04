// ==========================================
// CONFIGURACIÓN DE ANIMACIÓN 
// ==========================================
const TIEMPO_VIAJE = 1.2; // Segundos que tarda la bolita en llegar
const TIEMPO_PAUSA = 0.4; // Segundos que espera antes del siguiente pulso

const TOTAL_TIEMPO = TIEMPO_VIAJE + TIEMPO_PAUSA;
const RATIO = (TIEMPO_VIAJE / TOTAL_TIEMPO).toFixed(3);
const INICIO_FADEOUT = ((TIEMPO_VIAJE - 0.1) / TOTAL_TIEMPO).toFixed(3); 
// ==========================================

const colorActiveData = "#74E06A"; 
const colorActiveCtrl = "#608AE6"; 
const colorForwarding = "#22D3EE"; 
const colorRisk = "#F87171";       
const colorInactive = "#CBD5E1"; 

const getTheme = (type, active) => {
  if (!active) return { border: 'border-slate-200', text: 'text-slate-400', shadow: 'shadow-[4px_6px_12px_rgba(0,0,0,0.1),_inset_2px_2px_6px_rgba(255,255,255,0.8),_inset_-2px_-2px_6px_rgba(0,0,0,0.05)]', bg: 'bg-gradient-to-br from-white to-slate-50' };
  const baseShadow = "shadow-[4px_6px_12px_rgba(0,0,0,0.15),_inset_2px_2px_6px_rgba(255,255,255,0.9)]";
  switch (type) {
    case 'pc': return { border: 'border-amber-400', text: 'text-amber-500', shadow: `${baseShadow},_0_0_25px_rgba(251,191,36,0.5)`, bg: 'bg-gradient-to-br from-white to-amber-50' };
    case 'memInst': return { border: 'border-blue-400', text: 'text-blue-500', shadow: `${baseShadow},_0_0_25px_rgba(96,165,250,0.5)`, bg: 'bg-gradient-to-br from-white to-blue-50' };
    case 'regs': return { border: 'border-purple-400', text: 'text-purple-500', shadow: `${baseShadow},_0_0_25px_rgba(192,132,252,0.5)`, bg: 'bg-gradient-to-br from-white to-purple-50' };
    case 'alu': return { border: 'border-emerald-400', text: 'text-emerald-500', shadow: `${baseShadow},_0_0_25px_rgba(52,211,153,0.5)`, bg: 'bg-gradient-to-br from-white to-emerald-50' };
    case 'memData': return { border: 'border-teal-400', text: 'text-teal-500', shadow: `${baseShadow},_0_0_25px_rgba(45,212,191,0.5)`, bg: 'bg-gradient-to-br from-white to-teal-50' };
    case 'control': return { border: 'border-indigo-400', text: 'text-indigo-500', shadow: `${baseShadow},_0_0_25px_rgba(129,140,248,0.5)`, bg: 'bg-gradient-to-br from-white to-indigo-50' };
    default: return { border: 'border-slate-400', text: 'text-slate-600', shadow: baseShadow, bg: 'bg-gradient-to-br from-white to-slate-50' };
  }
};

const Chip = ({ x, y, w, h, active, title, subtitle, isRound = false, type }) => {
  const theme = getTheme(type, active);
  return (
    <foreignObject x={x} y={y} width={w} height={h} className="overflow-visible">
      <div className={`w-full h-full flex flex-col items-center justify-center transition-all duration-300 ${theme.bg} ${theme.border} border-[3px] ${theme.shadow} ${isRound ? 'rounded-full' : 'rounded-2xl'}`}>
        <span className={`font-black text-sm ${theme.text}`}>{title}</span>
        {subtitle && <span className="text-[10px] font-bold text-slate-400 leading-tight">{subtitle}</span>}
      </div>
    </foreignObject>
  );
};

const Mux = ({ x, y, active, label }) => (
  <g transform={`translate(${x}, ${y})`} className="transition-all duration-300">
    <polygon points="0,0 30,15 30,65 0,80" fill={active !== undefined ? '#F8F9FA' : '#F1F5F9'} stroke={active !== undefined ? '#94A3B8' : colorInactive} strokeWidth="3" filter="url(#chip-shadow)" />
    <text x="15" y="40" fontSize="12" fontWeight="900" textAnchor="middle" dominantBaseline="middle" transform="rotate(-90 15 40)" fill="#64748B">{label}</text>
    <text x="-12" y="20" fontSize="12" fontWeight="bold" fill="#94A3B8">0</text>
    <text x="-12" y="65" fontSize="12" fontWeight="bold" fill="#94A3B8">1</text>
  </g>
);

const Wire = ({ d, active, isControl, isForwarding, showParticle }) => (
  <g>
    <path 
      d={d} 
      fill="none" 
      strokeLinecap="round" 
      strokeLinejoin="round" 
      stroke={active ? (isForwarding ? colorForwarding : (isControl ? colorActiveCtrl : colorActiveData)) : colorInactive} 
      strokeWidth={active ? (isControl ? "4" : "5") : "3"} 
      strokeDasharray={isControl ? "8,6" : "none"} 
      className="transition-all duration-300" 
    />
    {active && showParticle && (
      <circle r="7" fill={isForwarding ? colorForwarding : colorActiveData} filter="url(#chip-shadow)">
        <animateMotion
          dur={`${TOTAL_TIEMPO}s`}
          repeatCount="indefinite"
          calcMode="linear"
          keyPoints="0;1;1"
          keyTimes={`0;${RATIO};1`}
          path={d}
        />
        <animate
          attributeName="opacity"
          dur={`${TOTAL_TIEMPO}s`}
          repeatCount="indefinite"
          keyTimes={`0;0.05;${INICIO_FADEOUT};${RATIO};1`}
          values="0;1;1;0;0"
        />
      </circle>
    )}
  </g>
);

export default function DatapathCanvas({ estado, modo }) {
  const signals = estado?.datapath?.senalesActivas || {};
  const muxes = estado?.datapath?.multiplexores || {};
  const cycle = estado?.ciclosReloj || 0;
  
  const isSeq = modo === 'SIN_PIPELINE';
  const resumen = estado?.datapath?.resumen || '';
  const seqStage = isSeq ? (
    resumen.includes('IF') ? 'FETCH' :
    resumen.includes('ID') ? 'DECODE' :
    resumen.includes('EX') ? 'EXECUTE' :
    resumen.includes('MEM') ? 'MEMORY' :
    resumen.includes('WB') ? 'WRITE_BACK' : 'IDLE'
  ) : null;

  // ESTADO DE RIESGOS (STALLS Y FLUSHES)
  const isStallData = estado?.datapath?.stallDatosActivo === true;
  const isStallStruct = estado?.datapath?.stallEstructuralActivo === true;
  const isFlush = estado?.datapath?.flushActivo === true;
  const isAnyRisk = isStallData || isStallStruct || isFlush;

  // FORWARDING
  const forwardA = estado?.datapath?.forwardA || "00";
  const forwardB = estado?.datapath?.forwardB || "00";
  const isFwdA_EX = forwardA === "10"; 
  const isFwdA_MEM = forwardA === "01"; 
  const isFwdB_EX = forwardB === "10";
  const isFwdB_MEM = forwardB === "01";

  // PRESENCIA FÍSICA
  const isFinished = estado?.finalizado === true;
  const hasFetch = estado && !isFinished && (estado.ifId?.burbuja === false || isSeq);
  const hasDecode = estado && estado.ifId && !estado.ifId.burbuja;
  const hasExecute = estado && estado.idEx && !estado.idEx.burbuja;
  const hasMemory = estado && estado.exMem && !estado.exMem.burbuja;
  const hasWriteBack = estado && estado.memWb && !estado.memWb.burbuja;

  // SEÑALES
  const isActive = (sig) => signals[sig] === true;
  
  const memReadActive = isSeq ? isActive('memRead') : (hasMemory && estado.exMem.senales?.memRead === true);
  const memWriteActive = isSeq ? isActive('memWrite') : (hasMemory && estado.exMem.senales?.memWrite === true);
  const regWriteActive = isSeq ? isActive('regWrite') : (hasWriteBack && estado.memWb.senales?.regWrite === true);
  const memToRegActive = isSeq ? isActive('memToReg') : (hasWriteBack && estado.memWb.senales?.memToReg === true);
  const aluSrcActive = isSeq ? isActive('aluSrc') : (hasExecute && estado.idEx.senales?.aluSrc === true);
  const regDstActive = isSeq ? isActive('regDst') : (hasExecute && estado.idEx.senales?.regDst === true);

  const muxRegDst = isSeq ? muxes['RegDst']?.startsWith('1') : (hasExecute ? estado.idEx.senales?.regDst : undefined);
  const muxALUSrc = isSeq ? muxes['ALUSrc']?.startsWith('1') : (hasExecute ? estado.idEx.senales?.aluSrc : undefined);
  const muxMemToReg = isSeq ? muxes['MemtoReg']?.startsWith('1') : (hasWriteBack ? estado.memWb.senales?.memToReg : undefined);

  // Zonas de fondo
  const zFetch = !isSeq && hasFetch;
  const zDecode = !isSeq && hasDecode;
  const zExecute = !isSeq && hasExecute;
  const zMemory = !isSeq && hasMemory;
  const zWriteBack = !isSeq && hasWriteBack;

  // Activación de Chips
  const isComponentActive = (name) => {
    if (isSeq) {
      if (name === 'PC' || name === 'InstMem') return seqStage === 'FETCH';
      if (name === 'Registers') return seqStage === 'DECODE' || seqStage === 'WRITE_BACK';
      if (name === 'Control') return seqStage === 'DECODE';
      if (name === 'ALU') return seqStage === 'EXECUTE';
      if (name === 'DataMem') return seqStage === 'MEMORY';
      return false;
    }
    
    if (name === 'PC' || name === 'InstMem') return hasFetch;
    if (name === 'Control') return hasDecode;
    if (name === 'Registers') return hasDecode || regWriteActive;
    if (name === 'ALU') return hasExecute;
    if (name === 'DataMem') return memReadActive || memWriteActive;
    
    return false;
  };

  const pcActive = isComponentActive('PC');
  const instMemActive = isComponentActive('InstMem');
  const regsActive = isComponentActive('Registers');
  const controlActive = isComponentActive('Control');
  const aluActive = isComponentActive('ALU');
  const dataMemActive = isComponentActive('DataMem');

  const getSequentialBackground = () => {
    if (!isSeq) return "bg-[#F8F9FA]";
    switch(seqStage) {
      case 'FETCH': return 'bg-blue-50/50';
      case 'DECODE': return 'bg-purple-50/50';
      case 'EXECUTE': return 'bg-emerald-50/50';
      case 'MEMORY': return 'bg-teal-50/50';
      case 'WRITE_BACK': return 'bg-amber-50/50';
      default: return "bg-[#F8F9FA]";
    }
  };

  return (
    <div
      translate="no"
      className={`w-full h-full min-h-[580px] rounded-2xl border ${isAnyRisk ? 'border-red-400 bg-red-50/30' : 'border-slate-200'} relative flex flex-col shadow-inner overflow-hidden transition-colors duration-500 ${getSequentialBackground()}`}
    >
      {/* LEYENDA AMPLIADA */}
      <div className="absolute top-4 left-4 bg-white/90 backdrop-blur-sm px-4 py-2 rounded-xl border border-slate-200 text-[10px] font-bold shadow-sm z-20 flex flex-col gap-2">
        <div className="flex gap-4 border-b border-slate-100 pb-1">
           <span className="flex items-center gap-1.5 text-slate-600 uppercase"><span className="w-2.5 h-2.5 rounded-full bg-[#74E06A] shadow-inner"></span> Datos</span>
           <span className="flex items-center gap-1.5 text-slate-600 uppercase"><span className="w-2.5 h-2.5 rounded-full bg-[#608AE6] shadow-inner"></span> Control</span>
        </div>
        <div className="flex gap-4">
           <span className="flex items-center gap-1.5 text-slate-600 uppercase"><span className="w-2.5 h-2.5 rounded-full bg-[#22D3EE] shadow-inner"></span> Forwarding</span>
           <span className="flex items-center gap-1.5 text-slate-600 uppercase"><span className="w-2.5 h-2.5 rounded-full bg-[#F87171] shadow-inner"></span> Riesgo / Stall</span>
        </div>
      </div>

      <div className="absolute inset-0 w-full h-full flex items-center justify-center p-2">
       <svg aria-label="Datapath Completo" className="w-full h-full drop-shadow-sm" viewBox="-50 -50 1100 760" preserveAspectRatio="xMidYMid meet">
          <defs>
            <filter id="chip-shadow" x="-20%" y="-20%" width="140%" height="140%">
              <feDropShadow dx="3" dy="5" stdDeviation="4" floodColor="#000000" floodOpacity="0.15" />
              <feDropShadow dx="-2" dy="-2" stdDeviation="3" floodColor="#ffffff" floodOpacity="0.9" />
            </filter>
            <linearGradient id="alu-grad" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor="#ffffff" />
              <stop offset="100%" stopColor="#f1f5f9" />
            </linearGradient>
            <linearGradient id="alu-grad-active" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor="#ecfdf5" />
              <stop offset="100%" stopColor="#d1fae5" />
            </linearGradient>
          </defs>

          {/* MARCADORES DE RIESGO (STALL / FLUSH) */}
          <g className="transition-all duration-500">
             {isStallData && (
                <>
                  <rect x="200" y="-40" width="240" height="610" rx="15" fill="rgba(248, 113, 113, 0.1)" stroke="#F87171" strokeWidth="4" strokeDasharray="10 5" className="animate-pulse" />
                  <text x="320" y="320" fontSize="36" fontWeight="900" fill="#F87171" textAnchor="middle" opacity="0.3" transform="rotate(-45 320 320)">STALL</text>
                </>
             )}
             {isStallStruct && (
                <>
                  <rect x="-20" y="-40" width="200" height="610" rx="15" fill="rgba(248, 113, 113, 0.1)" stroke="#F87171" strokeWidth="4" strokeDasharray="10 5" className="animate-pulse" />
                  <text x="80" y="320" fontSize="30" fontWeight="900" fill="#F87171" textAnchor="middle" opacity="0.3" transform="rotate(-45 80 320)">STRUCT STALL</text>
                </>
             )}
             {isFlush && (
                <>
                  <rect x="-20" y="-40" width="460" height="610" rx="15" fill="rgba(248, 113, 113, 0.05)" stroke="#F87171" strokeWidth="4" strokeDasharray="10 5" className="animate-pulse" />
                  <text x="210" y="320" fontSize="48" fontWeight="900" fill="#F87171" textAnchor="middle" opacity="0.2" letterSpacing="0.2em">FLUSH</text>
                </>
             )}
          </g>

          {!isSeq && (
            <g className="transition-all duration-500">
              <rect x="-20" y="-40" width="200" height="610" rx="15" fill={zFetch && !isStallStruct && !isFlush ? "rgba(96, 138, 230, 0.05)" : "transparent"} stroke={zFetch && !isStallStruct && !isFlush ? "rgba(96, 138, 230, 0.2)" : "transparent"} strokeWidth="2" strokeDasharray="8 4" />
              <text x="80" y="-18" fontSize="14" fontWeight="bold" fill={zFetch && !isStallStruct && !isFlush ? "#608AE6" : "transparent"} textAnchor="middle" opacity="0.8" letterSpacing="0.2em">FETCH</text>

              <rect x="200" y="-40" width="240" height="610" rx="15" fill={zDecode && !isStallData && !isFlush ? "rgba(192, 132, 252, 0.05)" : "transparent"} stroke={zDecode && !isStallData && !isFlush ? "rgba(192, 132, 252, 0.2)" : "transparent"} strokeWidth="2" strokeDasharray="8 4" />
              <text x="320" y="-18" fontSize="14" fontWeight="bold" fill={zDecode && !isStallData && !isFlush ? "#C084FC" : "transparent"} textAnchor="middle" opacity="0.8" letterSpacing="0.2em">DECODE</text>

              <rect x="460" y="-40" width="200" height="610" rx="15" fill={zExecute ? "rgba(52, 211, 153, 0.05)" : "transparent"} stroke={zExecute ? "rgba(52, 211, 153, 0.2)" : "transparent"} strokeWidth="2" strokeDasharray="8 4" />
              <text x="560" y="-18" fontSize="14" fontWeight="bold" fill={zExecute ? "#34D399" : "transparent"} textAnchor="middle" opacity="0.8" letterSpacing="0.2em">EXECUTE</text>

              <rect x="680" y="-40" width="160" height="610" rx="15" fill={zMemory ? "rgba(45, 212, 191, 0.05)" : "transparent"} stroke={zMemory ? "rgba(45, 212, 191, 0.2)" : "transparent"} strokeWidth="2" strokeDasharray="8 4" />
              <text x="760" y="-18" fontSize="14" fontWeight="bold" fill={zMemory ? "#2DD4BF" : "transparent"} textAnchor="middle" opacity="0.8" letterSpacing="0.2em">MEMORY</text>

              <rect x="860" y="-40" width="150" height="610" rx="15" fill={zWriteBack ? "rgba(251, 191, 36, 0.05)" : "transparent"} stroke={zWriteBack ? "rgba(251, 191, 36, 0.2)" : "transparent"} strokeWidth="2" strokeDasharray="8 4" />
              <text x="935" y="-18" fontSize="14" fontWeight="bold" fill={zWriteBack ? "#FBBF24" : "transparent"} textAnchor="middle" opacity="0.8" letterSpacing="0.2em">WRITE-BACK</text>
            </g>
          )}

          {isSeq && (
            <g className="transition-all duration-500">
               <rect x="-30" y="-50" width="1030" height="640" rx="20" fill="transparent" stroke={
                 seqStage === 'FETCH' ? 'rgba(96, 138, 230, 0.4)' :
                 seqStage === 'DECODE' ? 'rgba(192, 132, 252, 0.4)' :
                 seqStage === 'EXECUTE' ? 'rgba(52, 211, 153, 0.4)' :
                 seqStage === 'MEMORY' ? 'rgba(45, 212, 191, 0.4)' :
                 seqStage === 'WRITE_BACK' ? 'rgba(251, 191, 36, 0.4)' : 'transparent'
               } strokeWidth="3" strokeDasharray="12 6" />
               <text x="485" y="-20" fontSize="16" fontWeight="900" textAnchor="middle" letterSpacing="0.3em" fill={
                 seqStage === 'FETCH' ? '#608AE6' :
                 seqStage === 'DECODE' ? '#C084FC' :
                 seqStage === 'EXECUTE' ? '#34D399' :
                 seqStage === 'MEMORY' ? '#2DD4BF' :
                 seqStage === 'WRITE_BACK' ? '#FBBF24' : 'transparent'
               }>
                 {seqStage}
               </text>
            </g>
          )}

          <g transform="translate(-30, 580)">
            <rect x="0" y="0" width="150" height="46" rx="23" fill={isAnyRisk ? "#FEF2F2" : "#FFFFFF"} stroke={isAnyRisk ? "#F87171" : "#E2E8F0"} strokeWidth="2.5" filter="url(#chip-shadow)" />
            <circle cx="24" cy="23" r="6" fill={cycle > 0 && !isFinished ? (isAnyRisk ? "#F87171" : "#74E06A") : "#94A3B8"} className={cycle > 0 && !isFinished ? "animate-pulse" : ""} />
            <text x="42" y="29" fontSize="18" fontWeight="900" fill={isAnyRisk ? "#EF4444" : "#334155"} className="select-none tracking-widest">
              CICLO {cycle}
            </text>
          </g>

          {/* DATOS - IF */}
          <Wire showParticle active={pcActive} d="M 90 250 L 130 250" /> 
          <Wire showParticle active={pcActive} d="M 110 250 L 110 130 L 140 130" /> 
          <Wire showParticle active={!isSeq ? zFetch : (seqStage === 'FETCH')} d="M 210 230 L 390 230" /> 
          <Wire showParticle active={!isSeq ? zFetch : (seqStage === 'FETCH')} d="M 210 250 L 240 250 L 240 270 L 390 270" /> 
          <Wire showParticle active={!isSeq ? zFetch : (seqStage === 'FETCH')} d="M 240 270 L 240 400 L 290 400" /> 
          <Wire showParticle active={!isSeq ? zFetch : (seqStage === 'FETCH')} d="M 210 270 L 220 270 L 220 445 L 290 445" /> 
          <Wire showParticle active={!isSeq ? zFetch : (seqStage === 'FETCH')} d="M 210 290 L 230 290 L 230 490 L 310 490" /> 
          <Wire showParticle active={!isSeq ? zFetch : (seqStage === 'FETCH')} d="M 320 420 L 350 420 L 350 290 L 390 290" /> 
          <Wire showParticle active={!isSeq ? zFetch : (seqStage === 'FETCH')} d="M 380 490 L 510 490 L 510 380 L 540 380" /> 

          {/* DATOS - ID */}
          <Wire showParticle active={!isSeq ? zDecode : (seqStage === 'DECODE')} d="M 470 230 L 610 230" /> 
          <Wire showParticle active={!isSeq ? zDecode : (seqStage === 'DECODE')} d="M 470 280 L 490 280 L 490 340 L 540 340" /> 
          
          {/* DATOS - EX */}
          <Wire showParticle active={!isSeq ? zExecute : (seqStage === 'EXECUTE')} d="M 570 355 L 590 355 L 590 310 L 610 310" /> 
          <Wire showParticle active={!isSeq ? zExecute : (seqStage === 'EXECUTE')} d="M 680 260 L 740 260" /> 
          
          {/* DATOS - MEM */}
          <Wire showParticle active={!isSeq ? zMemory : (seqStage === 'MEMORY')} d="M 700 260 L 700 375 L 860 375 L 860 295 L 890 295" /> 
          <Wire showParticle active={memWriteActive} d="M 490 280 L 490 410 L 760 410 L 760 320" /> 
          <Wire showParticle active={memReadActive} d="M 820 260 L 840 260 L 840 340 L 890 340" /> 
          
          {/* DATOS - WB */}
          <Wire showParticle active={regWriteActive} d="M 920 315 L 950 315 L 950 560 L 370 560 L 370 250 L 390 250" />
          
          <Wire showParticle active={isActive('branch')} d="M 190 130 L 220 130 L 220 40 L 970 40 L 970 10 L 20 10 L 20 250 L 50 250" />

          {/* CABLES DE CONTROL */}
          <Wire isControl active={!isSeq ? zDecode : (seqStage === 'DECODE')} d="M 210 210 L 210 90 L 320 90" /> 
          <Wire isControl active={regDstActive} d="M 400 65 L 420 65 L 420 460 L 305 460 L 305 440" /> 
          <Wire isControl active={regWriteActive} d="M 400 75 L 440 75 L 440 210" /> 
          <Wire isControl active={aluSrcActive} d="M 400 85 L 555 85 L 555 315" /> 
          <Wire isControl active={memWriteActive} d="M 400 95 L 780 95 L 780 210" /> 
          <Wire isControl active={memReadActive} d="M 400 105 L 795 105 L 795 210" />
          <Wire isControl active={memToRegActive} d="M 400 115 L 905 115 L 905 275" /> 

          {/* CABLES ESPECIALES DE FORWARDING */}
          <Wire isForwarding showParticle active={isFwdA_EX} d="M 700 260 L 700 180 L 595 180 L 595 230 L 610 230" />
          <Wire isForwarding showParticle active={isFwdB_EX} d="M 700 260 L 700 370 L 595 370 L 595 310 L 610 310" />
          
          <Wire isForwarding showParticle active={isFwdA_MEM} d="M 920 315 L 920 160 L 585 160 L 585 230 L 610 230" />
          <Wire isForwarding showParticle active={isFwdB_MEM} d="M 920 315 L 920 390 L 585 390 L 585 310 L 610 310" />

          {/* CHIPS */}
          <Chip x="50" y="220" w="40" h="60" title="PC" type="pc" active={pcActive} />
          <Chip x="140" y="110" w="50" h="40" title="+ 4" active={pcActive} isRound />
          <Chip x="130" y="190" w="80" h="110" title="Instr" subtitle="Cache" type="memInst" active={instMemActive} />
          <Mux x={290} y={380} active={muxRegDst} label="RegDst" />
          
          <Chip x="390" y="210" w="80" h="110" title="Banco" subtitle="Registros" type="regs" active={regsActive} />
          <Chip x="310" y="470" w="70" h="40" title="SignExt" active={!isSeq ? zFetch : (seqStage === 'FETCH' || seqStage === 'DECODE')} isRound />
          <Chip x="320" y="50" w="80" h="80" title="Ctrl" subtitle="Unidad" type="control" active={controlActive} isRound />
          
          <Mux x={540} y={315} active={muxALUSrc} label="ALUSrc" />
          
          <g transform="translate(610, 190)" filter="url(#chip-shadow)" className="transition-all duration-300">
             <polygon points="0,0 70,30 70,110 0,140 0,90 20,70 0,50" fill={aluActive ? "url(#alu-grad-active)" : "url(#alu-grad)"} stroke={aluActive ? "#34D399" : colorInactive} strokeWidth="3.5" />
             <text x="42" y="70" fontSize="18" fontWeight="900" textAnchor="middle" dominantBaseline="middle" fill={aluActive ? '#10B981' : '#64748B'}>ALU</text>
          </g>

          <Chip x="740" y="210" w="80" h="110" title="Datos" subtitle="Cache" type="memData" active={dataMemActive} />
          <Mux x={890} y={275} active={muxMemToReg} label="Mem2Reg" />
        </svg>
      </div>
    </div>
  );
}