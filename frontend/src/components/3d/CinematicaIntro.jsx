import React, { useRef, useMemo, useState, useEffect, useLayoutEffect, Suspense } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { Float, Text, RoundedBox, Sparkles } from '@react-three/drei';
import * as THREE from 'three';

/* ============================================================================
   CONFIGURACIÓN
   ========================================================================== */
const COLOR_OSCURO = '#050B14';
const COLOR_CLARO = '#F8F9FA'; // mismo fondo que el simulador

const T = {
  // Acto 0: Habitación Pastel y PC Retro
  pcIni: 0.0,
  azulIni: 2.8,     // Esperamos un segundo extra antes de prender el OS
  azulDur: 0.8,
  zoomIni: 4.2,     // Tiempo para apreciar la mini ventana de escritorio
  zoomDur: 2.0,     // Zoom suave y controlado

  // Acto 1: Túnel (Tiempos recorridos +6s)
  viajeIni: 6.2,    
  flashIni: 10.5,    
  viajeFin: 11.5,    

  // Acto 2: Procesador MIPS-32
  procIni: 11.7,     
  procDur: 2.8,
  rayosIni: 13.4,   
  rayosDur: 2.2,
  inmIni: 16.0,     
  inmDur: 2.6,

  // Transición PC → túnel: la pantalla se funde a oscuro y de ahí nace el túnel
  oscuroIn: 1.0,    // segundos antes de viajeIni en que empieza a oscurecerse
  oscuroOut: 1.3,   // segundos que tarda en revelarse el túnel
};


const FUENTE_TEXTO = undefined;

// Coordenadas de Cámara
const Z_CAM_PC = 12;     // distancia de la cámara a la PC
const Y_CAM_PC = 1.4;    // altura de la cámara frente a la PC
const Y_PANTALLA = 0;    // altura del centro de la pantalla
const Z_PANTALLA = 2.8;  
const Z_INICIO_TUNEL = 2.8; // Empieza exactamente donde termina el zoom
const Z_LLEGADA = -505;
const Z_FIN = -531;

// Círculo de luz al final del túnel: crece a medida que la cámara se acerca
const Z_DISCO = -540;
const R_DISCO_INI = 1;   // tamaño al inicio 
const R_DISCO_FIN = 13;   // tamaño al final 
const LARGO_TUNEL = 500;  // las partículas terminan antes del círculo

/* ---------- utilidades de easing ---------- */
const clamp01 = (x) => Math.min(1, Math.max(0, x));
const lerp = (a, b, t) => a + (b - a) * t;
const easeInOutSine = (t) => -(Math.cos(Math.PI * t) - 1) / 2;
const easeOutCubic = (t) => 1 - Math.pow(1 - t, 3);
const easeOutQuart = (t) => 1 - Math.pow(1 - t, 4);
const easeInCubic = (t) => t * t * t;

// el túnel se ve siempre igual
const crearRandom = (semilla) => {
  let a = semilla;
  return () => {
    a |= 0; a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
};


// Paleta pastel 
const PASTEL = {
  cielo: '#BFE3FF', lila: '#CDB8FF', lilaSuave: '#EADFFF', rosa: '#FFC2DA', rosaSuave: '#FFE1EC',
  menta: '#B5EBD4', mentaOsc: '#8FD9B6', durazno: '#FFD3B3', crema: '#FFF5E4', amarillo: '#FFE9A6',
  blanco: '#FFFFFF', tinta: '#4B5470', madera: '#F6D5B8',
};
const COLOR_HABITACION = '#EAF1FF';
const MESA_Y = -4; // altura de la superficie de la mesa

/* ---------- piezas reutilizables ---------- */
// toneMapped={false}: todo se ven con su color real (sin el "lavado" del tone mapping)
const Mat = ({ color, rug = 0.75, met = 0, ...resto }) => (
  <meshStandardMaterial color={color} roughness={rug} metalness={met} toneMapped={false} {...resto} />
);
const Caja = ({ size, pos = [0, 0, 0], rot = [0, 0, 0], color, radio = 0.15, rug, suav = 3 }) => (
  <RoundedBox args={size} radius={Math.min(radio, Math.min(...size) / 2 - 0.001)} smoothness={suav} position={pos} rotation={rot}>
    <Mat color={color} rug={rug} />
  </RoundedBox>
);
const Cil = ({ r = 1, rb, h = 1, pos, rot, color, seg = 24, rug }) => (
  <mesh position={pos} rotation={rot}>
    <cylinderGeometry args={[r, rb ?? r, h, seg]} />
    <Mat color={color} rug={rug} />
  </mesh>
);
const Esfera = ({ r = 1, pos, esc = [1, 1, 1], color, rug }) => (
  <mesh position={pos} scale={esc}>
    <sphereGeometry args={[r, 20, 16]} />
    <Mat color={color} rug={rug} />
  </mesh>
);
const Brillo = ({ r = 0.1, pos, color, refObj }) => (
  <mesh ref={refObj} position={pos}>
    <sphereGeometry args={[r, 12, 12]} />
    <meshBasicMaterial color={color} toneMapped={false} />
  </mesh>
);

const nuevaTextura = (w, h, dibujar) => {
  const lienzo = document.createElement('canvas');
  lienzo.width = w; lienzo.height = h;
  dibujar(lienzo.getContext('2d'), w, h);
  const tex = new THREE.CanvasTexture(lienzo);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
};

// Textura de papel pintado (rayas verticales y puntos)
const crearTexturaPapel = () => {
  const tex = nuevaTextura(256, 256, (ctx, w, h) => {
    ctx.fillStyle = '#E3F0FF'; ctx.fillRect(0, 0, w, h);
    ctx.fillStyle = '#EEE6FF';
    ctx.fillRect(64, 0, 64, h); ctx.fillRect(192, 0, 64, h);
    for (let k = 0; k < 4; k++) {
      for (let y = 32; y < h; y += 64) {
        ctx.fillStyle = k % 2 === 0 ? 'rgba(255,255,255,0.85)' : 'rgba(255,194,218,0.75)';
        ctx.beginPath(); ctx.arc(32 + k * 64, y + (k % 2) * 32, 5, 0, Math.PI * 2); ctx.fill();
      }
    }
  });
  tex.wrapS = tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(15, 5);
  return tex;
};

// Paisaje de la ventana
const crearTexturaVentana = () => nuevaTextura(360, 400, (ctx, w, h) => {
  const cielo = ctx.createLinearGradient(0, 0, 0, h);
  cielo.addColorStop(0, '#8ED3FF'); cielo.addColorStop(0.65, '#D9ECFF'); cielo.addColorStop(1, '#FFE2EC');
  ctx.fillStyle = cielo; ctx.fillRect(0, 0, w, h);
  const sol = ctx.createRadialGradient(250, 150, 4, 250, 150, 95);
  sol.addColorStop(0, 'rgba(255,248,205,1)'); sol.addColorStop(0.4, 'rgba(255,240,180,0.7)'); sol.addColorStop(1, 'rgba(255,240,180,0)');
  ctx.fillStyle = sol; ctx.fillRect(0, 0, w, h);
  ctx.fillStyle = 'rgba(255,255,255,0.92)';
  [[90, 90, 52, 18], [140, 80, 40, 16], [60, 250, 48, 15], [110, 245, 36, 13]].forEach(([x, y, rx, ry]) => {
    ctx.beginPath(); ctx.ellipse(x, y, rx, ry, 0, 0, Math.PI * 2); ctx.fill();
  });
  ctx.fillStyle = '#D9CCFF'; ctx.beginPath(); ctx.ellipse(70, 410, 190, 90, 0, 0, Math.PI * 2); ctx.fill();
  ctx.fillStyle = '#BEEBD6'; ctx.beginPath(); ctx.ellipse(290, 420, 200, 80, 0, 0, Math.PI * 2); ctx.fill();
});

// Sombra suave de contacto (círculo difuminado)
const crearTexturaSombra = () => nuevaTextura(128, 128, (ctx) => {
  const g = ctx.createRadialGradient(64, 64, 0, 64, 64, 64);
  g.addColorStop(0, 'rgba(90,70,140,0.55)'); g.addColorStop(1, 'rgba(90,70,140,0)');
  ctx.fillStyle = g; ctx.fillRect(0, 0, 128, 128);
});

const Sombra = ({ pos, tam = [3, 3], op = 0.5, tex }) => (
  <mesh position={pos} rotation={[-Math.PI / 2, 0, 0]} renderOrder={1}>
    <planeGeometry args={tam} />
    <meshBasicMaterial map={tex} transparent opacity={op} depthWrite={false} toneMapped={false} />
  </mesh>
);

// Cuadro de pared con una forma simple adentro
const Marco = ({ pos, size, fondo, children }) => (
  <group position={pos}>
    <Caja size={[size[0] + 0.5, size[1] + 0.5, 0.35]} color={PASTEL.blanco} radio={0.1} />
    <mesh position={[0, 0, 0.19]}>
      <planeGeometry args={size} />
      <meshBasicMaterial color={fondo} toneMapped={false} />
    </mesh>
    <group position={[0, 0, 0.22]}>{children}</group>
  </group>
);
const Forma = ({ pos = [0, 0, 0], color, r = 1, seg = 40, rot = 0, esc = [1, 1, 1] }) => (
  <mesh position={pos} rotation={[0, 0, rot]} scale={esc}>
    <circleGeometry args={[r, seg]} />
    <meshBasicMaterial color={color} toneMapped={false} />
  </mesh>
);

// Hoja de planta (elipsoide inclinado)
const Hoja = ({ pos, rot, esc, color }) => <Esfera r={1} pos={pos} esc={esc} color={color} />;

/* ---------- Textura animada de la pantalla ---------- */
const dibujarPantalla = (ctx, t) => {
  const W = 640, H = 512;
  ctx.globalAlpha = 1;
  ctx.fillStyle = '#0B1020';
  ctx.fillRect(0, 0, W, H);
  if (t < 0.5) return; // pantalla apagada

  const abre = easeOutCubic(clamp01((t - 0.5) / 0.45)); // efecto de encendido: se abre desde una línea
  const alto = Math.max(4, H * abre);
  ctx.save();
  ctx.beginPath(); ctx.rect(0, (H - alto) / 2, W, alto); ctx.clip();

  const fondo = ctx.createLinearGradient(0, 0, W, H);
  fondo.addColorStop(0, '#171C3A'); fondo.addColorStop(1, '#241E45');
  ctx.fillStyle = fondo; ctx.fillRect(0, 0, W, H);

  ctx.font = 'bold 20px monospace';
  ctx.fillStyle = '#FFC2DA';
  ctx.fillText('MIPS-32 BIOS v1.0', 48, 62);

  const colores = ['#B5EBD4', '#CDB8FF', '#FFD3B3', '#FFC2DA'];
  const lineas = [[200, 0], [320, 1], [260, 2], [150, 3], [380, 0], [230, 1], [300, 2]];
  lineas.forEach(([ancho, c], i) => {
    const p = clamp01((t - 0.95 - i * 0.26) / 0.34);
    if (p <= 0) return;
    const y = 100 + i * 46;
    ctx.fillStyle = 'rgba(255,255,255,0.35)';
    ctx.fillText('>', 48, y + 17);
    ctx.fillStyle = colores[c];
    ctx.beginPath(); ctx.roundRect(78, y, Math.max(12, ancho * easeOutCubic(p)), 22, 11); ctx.fill();
    if (p < 1 || (i === lineas.length - 1)) {
      if (Math.floor(t * 3) % 2 === 0) { ctx.fillStyle = '#FFFFFF'; ctx.fillRect(86 + ancho * easeOutCubic(p), y - 2, 10, 26); }
    }
  });
  ctx.fillStyle = 'rgba(255,255,255,0.55)';
  ctx.font = '16px monospace';
  ctx.fillText('Cargando' + '.'.repeat(Math.floor(t * 3) % 4), 48, H - 36);
  ctx.restore();

  
  const b = easeInOutSine(clamp01((t - T.azulIni) / T.azulDur));
  if (b <= 0) return;
  ctx.globalAlpha = b;

  const papel = ctx.createLinearGradient(0, 0, W, H);
  papel.addColorStop(0, '#C9D8FF'); papel.addColorStop(0.55, '#F7CFE6'); papel.addColorStop(1, '#BFE6FF');
  ctx.fillStyle = papel; ctx.fillRect(0, 0, W, H);
  const brillo = ctx.createRadialGradient(500, 90, 4, 500, 90, 170);
  brillo.addColorStop(0, 'rgba(255,255,255,0.85)'); brillo.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = brillo; ctx.fillRect(0, 0, W, H);

  // iconos
  [['ALU', '#B5EBD4'], ['REG', '#FFC2DA'], ['MEM', '#CDB8FF']].forEach(([txt, col], i) => {
    const y = 40 + i * 100;
    ctx.fillStyle = 'rgba(75,84,112,0.18)'; ctx.beginPath(); ctx.roundRect(36, y + 5, 64, 64, 16); ctx.fill();
    ctx.fillStyle = col; ctx.beginPath(); ctx.roundRect(32, y, 64, 64, 16); ctx.fill();
    ctx.fillStyle = '#FFFFFF'; ctx.beginPath(); ctx.arc(64, y + 32, 12, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = '#4B5470'; ctx.font = 'bold 15px sans-serif'; ctx.textAlign = 'center';
    ctx.fillText(txt, 64, y + 84); ctx.textAlign = 'left';
  });

  // ventana central
  const vX = 140, vY = 100, vW = 420, vH = 270;
  ctx.fillStyle = 'rgba(75,84,112,0.22)'; ctx.beginPath(); ctx.roundRect(vX + 8, vY + 10, vW, vH, 22); ctx.fill();
  ctx.fillStyle = '#FFFFFF'; ctx.beginPath(); ctx.roundRect(vX, vY, vW, vH, 22); ctx.fill();
  ctx.save(); ctx.beginPath(); ctx.roundRect(vX, vY, vW, vH, 22); ctx.clip();
  const barra = ctx.createLinearGradient(vX, 0, vX + vW, 0);
  barra.addColorStop(0, '#CDB8FF'); barra.addColorStop(1, '#FFC2DA');
  ctx.fillStyle = barra; ctx.fillRect(vX, vY, vW, 46);
  ctx.restore();
  ['#FFFFFF', '#FFE9A6', '#B5EBD4'].forEach((c, i) => { ctx.fillStyle = c; ctx.beginPath(); ctx.arc(vX + 28 + i * 24, vY + 23, 7, 0, Math.PI * 2); ctx.fill(); });
  ctx.fillStyle = '#FFFFFF'; ctx.font = 'bold 18px sans-serif'; ctx.fillText('System Boot', vX + 120, vY + 30);

  ctx.fillStyle = '#4B5470'; ctx.font = 'bold 26px monospace';
  ctx.fillText('MIPS-32 // RUNNING...', vX + 36, vY + 128);

  const prog = clamp01((t - T.azulIni - 0.3) / (T.viajeIni - T.azulIni - 0.6));
  ctx.fillStyle = '#EEF1FF'; ctx.beginPath(); ctx.roundRect(vX + 36, vY + 170, vW - 72, 26, 13); ctx.fill();
  const relleno = ctx.createLinearGradient(vX + 36, 0, vX + vW - 36, 0);
  relleno.addColorStop(0, '#9F8BFF'); relleno.addColorStop(1, '#FF9CC4');
  ctx.fillStyle = relleno; ctx.beginPath(); ctx.roundRect(vX + 36, vY + 170, Math.max(26, (vW - 72) * prog), 26, 13); ctx.fill();
  ctx.fillStyle = '#7C86A8'; ctx.font = '16px sans-serif';
  ctx.fillText(Math.round(prog * 100) + '%', vX + 36, vY + 226);

  // barra de tareas
  ctx.fillStyle = 'rgba(255,255,255,0.75)'; ctx.fillRect(0, H - 52, W, 52);
  ctx.fillStyle = '#CDB8FF'; ctx.beginPath(); ctx.roundRect(14, H - 42, 96, 32, 16); ctx.fill();
  ctx.fillStyle = '#FFFFFF'; ctx.font = 'bold 16px sans-serif'; ctx.fillText('● inicio', 28, H - 20);
  ctx.fillStyle = '#4B5470'; ctx.font = 'bold 16px sans-serif'; ctx.fillText('12:00', W - 70, H - 20);
  ctx.globalAlpha = 1;
};

// Pantalla con esquinas redondeadas 
const crearGeoPantalla = (w, h, r) => {
  const s = new THREE.Shape();
  const x = -w / 2, y = -h / 2;
  s.moveTo(x + r, y); s.lineTo(x + w - r, y); s.quadraticCurveTo(x + w, y, x + w, y + r);
  s.lineTo(x + w, y + h - r); s.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
  s.lineTo(x + r, y + h); s.quadraticCurveTo(x, y + h, x, y + h - r);
  s.lineTo(x, y + r); s.quadraticCurveTo(x, y, x + r, y);
  const geo = new THREE.ShapeGeometry(s, 8);
  const pos = geo.attributes.position, uv = geo.attributes.uv;
  for (let i = 0; i < pos.count; i++) uv.setXY(i, pos.getX(i) / w + 0.5, pos.getY(i) / h + 0.5);
  return geo;
};

/* ---------- LA HABITACIÓN ---------- */
const EntornoHabitacion = ({ tiempoRef }) => {
  const relojRef = useRef();
  const vaporRef = useRef([]);
  const plantaRef = useRef();
  const focosRef = useRef([]);

  const texPapel = useMemo(() => crearTexturaPapel(), []);
  const texVentana = useMemo(() => crearTexturaVentana(), []);
  const texSombra = useMemo(() => crearTexturaSombra(), []);
  useEffect(() => () => { texPapel.dispose(); texVentana.dispose(); texSombra.dispose(); }, [texPapel, texVentana, texSombra]);

  // Guirnalda de luces colgando de la pared
  const guirnalda = useMemo(() => {
    const colores = [PASTEL.rosa, PASTEL.amarillo, PASTEL.menta, PASTEL.cielo, PASTEL.lila];
    const focos = [];
    for (let i = 0; i < 22; i++) {
      const x = -27 + i * (54 / 21);
      const y = 14.2 - 2.6 * (1 - Math.pow(x / 27, 2));
      focos.push({ x, y, color: colores[i % colores.length] });
    }
    const curva = new THREE.CatmullRomCurve3(focos.map((f) => new THREE.Vector3(f.x, f.y + 0.25, -6.1)));
    return { focos, cable: new THREE.TubeGeometry(curva, 60, 0.035, 6, false) };
  }, []);
  useEffect(() => () => guirnalda.cable.dispose(), [guirnalda]);

  useFrame((_, delta) => {
    const t = tiempoRef.current;
    if (relojRef.current) relojRef.current.rotation.z = -t * 0.55;
    vaporRef.current.forEach((m, i) => {
      if (!m) return;
      const fase = (t * 0.28 + i / 3) % 1;
      m.position.y = 1.5 + fase * 2.4;
      m.position.x = Math.sin(t * 1.6 + i * 2) * 0.18;
      m.scale.setScalar(0.5 + fase * 0.9);
      m.material.opacity = Math.sin(Math.PI * fase) * 0.4;
    });
    if (plantaRef.current) plantaRef.current.rotation.z = Math.sin(t * 0.9) * 0.025;
    focosRef.current.forEach((m, i) => {
      if (m) m.scale.setScalar(0.85 + 0.2 * Math.sin(t * 2.2 + i * 1.3));
    });
  });

  const libro = (x, h, color, inclina = 0, w = 0.62) => (
    <Caja key={x} size={[w, h, 2]} pos={[x, h / 2 + 0.25, 0]} rot={[0, 0, inclina]} color={color} radio={0.08} />
  );

  return (
    <group>
      {/* ---------- Luces propias de la habitación ---------- */}
      <hemisphereLight args={['#FFFFFF', '#FFD9EA', 2.3]} />
      <directionalLight position={[-12, 16, 16]} intensity={1.7} color="#FFF1DB" />
      <pointLight position={[-14, 7, -2]} intensity={55} distance={34} color="#BFE3FF" />
      <pointLight position={[14, 3.5, 1.5]} intensity={42} distance={24} color="#FFD9A0" />

      {/* ---------- Pared ---------- */}
      <mesh position={[0, 11, -6.5]}>
        <planeGeometry args={[130, 40]} />
        <meshStandardMaterial map={texPapel} roughness={0.95} toneMapped={false} />
      </mesh>
      {/* Zócalo lila con moldura */}
      <Caja size={[130, 7.2, 0.4]} pos={[0, -0.4, -6.3]} color={PASTEL.lilaSuave} radio={0.05} />
      <Caja size={[130, 0.45, 0.65]} pos={[0, 3.3, -6.15]} color={PASTEL.blanco} radio={0.1} />
      {[-30, -20, -10, 0, 10, 20, 30].map((x) => (
        <Caja key={x} size={[5.2, 5.2, 0.14]} pos={[x + 5, -0.5, -6.05]} color="#F4ECFF" radio={0.12} />
      ))}

      {/* ---------- Ventana con paisaje y cortinas ---------- */}
      <group position={[-17, 8, -6.2]}>
        <Caja size={[10.4, 11.6, 0.6]} color={PASTEL.blanco} radio={0.2} />
        <mesh position={[0, 0, 0.32]}>
          <planeGeometry args={[9, 10.2]} />
          <meshBasicMaterial map={texVentana} toneMapped={false} />
        </mesh>
        <Caja size={[0.35, 10.2, 0.25]} pos={[0, 0, 0.42]} color={PASTEL.blanco} radio={0.08} />
        <Caja size={[9, 0.35, 0.25]} pos={[0, 0.5, 0.42]} color={PASTEL.blanco} radio={0.08} />
        <Caja size={[12, 0.6, 1.6]} pos={[0, -6.1, 0.9]} color={PASTEL.blanco} radio={0.2} />
        {/* cortinas */}
        <Caja size={[2.6, 12.8, 0.9]} pos={[-6.4, 0.2, 0.9]} color={PASTEL.rosa} radio={0.35} />
        <Caja size={[2.6, 12.8, 0.9]} pos={[6.4, 0.2, 0.9]} color={PASTEL.rosa} radio={0.35} />
        {[-6.9, -5.9, 5.9, 6.9].map((x) => (
          <Caja key={x} size={[0.12, 12.4, 0.2]} pos={[x, 0.2, 1.4]} color="#FFAFCF" radio={0.05} />
        ))}
        <Caja size={[15.6, 0.3, 0.3]} pos={[0, 6.7, 1.1]} color={PASTEL.lila} radio={0.1} />
        {/* maceta en el alféizar */}
        <group position={[-3, -5.8, 1.1]}>
          <Cil r={0.55} rb={0.42} h={0.8} pos={[0, 0.4, 0]} color={PASTEL.durazno} />
          <Hoja pos={[0, 1.2, 0]} esc={[0.45, 0.7, 0.45]} color={PASTEL.mentaOsc} />
          <Hoja pos={[-0.35, 1.05, 0]} esc={[0.3, 0.55, 0.3]} color={PASTEL.menta} />
          <Hoja pos={[0.35, 1.05, 0]} esc={[0.3, 0.55, 0.3]} color={PASTEL.menta} />
        </group>
      </group>

      {/* ---------- Guirnalda de luces ---------- */}
      <mesh geometry={guirnalda.cable}><meshBasicMaterial color="#B9A7F5" toneMapped={false} /></mesh>
      {guirnalda.focos.map((f, i) => (
        <mesh key={i} position={[f.x, f.y, -6.05]} ref={(el) => { focosRef.current[i] = el; }}>
          <sphereGeometry args={[0.24, 14, 14]} />
          <meshBasicMaterial color={f.color} toneMapped={false} />
        </mesh>
      ))}

      {/* ---------- Reloj sobre el monitor ---------- */}
      <group position={[0, 10.2, -6.05]}>
        <Cil r={1.75} h={0.35} rot={[Math.PI / 2, 0, 0]} pos={[0, 0, 0]} color={PASTEL.lila} />
        <Cil r={1.45} h={0.2} rot={[Math.PI / 2, 0, 0]} pos={[0, 0, 0.2]} color={PASTEL.blanco} rug={0.3} />
        {Array.from({ length: 12 }).map((_, i) => {
          const a = (i / 12) * Math.PI * 2;
          return <Esfera key={i} r={0.07} pos={[Math.sin(a) * 1.2, Math.cos(a) * 1.2, 0.34]} color={PASTEL.tinta} />;
        })}
        <mesh position={[0, 0.3, 0.36]}><boxGeometry args={[0.1, 0.8, 0.04]} /><meshBasicMaterial color={PASTEL.tinta} toneMapped={false} /></mesh>
        <mesh position={[0.25, 0.25, 0.36]} rotation={[0, 0, -Math.PI / 3]}><boxGeometry args={[0.09, 0.62, 0.04]} /><meshBasicMaterial color={PASTEL.tinta} toneMapped={false} /></mesh>
        <group ref={relojRef} position={[0, 0, 0.38]}>
          <mesh position={[0, 0.5, 0]}><boxGeometry args={[0.04, 1.1, 0.03]} /><meshBasicMaterial color="#FF7FAE" toneMapped={false} /></mesh>
        </group>
        <mesh position={[0, 0, 0.4]}><circleGeometry args={[0.13, 16]} /><meshBasicMaterial color="#FF7FAE" toneMapped={false} /></mesh>
      </group>

      {/* ---------- Repisa con libros (izquierda del monitor) ---------- */}
      <group position={[-7.6, 7.2, -5.4]}>
        <Caja size={[9, 0.5, 2.4]} pos={[0, 0, 0]} color={PASTEL.menta} radio={0.15} />
        <Caja size={[0.5, 1.2, 1.8]} pos={[-3.6, -0.8, -0.1]} color={PASTEL.mentaOsc} radio={0.1} />
        <Caja size={[0.5, 1.2, 1.8]} pos={[3.6, -0.8, -0.1]} color={PASTEL.mentaOsc} radio={0.1} />
        {libro(-3.4, 2.4, PASTEL.cielo)}
        {libro(-2.75, 2.9, PASTEL.rosa)}
        {libro(-2.1, 2.2, PASTEL.amarillo)}
        {libro(-1.4, 2.7, PASTEL.lila, 0.0, 0.7)}
        {libro(-0.55, 2.3, PASTEL.durazno, -0.18)}
        <group position={[1.8, 0.25, 0]}>
          <Cil r={0.55} rb={0.42} h={0.9} pos={[0, 0.45, 0]} color={PASTEL.blanco} />
          <Hoja pos={[0, 1.4, 0]} esc={[0.5, 0.75, 0.5]} color={PASTEL.mentaOsc} />
          <Hoja pos={[-0.4, 1.25, 0]} esc={[0.3, 0.6, 0.3]} color={PASTEL.menta} />
          <Hoja pos={[0.4, 1.25, 0]} esc={[0.3, 0.6, 0.3]} color={PASTEL.menta} />
        </group>
        <Caja size={[1.1, 1.1, 0.3]} pos={[3.0, 0.9, -0.3]} rot={[0, 0, 0.1]} color={PASTEL.rosaSuave} radio={0.08} />
      </group>

      {/* ---------- Cuadros (derecha) ---------- */}
      <Marco pos={[9.5, 8.6, -6.1]} size={[3.6, 4.6]} fondo="#FFE9D6">
        <Forma pos={[0, 0.7, 0]} r={1.15} color="#FFB6C9" />
        <Forma pos={[0, -1.3, 0]} r={1.9} seg={3} rot={Math.PI / 6} color="#CDB8FF" esc={[1.1, 0.6, 1]} />
      </Marco>
      <Marco pos={[15.2, 9.6, -6.1]} size={[4.6, 3.6]} fondo="#DFF1FF">
        <Forma pos={[-1.2, 0.5, 0]} r={0.7} color="#FFF0A8" />
        <Forma pos={[0.4, -1.5, 0]} r={2.6} color="#B5EBD4" esc={[1.2, 0.55, 1]} />
        <Forma pos={[-1.5, -1.6, 0]} r={1.7} color="#CDB8FF" esc={[1.1, 0.6, 1]} />
      </Marco>
      <Marco pos={[14.2, 4.6, -6.1]} size={[3, 3]} fondo="#FFF3D6">
        <Forma pos={[-0.45, 0.2, 0]} r={0.62} color="#FF9CC4" />
        <Forma pos={[0.45, 0.2, 0]} r={0.62} color="#FF9CC4" />
        <Forma pos={[0, -0.55, 0]} r={1.0} seg={3} rot={Math.PI} color="#FF9CC4" />
      </Marco>

      {/* ---------- Notas adhesivas junto al monitor ---------- */}
      {[[-5.6, 5.2, PASTEL.rosa, 0.08], [-6.3, 3.7, PASTEL.amarillo, -0.1], [5.8, 5.0, PASTEL.menta, -0.07], [6.5, 3.5, PASTEL.cielo, 0.1]].map(([x, y, c, r], i) => (
        <group key={i} position={[x, y, -6.2]} rotation={[0, 0, r]}>
          <Caja size={[1.5, 1.5, 0.08]} color={c} radio={0.03} />
          <mesh position={[0, 0.3, 0.06]}><planeGeometry args={[0.9, 0.07]} /><meshBasicMaterial color={PASTEL.tinta} transparent opacity={0.5} toneMapped={false} /></mesh>
          <mesh position={[0, 0, 0.06]}><planeGeometry args={[0.7, 0.07]} /><meshBasicMaterial color={PASTEL.tinta} transparent opacity={0.5} toneMapped={false} /></mesh>
        </group>
      ))}

      {/* ---------- Mesa ---------- */}
      <Caja size={[56, 0.8, 18]} pos={[0, MESA_Y - 0.4, 2.6]} color={PASTEL.madera} radio={0.2} rug={0.6} />
      <Caja size={[56, 0.16, 0.5]} pos={[0, MESA_Y - 0.1, 11.6]} color="#F1C8A5" radio={0.05} />

      {/* ---------- Planta grande (izquierda) ---------- */}
      <group position={[-13, MESA_Y, 0.5]}>
        <Sombra pos={[0, 0.02, 0]} tam={[4.6, 4.6]} tex={texSombra} />
        <Cil r={1.3} rb={0.95} h={1.9} pos={[0, 0.95, 0]} color={PASTEL.rosa} />
        <Cil r={1.32} h={0.25} pos={[0, 1.85, 0]} color="#FFD6E7" />
        <group ref={plantaRef} position={[0, 1.9, 0]}>
          {[[0, 1.9, 0, 0.55, 1.7], [-0.9, 1.5, 0.2, 0.45, 1.3], [0.9, 1.5, -0.1, 0.45, 1.3], [-0.5, 1.1, 0.8, 0.4, 1.0], [0.55, 1.2, 0.7, 0.4, 1.1], [-1.35, 0.9, -0.2, 0.38, 0.9], [1.4, 0.9, 0.1, 0.38, 0.9]].map(([x, y, z, rx, ry], i) => (
            <Hoja key={i} pos={[x, y, z]} esc={[rx, ry, rx]} color={i % 2 ? PASTEL.menta : PASTEL.mentaOsc} />
          ))}
        </group>
      </group>

      {/* ---------- Libretas y vaso de lápices (izquierda) ---------- */}
      <group position={[-8.2, MESA_Y, 6.4]}>
        <Sombra pos={[0.3, 0.02, 0]} tam={[4, 3.2]} tex={texSombra} />
        <Caja size={[2.7, 0.3, 3.4]} pos={[0, 0.15, 0]} rot={[0, 0.15, 0]} color={PASTEL.lila} radio={0.08} />
        <Caja size={[2.5, 0.3, 3.2]} pos={[0, 0.45, 0]} rot={[0, -0.1, 0]} color={PASTEL.rosa} radio={0.08} />
        <Caja size={[2.3, 0.3, 3.0]} pos={[0, 0.75, 0]} rot={[0, 0.25, 0]} color={PASTEL.amarillo} radio={0.08} />
      </group>
      <group position={[-9.6, MESA_Y, 1.2]}>
        <Sombra pos={[0, 0.02, 0]} tam={[2.6, 2.6]} tex={texSombra} />
        <Cil r={0.7} rb={0.6} h={1.5} pos={[0, 0.75, 0]} color={PASTEL.cielo} />
        {[[-0.25, '#FF9CC4', 0.2], [0.05, '#FFE08A', -0.1], [0.3, '#8FD9B6', 0.15]].map(([x, c, r], i) => (
          <Cil key={i} r={0.07} h={1.5} pos={[x, 1.75, 0.05]} rot={[0, 0, r]} color={c} seg={8} />
        ))}
      </group>

      {/* ---------- Taza con vapor (derecha) ---------- */}
      <group position={[8.6, MESA_Y + 0.08, 6.6]}>
        <Sombra pos={[0.15, 0.0, 0]} tam={[2.8, 2.8]} tex={texSombra} />
        <Cil r={0.7} rb={0.62} h={1.4} pos={[0, 0.7, 0]} color={PASTEL.amarillo} />
        <Cil r={0.6} h={0.05} pos={[0, 1.36, 0]} color="#B98466" />
        <mesh position={[0.78, 0.72, 0]} rotation={[0, 0, 0]}><torusGeometry args={[0.32, 0.1, 8, 16]} /><Mat color={PASTEL.amarillo} /></mesh>
        {[0, 1, 2].map((i) => (
          <mesh key={i} position={[0, 1.6, 0]} ref={(el) => { vaporRef.current[i] = el; }}>
            <sphereGeometry args={[0.28, 12, 12]} />
            <meshBasicMaterial color="#FFFFFF" transparent opacity={0} depthWrite={false} toneMapped={false} />
          </mesh>
        ))}
      </group>

      {/* ---------- Lámpara de escritorio (derecha) ---------- */}
      <group position={[14.5, MESA_Y, -0.5]}>
        <Sombra pos={[0, 0.02, 0]} tam={[4.8, 4.8]} tex={texSombra} />
        <Cil r={1.2} rb={1.3} h={0.35} pos={[0, 0.18, 0]} color={PASTEL.lila} />
        <Cil r={0.14} h={3.6} pos={[0, 2.1, 0]} color={PASTEL.lila} />
        <Cil r={0.14} h={3.0} pos={[-0.9, 4.0, 0]} rot={[0, 0, 0.9]} color={PASTEL.lila} />
        <group position={[-2.05, 4.6, 0]} rotation={[0, 0, 0.5]}>
          <mesh position={[0, -0.5, 0]}>
            <coneGeometry args={[1.25, 1.5, 24, 1, true]} />
            <meshStandardMaterial color={PASTEL.rosa} side={THREE.DoubleSide} roughness={0.6} toneMapped={false} />
          </mesh>
          <mesh position={[0, -0.75, 0]}><sphereGeometry args={[0.38, 16, 16]} /><meshBasicMaterial color="#FFF0B8" toneMapped={false} /></mesh>
        </group>
      </group>

      {/* partículas de polvo flotando en la luz */}
      <Sparkles count={55} scale={[34, 16, 9]} position={[-3, 3, -1]} size={3.2} speed={0.25} opacity={0.65} color="#FFFFFF" />
    </group>
  );
};

/* ---------- LA PC ---------- */
const PcRetro = ({ tiempoRef }) => {
  const ledRef = useRef();
  const luzPantallaRef = useRef();
  const ultimoDibujo = useRef(-1);

  const texSombra = useMemo(() => crearTexturaSombra(), []);
  const geoPantalla = useMemo(() => crearGeoPantalla(5.0, 3.96, 0.32), []);
  const { ctx, tex } = useMemo(() => {
    const lienzo = document.createElement('canvas');
    lienzo.width = 640; lienzo.height = 512;
    const textura = new THREE.CanvasTexture(lienzo);
    textura.colorSpace = THREE.SRGBColorSpace;
    return { ctx: lienzo.getContext('2d'), tex: textura };
  }, []);
  const geoCable = useMemo(() => {
    const curva = new THREE.CatmullRomCurve3([
      new THREE.Vector3(0.4, 0.2, 5.0), new THREE.Vector3(0.9, 0.1, 4.2),
      new THREE.Vector3(0.3, 0.1, 3.6), new THREE.Vector3(0.0, 0.35, 3.3),
    ]);
    return new THREE.TubeGeometry(curva, 24, 0.07, 8, false);
  }, []);
  useEffect(() => () => { texSombra.dispose(); geoPantalla.dispose(); tex.dispose(); geoCable.dispose(); }, [texSombra, geoPantalla, tex, geoCable]);

  useFrame(() => {
    const t = tiempoRef.current;
    // Pantalla: se redibuja ~30 veces por segundo mientras la habitación es visible
    if (t <= T.viajeIni + 0.1 && t - ultimoDibujo.current >= 1 / 30) {
      ultimoDibujo.current = t;
      dibujarPantalla(ctx, t);
      tex.needsUpdate = true;
    }
    // LED que respira y luz azulada de la pantalla sobre el escritorio
    if (ledRef.current) ledRef.current.scale.setScalar(1 + 0.25 * Math.sin(t * 3));
    if (luzPantallaRef.current) {
      luzPantallaRef.current.intensity = 30 * easeOutCubic(clamp01((t - 0.55) / 0.7));
    }
  });

  const teclas = [];
  const filas = [[12, -3.15, -0.78], [11, -2.9, -0.2], [10, -2.65, 0.38]];
  const acentos = { '0-0': PASTEL.rosa, '0-11': PASTEL.lila, '1-0': PASTEL.durazno, '1-10': PASTEL.lila, '2-0': PASTEL.durazno, '2-9': PASTEL.menta };
  filas.forEach(([n, x0, z], f) => {
    for (let i = 0; i < n; i++) {
      teclas.push(
        <Caja key={`k${f}-${i}`} size={[0.46, 0.2, 0.46]} pos={[x0 + i * 0.57, 0.34, z]} color={acentos[`${f}-${i}`] || PASTEL.blanco} radio={0.08} suav={2} />
      );
    }
  });
  teclas.push(<Caja key="esp" size={[3.4, 0.2, 0.46]} pos={[0, 0.34, 0.96]} color={PASTEL.menta} radio={0.08} suav={2} />);
  teclas.push(<Caja key="alt1" size={[1.1, 0.2, 0.46]} pos={[-2.6, 0.34, 0.96]} color={PASTEL.durazno} radio={0.08} suav={2} />);
  teclas.push(<Caja key="alt2" size={[1.1, 0.2, 0.46]} pos={[2.6, 0.34, 0.96]} color={PASTEL.durazno} radio={0.08} suav={2} />);

  return (
    <group position={[0, MESA_Y, 0]}>
      {/* alfombrilla grande */}
      <Caja size={[19, 0.07, 8.2]} pos={[0, 0.035, 5.6]} color="#FFCFE2" radio={0.3} />
      <Sombra pos={[0, 0.085, 0.4]} tam={[11.5, 9.5]} op={0.55} tex={texSombra} />

      {/* Unidad base */}
      <Caja size={[8.4, 1.2, 6.6]} pos={[0, 0.6, 0]} color={PASTEL.crema} radio={0.4} />
      <Caja size={[8.5, 0.16, 6.7]} pos={[0, 0.9, 0]} color={PASTEL.lila} radio={0.07} />
      <Caja size={[2.6, 0.16, 0.1]} pos={[-2, 0.55, 3.3]} color="#AEB8DA" radio={0.05} />
      <Caja size={[2.6, 0.16, 0.1]} pos={[-2, 0.22, 3.3]} color="#AEB8DA" radio={0.05} />
      <Cil r={0.22} h={0.12} rot={[Math.PI / 2, 0, 0]} pos={[3.0, 0.55, 3.32]} color={PASTEL.rosa} />
      <Brillo r={0.09} pos={[3.0, 0.95, 3.34]} color="#7CF0B4" refObj={ledRef} />

      {/* Monitor */}
      <Caja size={[7.6, 6.0, 5.6]} pos={[0, 4.0, -0.5]} color={PASTEL.crema} radio={0.9} suav={4} />
      <Caja size={[5.4, 4.4, 2.2]} pos={[0, 4.0, -3.7]} color={PASTEL.crema} radio={0.7} suav={3} />
      <Caja size={[6.1, 4.9, 0.4]} pos={[0, 4.0, 2.3]} color={PASTEL.lila} radio={0.4} suav={4} />
      <Caja size={[5.5, 4.3, 0.1]} pos={[0, 4.0, 2.52]} color="#7C6FB8" radio={0.3} suav={4} />
      <mesh geometry={geoPantalla} position={[0, 4.0, 2.58]}>
        <meshBasicMaterial map={tex} toneMapped={false} />
      </mesh>
      {/* brillo de cristal sobre la pantalla */}
      <mesh position={[-1.3, 5.3, 2.6]} rotation={[0, 0, 0.6]}>
        <planeGeometry args={[1.8, 0.28]} />
        <meshBasicMaterial color="#FFFFFF" transparent opacity={0.1} depthWrite={false} toneMapped={false} />
      </mesh>
      <Caja size={[0.9, 0.14, 0.06]} pos={[0, 1.28, 2.34]} color={PASTEL.rosa} radio={0.04} />
      <Brillo r={0.08} pos={[2.6, 1.28, 2.36]} color="#7CF0B4" />

      {/* Maceta con cactus sobre el monitor */}
      <group position={[-2.5, 7.0, -0.6]}>
        <Cil r={0.5} rb={0.38} h={0.65} pos={[0, 0.33, 0]} color={PASTEL.rosa} />
        <Cil r={0.27} h={1.1} pos={[0, 1.15, 0]} color={PASTEL.mentaOsc} seg={16} />
        <Esfera r={0.27} pos={[0, 1.7, 0]} color={PASTEL.mentaOsc} />
        <Cil r={0.13} h={0.5} pos={[0.38, 1.1, 0]} rot={[0, 0, -0.5]} color={PASTEL.mentaOsc} seg={10} />
        <Esfera r={0.11} pos={[0, 1.95, 0]} color="#FF9CC4" />
      </group>

      {/* Teclado */}
      <group position={[0, 0.34, 6.0]} rotation={[0.1, 0, 0]}>
        <Caja size={[7.6, 0.5, 2.9]} pos={[0, 0, 0]} color={PASTEL.lilaSuave} radio={0.22} />
        {teclas}
      </group>
      <mesh geometry={geoCable}><meshStandardMaterial color="#B9A7F5" roughness={0.6} toneMapped={false} /></mesh>

      {/* Mouse */}
      <Caja size={[3.6, 0.08, 3.4]} pos={[6.6, 0.11, 6.0]} color={PASTEL.cielo} radio={0.3} />
      <Esfera r={0.55} pos={[6.6, 0.45, 6.0]} esc={[0.72, 0.42, 1.05]} color={PASTEL.lila} />
      <mesh position={[6.6, 0.64, 5.6]}><boxGeometry args={[0.03, 0.02, 0.42]} /><meshBasicMaterial color={PASTEL.lilaSuave} toneMapped={false} /></mesh>

      {/* luz azulada de la pantalla */}
      <pointLight ref={luzPantallaRef} position={[0, 4.0, 5.2]} intensity={0} distance={16} color="#BBD4FF" />
    </group>
  );
};

/* ============================================================================
1. EL TÚNEL
   ========================================================================== */
const NUM_PARTICULAS = 1200;
const OPACIDAD_TUNEL = 0.5;

const TunelEspiral = ({ tiempoRef }) => {
  const mallaRef = useRef();
  const materialRef = useRef();

  const particulas = useMemo(() => {
    const rand = crearRandom(7);
    const colores = ['#7C9CF0', '#B79CF5', '#6FD3C5', '#E2E8F0']; 
    return Array.from({ length: NUM_PARTICULAS }, (_, i) => {
      const t = i / NUM_PARTICULAS;
      const angulo = t * Math.PI * 60;
      const radio = 6.5 + rand() * 3.5;
      return {
        x: Math.cos(angulo) * radio,
        y: Math.sin(angulo) * radio,
        z: -t * LARGO_TUNEL,
        angulo,
        escala: 0.45 + rand() * 0.35,
        color: colores[i % colores.length],
      };
    });
  }, []);

  useLayoutEffect(() => {
    const malla = mallaRef.current;
    const dummy = new THREE.Object3D();
    const color = new THREE.Color();
    particulas.forEach((p, i) => {
      dummy.position.set(p.x, p.y, p.z);
      dummy.rotation.set(0, 0, p.angulo);
      dummy.scale.set(p.escala, p.escala, 1);
      dummy.updateMatrix();
      malla.setMatrixAt(i, dummy.matrix);
      malla.setColorAt(i, color.set(p.color));
    });
    malla.instanceMatrix.needsUpdate = true;
    if (malla.instanceColor) malla.instanceColor.needsUpdate = true;
  }, [particulas]);

  useFrame(() => {
    if (materialRef.current) {
      materialRef.current.opacity = OPACIDAD_TUNEL * easeOutCubic(clamp01((tiempoRef.current - T.viajeIni) / 1.0));
    }
  });

  return (
    <instancedMesh ref={mallaRef} args={[null, null, NUM_PARTICULAS]} frustumCulled={false}>
      <boxGeometry args={[0.5, 0.5, 12]} />
      <meshBasicMaterial ref={materialRef} transparent opacity={0} depthWrite={false} />
    </instancedMesh>
  );
};

/* ============================================================================
   1b. CÍRCULO DE LUZ AL FINAL DEL TÚNEL
   ========================================================================== */
const crearTexturaHalo = () => {
  const lienzo = document.createElement('canvas');
  lienzo.width = lienzo.height = 256;
  const ctx = lienzo.getContext('2d');
  const grad = ctx.createRadialGradient(128, 128, 0, 128, 128, 128);
  grad.addColorStop(0, 'rgba(255,255,255,1)');
  grad.addColorStop(0.35, 'rgba(255,255,255,0.45)');
  grad.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, 256, 256);
  const tex = new THREE.CanvasTexture(lienzo);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
};

const DiscoLuz = ({ tiempoRef }) => {
  const discoRef = useRef();
  const haloRef = useRef();
  const texturaHalo = useMemo(() => crearTexturaHalo(), []);
  useEffect(() => () => texturaHalo.dispose(), [texturaHalo]);

  useFrame(() => {
    const p = clamp01((tiempoRef.current - T.viajeIni) / (T.viajeFin - T.viajeIni));
    const radio = lerp(R_DISCO_INI, R_DISCO_FIN, Math.pow(p, 2.2)); 
    const aparece = easeOutCubic(clamp01((tiempoRef.current - T.viajeIni) / 1.4)); 
    
    if (discoRef.current) discoRef.current.scale.setScalar(radio);
    if (haloRef.current) {
      haloRef.current.scale.setScalar(radio * 6);
      haloRef.current.material.opacity = 0.7 * aparece;
    }
    if (discoRef.current) discoRef.current.material.opacity = aparece;
  });

  return (
    <group position={[0, 0, Z_DISCO]}>
      <sprite ref={haloRef} renderOrder={-2}>
        <spriteMaterial map={texturaHalo} transparent depthWrite={false} fog={false} toneMapped={false} />
      </sprite>
      <mesh ref={discoRef} renderOrder={-1}>
        <circleGeometry args={[1, 64]} />
        <meshBasicMaterial color="#FFFFFF" transparent opacity={0} depthWrite={false} fog={false} toneMapped={false} />
      </mesh>
    </group>
  );
};

/* ============================================================================
2. RAYOS RADIALES 
   ========================================================================== */
const crearGeometriaRayo = (colorHex) => {
  const SEMI = 0.14; 
  const estaciones = [
    { r: 1.5, alfa: 0 }, { r: 9, alfa: 1 },
    { r: 24, alfa: 0.8 }, { r: 48, alfa: 0 },
  ];
  const laterales = [
    { f: -1, alfa: 0 }, { f: -0.78, alfa: 1 },
    { f: 0.78, alfa: 1 }, { f: 1, alfa: 0 },
  ];
  const color = new THREE.Color(colorHex);
  const posiciones = [];
  const colores = [];

  estaciones.forEach((est) => {
    laterales.forEach((lat) => {
      const ang = SEMI * lat.f;
      posiciones.push(Math.sin(ang) * est.r, Math.cos(ang) * est.r, 0);
      colores.push(color.r, color.g, color.b, est.alfa * lat.alfa);
    });
  });

  const L = laterales.length;
  const indices = [];
  for (let s = 0; s < estaciones.length - 1; s++) {
    for (let l = 0; l < L - 1; l++) {
      const a = s * L + l, b = a + 1, c = a + L, d = c + 1;
      indices.push(a, c, b, b, c, d);
    }
  }

  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.Float32BufferAttribute(posiciones, 3));
  geo.setAttribute('color', new THREE.Float32BufferAttribute(colores, 4));
  geo.setIndex(indices);
  return geo;
};

const NUM_RAYOS = 12;

const RayosRadiales = ({ intensidadRef }) => {
  const grupoRef = useRef();
  const geoAzul = useMemo(() => crearGeometriaRayo('#93A5F5'), []);
  const geoVioleta = useMemo(() => crearGeometriaRayo('#C4B5FD'), []);
  const [matAzul, matVioleta] = useMemo(() => {
    const opciones = { vertexColors: true, transparent: true, opacity: 0, side: THREE.DoubleSide, depthWrite: false, fog: false, toneMapped: false };
    return [new THREE.MeshBasicMaterial(opciones), new THREE.MeshBasicMaterial(opciones)];
  }, []);

  useEffect(() => () => {
    geoAzul.dispose(); geoVioleta.dispose(); matAzul.dispose(); matVioleta.dispose();
  }, [geoAzul, geoVioleta, matAzul, matVioleta]);

  useFrame((_, delta) => {
    const k = intensidadRef.current;
    const g = grupoRef.current;
    if (!g) return;
    g.visible = k > 0.001;
    g.scale.setScalar(0.75 + 0.25 * k);           
    g.rotation.z -= 0.07 * Math.min(delta, 0.05); 
    matAzul.opacity = 0.5 * k;
    matVioleta.opacity = 0.4 * k;
  });

  return (
    <group ref={grupoRef} position={[0, 0, -2.5]} visible={false}>
      {Array.from({ length: NUM_RAYOS }).map((_, i) => {
        const par = i % 2 === 0;
        return (
          <mesh
            key={i}
            geometry={par ? geoAzul : geoVioleta}
            material={par ? matAzul : matVioleta}
            rotation={[0, 0, (i / NUM_RAYOS) * Math.PI * 2]}
          />
        );
      })}
    </group>
  );
};

/* ============================================================================
3. EL MODELO 3D DEL PROCESADOR 
   ========================================================================== */
const ProcesadorCartoon = () => {
  const generarPines = () => {
    const pines = [];
    const offsets = [-3, -1, 1, 3];

    const matOro = <meshStandardMaterial color="#F2C14E" roughness={0.25} metalness={0.7} />;
    const geomCapsula = <capsuleGeometry args={[0.5, 1.2, 4, 16]} />;

    offsets.forEach((x, i) => {
      pines.push(<mesh key={`t${i}`} position={[x, 4.8, -0.5]} rotation={[Math.PI / 8, 0, 0]}>{geomCapsula}{matOro}</mesh>);
      pines.push(<mesh key={`b${i}`} position={[x, -4.8, -0.5]} rotation={[-Math.PI / 8, 0, 0]}>{geomCapsula}{matOro}</mesh>);
    });
    offsets.forEach((y, i) => {
      pines.push(<mesh key={`l${i}`} position={[-4.8, y, -0.5]} rotation={[0, -Math.PI / 8, Math.PI / 2]}>{geomCapsula}{matOro}</mesh>);
      pines.push(<mesh key={`r${i}`} position={[4.8, y, -0.5]} rotation={[0, Math.PI / 8, Math.PI / 2]}>{geomCapsula}{matOro}</mesh>);
    });

    return pines;
  };

  return (
    <group>
      <RoundedBox args={[10, 10, 2]} radius={1} smoothness={4} position={[0, 0, 0]}>
        <meshStandardMaterial color="#0F172A" roughness={0.4} metalness={0.7} />
      </RoundedBox>

      <RoundedBox args={[7.5, 7.5, 0.8]} radius={0.8} smoothness={4} position={[0, 0, 1]}>
        <meshStandardMaterial color="#F8FAFC" roughness={0.1} metalness={0.1} />
      </RoundedBox>

      {[[-2.5, 2.5], [2.5, 2.5], [-2.5, -2.5], [2.5, -2.5]].map((pos, i) => (
        <mesh key={`dot${i}`} position={[pos[0], pos[1], 1.45]}>
          <cylinderGeometry args={[0.3, 0.3, 0.1, 16]} />
          <meshStandardMaterial color="#0F172A" roughness={0.5} />
        </mesh>
      ))}

      <Suspense fallback={null}>
        <Text position={[0, 0.5, 1.5]} fontSize={1.6} color="#0F172A" fontWeight="900" letterSpacing={0.05} font={FUENTE_TEXTO}>
          MIPS-32
        </Text>
      </Suspense>
      <Suspense fallback={null}>
        <Text position={[0, -1.2, 1.5]} fontSize={0.7} color="#64748B" fontWeight="bold" font={FUENTE_TEXTO}>
          PROCESSOR
        </Text>
      </Suspense>

      {generarPines()}
    </group>
  );
};

/* ============================================================================
4. EL DIRECTOR DE ESCENA
   ========================================================================== */
const POS_PROC_INICIAL = [0, -24, 0];
const ROT_PROC_INICIAL = [Math.PI, Math.PI * 1.5, 0];

const DirectorEscena = ({ onComplete, flashRef, oscuroRef }) => {
  const tiempo = useRef(0);
  const cambioHecho = useRef(false);
  const completado = useRef(false);
  const intensidadRayos = useRef(0);
  const procesadorRef = useRef();
  const faroRef = useRef();
  const salaRef = useRef();
  const lucesGlobales = useRef(null);

  const onCompleteRef = useRef(onComplete);
  useEffect(() => { onCompleteRef.current = onComplete; }, [onComplete]);

  const [faseEscena, setFaseEscena] = useState('pc_viaje'); 

  useFrame((state, delta) => {
    tiempo.current += Math.min(delta, 0.05); 
    const t = tiempo.current;
    const cam = state.camera;

    if (faroRef.current) {
      faroRef.current.position.set(cam.position.x, cam.position.y, cam.position.z - 5);
    }

    /* ---- LUCES GLOBALES: en la habitación mandan las luces propias de la sala ---- */
    if (!lucesGlobales.current) {
      lucesGlobales.current = state.scene.children
        .filter((o) => o.isAmbientLight || o.isDirectionalLight)
        .map((luz) => ({ luz, original: luz.intensity }));
    }
    const enSala = t < T.viajeIni;
    lucesGlobales.current.forEach(({ luz, original }) => { luz.intensity = enSala ? 0 : original; });
    if (faroRef.current) faroRef.current.visible = !enSala; // el faro violeta es del túnel

    /* ---- CÁMARA ---- */
    if (t < T.zoomIni) {
      // llegada suave: se acerca un poco con una deriva lenta que se apaga antes del zoom
      const e = easeOutCubic(clamp01(t / T.zoomIni));
      const deriva = 1 - easeInOutSine(clamp01((t - 2.2) / (T.zoomIni - 2.2)));
      cam.position.set(
        Math.sin(t * 0.5) * 0.9 * deriva,
        lerp(Y_CAM_PC + 1.2, Y_CAM_PC, e),
        lerp(Z_CAM_PC + 4, Z_CAM_PC, e)
      );
      cam.rotation.z = 0;
    }
    else if (t < T.viajeIni) {
      // el zoom frena suave al llegar a la pantalla (sin tirón al empezar el túnel)
      const p = easeInOutSine(clamp01((t - T.zoomIni) / T.zoomDur));
      cam.position.set(0, lerp(Y_CAM_PC, Y_PANTALLA, p), lerp(Z_CAM_PC, Z_PANTALLA, p));
    }
    else if (t < T.viajeFin) {
      const p = easeInOutSine(clamp01((t - T.viajeIni) / (T.viajeFin - T.viajeIni)));
      cam.position.z = lerp(Z_INICIO_TUNEL, Z_LLEGADA, p);

      const amort = 1 - easeInOutSine(clamp01((t - T.viajeIni - 1) / (T.viajeFin - T.viajeIni - 1)));
      cam.rotation.z = Math.sin(t * 0.9) * 0.06 * amort;
      cam.position.x = Math.sin(t * 0.6) * 0.3 * amort;
      cam.position.y = Math.cos(t * 0.5) * 0.2 * amort;
    } else if (t < T.inmIni) {
      cam.position.set(0, 0, Z_LLEGADA);
      cam.rotation.z = 0;
    } else {
      const p = easeInCubic(clamp01((t - T.inmIni) / T.inmDur));
      cam.position.z = lerp(Z_LLEGADA, Z_FIN, p);
    }

    /* ---- DESTELLO (capa HTML) ---- */
    let opacidadFlash = 0;
    if (t < T.viajeFin) {
      opacidadFlash = easeInOutSine(clamp01((t - T.flashIni) / (T.viajeFin - T.flashIni)));
    } else {
      opacidadFlash = 1 - easeOutCubic(clamp01((t - T.viajeFin - 0.15) / 1.5));
    }
    // aparición inicial: la habitación emerge desde el color claro del simulador
    opacidadFlash = Math.max(opacidadFlash, t < T.viajeIni ? 1 - easeOutCubic(clamp01(t / 0.9)) : 0);
    if (flashRef.current) flashRef.current.style.opacity = String(opacidadFlash);

    /* ---- OSCURECIMIENTO: la pantalla se funde a oscuro y nace el túnel ---- */
    let opacidadOscuro = 0;
    if (t < T.viajeIni) {
      opacidadOscuro = easeInOutSine(clamp01((t - (T.viajeIni - T.oscuroIn)) / T.oscuroIn));
    } else {
      opacidadOscuro = 1 - easeInOutSine(clamp01((t - T.viajeIni) / T.oscuroOut));
    }
    if (oscuroRef.current) oscuroRef.current.style.opacity = String(opacidadOscuro);

    // la habitación desaparece justo cuando el oscuro es total 
    if (salaRef.current) salaRef.current.visible = t < T.viajeIni;

    /* ---- TRANSICIÓN DE COLOR DE FONDO ---- */
    if (faseEscena === 'pc_viaje' && t >= T.viajeIni && t < T.viajeFin) {
       state.scene.background.set(COLOR_OSCURO);
       if (state.scene.fog) { 
           state.scene.fog.color.set(COLOR_OSCURO); 
           state.scene.fog.far = 80; 
       }
    }
    if (faseEscena === 'pc_viaje' && t >= T.viajeFin) {
      cambioHecho.current = true;
      state.scene.background.set(COLOR_CLARO);
      if (state.scene.fog) {
        state.scene.fog.color.set(COLOR_CLARO);
        state.scene.fog.far = 150;
      }
      setFaseEscena('procesador');
    }

    /* ---- PROCESADOR ---- */
    if (procesadorRef.current) {
      const e = easeOutQuart(clamp01((t - T.procIni) / T.procDur));
      procesadorRef.current.position.y = POS_PROC_INICIAL[1] * (1 - e);
      procesadorRef.current.rotation.x = ROT_PROC_INICIAL[0] * (1 - e);
      procesadorRef.current.rotation.y = ROT_PROC_INICIAL[1] * (1 - e);
    }

    /* ---- RAYOS ---- */
    const entrada = easeOutCubic(clamp01((t - T.rayosIni) / T.rayosDur));
    const salida = 1 - easeInOutSine(clamp01((t - T.inmIni) / (T.inmDur * 0.8)));
    intensidadRayos.current = entrada * salida;

    /* ---- FIN ---- */
    if (!completado.current && t >= T.inmIni + T.inmDur) {
      completado.current = true;
      onCompleteRef.current?.();
    }
  });

  return (
    <>
      <pointLight ref={faroRef} intensity={3} color="#C084FC" distance={40} />

      {faseEscena === 'pc_viaje' && (
        <>
          <group ref={salaRef}>
            <EntornoHabitacion tiempoRef={tiempo} />
            <PcRetro tiempoRef={tiempo} />
          </group>
          <DiscoLuz tiempoRef={tiempo} />
          <TunelEspiral tiempoRef={tiempo} />
        </>
      )}

      {faseEscena === 'procesador' && (
        <group position={[0, 0, -525]}>
          <group ref={procesadorRef} position={POS_PROC_INICIAL} rotation={ROT_PROC_INICIAL}>
            <Float speed={1.6} rotationIntensity={0.08} floatIntensity={0.18}>
              <ProcesadorCartoon />
            </Float>
          </group>
          <RayosRadiales intensidadRef={intensidadRayos} />
        </group>
      )}
    </>
  );
};

/* ============================================================================
5. COMPONENTE PRINCIPAL
========================================================================== */
export default function CinematicaIntro({ onAnimationComplete, fase }) {
  const flashRef = useRef();
  const oscuroRef = useRef();

  if (fase !== 'cinematica') return null;

  return (
    <div className="absolute inset-0 z-30" style={{ background: COLOR_OSCURO }}>
      <Canvas camera={{ position: [0, 0, Z_CAM_PC], fov: 75 }} dpr={[1, 2]}>
        
        {/* Usamos el color claro al inicio para la habitación */}
        <color attach="background" args={[COLOR_HABITACION]} />
        
        {/* ¡NIEBLA ARREGLADA! 'far' en 80 para que la habitación luzca súper limpia y nítida */}
        <fog attach="fog" args={[COLOR_HABITACION, 15, 80]} />

        <ambientLight intensity={1.5} />
        <directionalLight position={[5, 10, 5]} intensity={2.5} />

        <DirectorEscena onComplete={onAnimationComplete} flashRef={flashRef} oscuroRef={oscuroRef} />
      </Canvas>

      {/* Capa oscura: puente entre la pantalla de la PC y el túnel */}
      <div
        ref={oscuroRef}
        className="absolute inset-0 pointer-events-none"
        style={{ background: COLOR_OSCURO, opacity: 0 }}
      />

      <div
        ref={flashRef}
        className="absolute inset-0 pointer-events-none"
        style={{ background: COLOR_CLARO, opacity: 0 }}
      />
    </div>
  );
}