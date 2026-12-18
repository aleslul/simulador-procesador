/**
 * Utilidades de exportación del diagrama espacio-tiempo y tabla comparativa a CSV, PNG y PDF (4.7).
 */

function escaparCSV(valor) {
  const s = valor == null ? '' : String(valor);
  if (s.includes(',') || s.includes('"') || s.includes('\n')) {
    return `"${s.replaceAll('"', '""')}"`;
  }
  return s;
}

function descargarBlob(blob, nombreArchivo) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = nombreArchivo;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

export function generarCSV(encabezados, filas) {
  const lineas = [
    encabezados.map(escaparCSV).join(','),
    ...filas.map((f) => f.map(escaparCSV).join(',')),
  ];
  return lineas.join('\n');
}

export function exportarCSV(encabezados, filas, nombreArchivo) {
  const contenido = '\uFEFF' + generarCSV(encabezados, filas);
  descargarBlob(new Blob([contenido], { type: 'text/csv;charset=utf-8;' }), nombreArchivo);
}

export function exportarTablaPNG(titulo, encabezados, filas, nombreArchivo) {
  const padX = 14;
  const altoFila = 30;
  const altoCabecera = 36;
  const altoTitulo = 44;
  const anchos = encabezados.map((h, idx) => {
    let maxLen = String(h).length;
    filas.forEach((f) => {
      const len = String(f[idx] ?? '').length;
      if (len > maxLen) maxLen = len;
    });
    return Math.max(54, Math.min(260, maxLen * 8 + padX * 2));
  });

  const anchoTotal = anchos.reduce((a, b) => a + b, 0) + 32;
  const altoTotal = altoTitulo + altoCabecera + filas.length * altoFila + 24;

  const canvas = document.createElement('canvas');
  const dpr = window.devicePixelRatio || 2;
  canvas.width = anchoTotal * dpr;
  canvas.height = altoTotal * dpr;
  const ctx = canvas.getContext('2d');
  ctx.scale(dpr, dpr);

  ctx.fillStyle = '#ffffff';
  ctx.fillRect(0, 0, anchoTotal, altoTotal);

  ctx.fillStyle = '#1e293b';
  ctx.font = 'bold 16px system-ui, sans-serif';
  ctx.fillText(titulo, 16, 28);

  const startY = altoTitulo;
  let x = 16;
  ctx.fillStyle = '#f1f5f9';
  ctx.fillRect(x, startY, anchoTotal - 32, altoCabecera);

  ctx.font = 'bold 12px monospace';
  ctx.fillStyle = '#334155';
  encabezados.forEach((h, i) => {
    ctx.fillText(String(h), x + 8, startY + 22);
    x += anchos[i];
  });

  const coloresEtapa = {
    IF: '#365f9c',
    ID: '#6a4c8a',
    EX: '#1a7f6f',
    MEM: '#9c5a24',
    WB: '#3b5372',
    STALL: '#d64550',
    FLUSH: '#db2777',
    CACHE: '#d97706',
    SC: '#0f766e',
    UROM: '#4f46e5',
  };

  filas.forEach((fila, rowIdx) => {
    const y = startY + altoCabecera + rowIdx * altoFila;
    ctx.fillStyle = rowIdx % 2 === 0 ? '#ffffff' : '#f8fafc';
    ctx.fillRect(16, y, anchoTotal - 32, altoFila);
    ctx.strokeStyle = '#e2e8f0';
    ctx.beginPath();
    ctx.moveTo(16, y + altoFila);
    ctx.lineTo(anchoTotal - 16, y + altoFila);
    ctx.stroke();

    let cx = 16;
    fila.forEach((celda, colIdx) => {
      const txt = celda == null ? '' : String(celda);
      const clave = txt.toUpperCase().trim();
      if (colIdx > 0 && coloresEtapa[clave]) {
        ctx.fillStyle = coloresEtapa[clave];
        ctx.fillRect(cx + 4, y + 4, anchos[colIdx] - 8, altoFila - 8);
        ctx.fillStyle = '#ffffff';
        ctx.font = 'bold 11px monospace';
        ctx.fillText(txt, cx + 10, y + 19);
      } else {
        ctx.fillStyle = '#334155';
        ctx.font = colIdx === 0 ? 'bold 12px monospace' : '12px monospace';
        ctx.fillText(txt.slice(0, 32), cx + 8, y + 19);
      }
      cx += anchos[colIdx];
    });
  });

  canvas.toBlob((blob) => {
    if (blob) descargarBlob(blob, nombreArchivo);
  }, 'image/png');
}

export function exportarTablaPDF(titulo, encabezados, filas) {
  const win = window.open('', '_blank', 'width=1100,height=750');
  if (!win) return;
  const escaparHtml = (v) =>
    String(v ?? '')
      .replaceAll('&', '&amp;')
      .replaceAll('<', '&lt;')
      .replaceAll('>', '&gt;');

  const html = `<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8" />
<title>${escaparHtml(titulo)}</title>
<style>
  body { font-family: system-ui, sans-serif; padding: 20px; color: #0f172a; }
  h1 { font-size: 18px; margin: 0 0 12px; }
  table { border-collapse: collapse; width: 100%; font-size: 11px; font-family: monospace; }
  th, td { border: 1px solid #cbd5e1; padding: 5px 7px; text-align: center; }
  th { background: #f1f5f9; font-weight: bold; }
  td:first-child, th:first-child { text-align: left; }
  @media print { @page { size: landscape; margin: 10mm; } }
</style>
</head>
<body>
  <h1>${escaparHtml(titulo)}</h1>
  <table>
    <thead><tr>${encabezados.map((h) => `<th>${escaparHtml(h)}</th>`).join('')}</tr></thead>
    <tbody>
      ${filas.map((f) => `<tr>${f.map((c) => `<td>${escaparHtml(c)}</td>`).join('')}</tr>`).join('')}
    </tbody>
  </table>
</body>
</html>`;
  win.document.open();
  win.document.write(html);
  win.document.close();
  win.focus();
  win.print();
}
