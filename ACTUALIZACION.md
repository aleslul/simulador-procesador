# Actualización del Simulador MIPS-32 (Antes vs. Ahora)

Este documento resume, en lenguaje sencillo, todas las mejoras incorporadas en esta nueva versión del **Simulador MIPS-32** respecto a la versión anterior, tanto en el motor de simulación (backend Java / Spring Boot) como en la interfaz interactiva (frontend React).

---

## Resumen rápido: Antes vs. Ahora

| Área | Versión anterior | Nueva versión |
| :--- | :--- | :--- |
| **Modos de ejecución** | 2 modos (`Secuencial` y `Pipeline`) | **4 modos reales:** `Monociclo`, `Multiciclo` (3–5 ciclos), `Secuencial` y `Pipeline` |
| **Unidad de control** | `Microprogramada` era solo una etiqueta de texto | **ROM microprogramada real** con microinstrucciones, micro-PC (`uPC`), secuenciador e impacto real en ciclos |
| **Memoria y Caché** | Memoria plana pequeña (máx. 1024 palabras), sin caché | **Caché L1 de instrucciones y datos** (directa/asociativa, LRU/FIFO, Write-Through/Write-Back) + **mapa MIPS real** (`.text`, `.data`, pila `$sp`, Little-Endian) |
| **Instrucciones (ISA)** | 12 instrucciones básicas | **40+ instrucciones MIPS-32** (shifts, lógicas, `JAL`/`JR`, bytes/medias palabras, `MULT`/`DIV`, `SYSCALL`) + pseudo-instrucciones y directivas estándar |
| **Predicción de saltos** | 4 políticas con tabla ilimitada y sin BTB | **7 políticas** (añade `gshare`, `correlacionado` y `torneo`) con tabla finita (aliasing), **BTB en IF** y **Branch Delay Slot** opcional |
| **Depuración** | Solo avanzar paso a paso, ejecutar todo y reiniciar | **Paso atrás**, **Ir al ciclo N**, **Breakpoints por PC**, **Watchpoints** de registro/memoria y **Autoplay** con velocidad |
| **Entrada de código** | Solo ejemplos fijos y 1 operación simple | **Editor MIPS integrado** con resaltado de sintaxis, autocompletado y errores marcados por línea |
| **Comparativa y exportación** | 6 escenarios fijos, sin exportar | **Escenarios personalizables** con tiempo de CPU en `ns` + **exportación a CSV, PNG y PDF** |
| **Rendimiento y carga** | Reconstrucción completa en cada ciclo; bundle inicial de 1.48 MB | Motor optimizado sin costo O(n²); **bundle inicial reducido en 70%** (444 kB) con carga diferida de la escena 3D |
| **Pruebas automatizadas** | Solo 1 test vacío (`contextLoads`) | **45 pruebas automatizadas** (39 JUnit en backend + 6 Vitest en frontend) |

---

## 1. Errores corregidos (mayor exactitud y confiabilidad)

En la versión anterior existían varios fallos silenciosos que podían confundir al estudiar riesgos del pipeline. Todos fueron corregidos y cubiertos con pruebas:

- **Lecturas obsoletas con `escrituraMediaCiclo=false`:** Antes, una instrucción a distancia 3 podía leer un registro viejo si el banco de registros no escribía a medio ciclo. Ahora la unidad de forwarding realiza un **bypass realista `MEM/WB → ID`** (incluyendo saltos `BEQ`/`BNE` resueltos en ID).
- **Forwarding indebido desde `LW`:** Antes, si se desactivaba la detección de riesgos con forwarding encendido, un `LW` en `EX/MEM` adelantaba su dirección de memoria como si fuera el dato cargado. Ahora el forwarding ignora instrucciones `memRead` en `EX/MEM`.
- **Avisos visibles cuando no hay protección de riesgos (modo observación):** Antes, apagar forwarding y detección de riesgos daba resultados erróneos en silencio. Ahora el simulador deja pasar el error (para fines didácticos), pero avisa claramente en el log: `"RAW no resuelto: se leyó un valor obsoleto..."`.
- **Flushes y diagrama sincronizados:** El contador de `flushesTotales` ahora coincide exactamente 1 a 1 con las celdas `FLUSH` dibujadas en el diagrama espacio-tiempo.
- **Excepciones precisas:** Si ocurre un fallo en `MEM` (por ejemplo, una dirección no alineada) o un overflow aritmético en `EX`, se detecta antes de modificar registros o avanzar el reloj, evitando que una instrucción del mismo ciclo corrompa el estado.
- **Modo secuencial (`SIN_PIPELINE`) limpio:** Ahora muestra las señales de control decodificadas durante la etapa `ID` y termina sin restar ciclos artificialmente.
- **Ensamblador más tolerante y claro:**
  - Acepta espacios en memoria como `LW $t0, 4 ($s0)`.
  - Acepta constantes hexadecimales de 32 bits como `0xFFFFFFFF` y `0x80000000`.
  - Interpreta números con cero inicial (como `010`) como **decimal (`10`)**, no como octal (`8`).
  - Reporta **todos los errores del archivo** con su número de línea, en lugar de detenerse en el primero.
  - Rechaza con error explícito si se pide un ejemplo inexistente.
- **Sesiones independientes y mejor rendimiento:**
  - Crear sesiones ya no sobrescribe globalmente la sesión `"default"` (a menos que se indique `?usarComoDefault=true`), evitando que dos pestañas o usuarios se pisen.
  - Se eliminaron las pausas artificiales de 150 ms en el frontend.
  - `ejecutarTodo` y `comparar` ya no reconstruyen todo el DTO y el diagrama en cada ciclo intermedio, y la comparativa respeta la configuración elegida por el usuario.

---

## 2. Procesador más realista

- **Cuatro arquitecturas para comparar:**
  1. **Monociclo:** Ejecuta cada instrucción en 1 ciclo largo (`10 ns`, CPI = 1.0).
  2. **Multiciclo real:** Cada instrucción usa los ciclos que realmente necesita (saltos: **3 ciclos**, ALU / `SW`: **4 ciclos**, `LW`: **5 ciclos**).
  3. **Secuencial (`SIN_PIPELINE`):** 5 ciclos fijos por instrucción.
  4. **Pipeline 5 etapas:** Ejecución solapada con forwarding, detección de riesgos y predicción.
- **Control microprogramado de verdad:** Al seleccionar `MICROPROGRAMADA`, el procesador usa una **ROM de control (`MemoriaControlRom`)** con microinstrucciones, micro-PC (`uPC`), secuenciador (`SEQ`, `DISPATCH_1`, `DISPATCH_2`, `FETCH`) y penalización real en ciclos y periodo de reloj.
- **Caché L1 de instrucciones y datos:** Configurable en tamaño total, tamaño de bloque, asociatividad (mapeo directo o asociativa por conjuntos), política de reemplazo (`LRU` o `FIFO`), política de escritura (`Write-Through` o `Write-Back`) y ciclos de penalización por fallo. Los fallos introducen stalls reales en `IF` y `MEM` (visibles como `CACHE` en el diagrama).
- **Predicción avanzada y BTB:** Se agregó una **Branch Target Buffer (BTB)** para predecir destinos en `IF` sin "espiar" la instrucción antes de decodificarla, tablas finitas con aliasing real y tres predictores modernos: **gshare**, **correlacionado** y **torneo**.
- **Optimizaciones reales del pipeline:**
  - **Forwarding `MEM → MEM`:** Permite ejecutar `LW` seguido inmediatamente de `SW` del mismo registro sin insertar burbuja.
  - **Branch Delay Slot:** Opción para ejecutar la instrucción en la ranura de retardo sin hacer flush.
  - **Decodificación binaria real de 32 bits:** El procesador puede cargar programas escritos directamente en hexadecimal (`0x2008000A`, etc.) y desensamblarlos.
  - **Memoria unificada Von Neumann y mapa estándar:** `.text` en `0x00400000`, `.data` en `0x10010000`, `$gp` y `$sp` inicializados automáticamente, manteniendo compatibilidad total con los ejemplos anteriores (`.DATO` / `.REG`).
  - **Coprocesador CP0 y overflow:** `ADD`, `ADDI` y `SUB` disparan excepción precisa de overflow registrando `EPC` y `Cause` en CP0 (mientras `ADDU`/`ADDIU`/`SUBU` operan sin trampa, igual que en MIPS real).

---

## 3. ISA ampliada y ensamblador estándar

Además de las 12 instrucciones originales, ahora el simulador soporta:

- **Desplazamientos:** `SLL`, `SRL`, `SRA`.
- **Aritméticas y lógicas:** `ADDU`, `SUBU`, `ADDIU`, `XOR`, `NOR`, `ANDI`, `ORI`, `XORI`, `LUI`, `SLTI`, `SLTU`.
- **Saltos y llamadas a funciones:** `JAL`, `JR`, `JALR`, `BLEZ`, `BGTZ`, `BLTZ`, `BGEZ` (incluyendo un nuevo ejemplo de **factorial recursivo con pila**: `FUNCION_PILA_FACTORIAL`).
- **Memoria por bytes y medias palabras (Little-Endian):** `LB`, `LBU`, `SB`, `LH`, `LHU`, `SH`.
- **Multiplicación y división multiciclo:** `MULT`, `DIV`, `MFHI`, `MFLO` con registros `HI`/`LO` y una unidad funcional de latencia variable que genera stalls reales.
- **Llamadas al sistema (`SYSCALL`):** Imprimir enteros (`1`), cadenas (`4`), caracteres (`11`) y terminar limpiamente (`10`/`17`), con consola visible en el panel de estado.
- **Pseudo-instrucciones:** `LI`, `MOVE`, `LA`, `BLT`, `BGT`, `BLE`, `BGE`.
- **Directivas estándar MIPS:** `.text`, `.data`, `.word`, `.space`, `.asciiz`, `.globl` (sin perder `.DATO` ni `.REG`).

---

## 4. Mejoras en la interfaz web (Frontend)

- **Autoplay (Play / Pausa / Velocidad):** Ejecuta el programa ciclo a ciclo automáticamente a `0.5x`, `1x`, `2x` o `5x` y se detiene al finalizar o al tocar un breakpoint.
- **Herramientas de depuración:** Botón **Paso Atrás** (usando snapshots instantáneos), campo **Ir al ciclo N**, configuración de **Breakpoints por PC** y **Watchpoints de registros**.
- **Editor de código MIPS integrado:** Nueva pestaña **Editor** con numeración de líneas, resaltado de sintaxis, autocompletado con `Tab` para instrucciones/registros/directivas y lista detallada de errores por línea.
- **Panel de Estado ampliado:** Muestra registros `HI`/`LO`, memoria segmentada (`.data`/pila), estadísticas de **I-Cache / D-Cache**, estado de la **ROM Microprogramada (`uPC`)**, registros **CP0**, tiempo de CPU y **consola `SYSCALL`**.
- **Comparativa personalizable y tiempo real de CPU:** Permite elegir qué arquitecturas comparar (`Monociclo`, `Multiciclo`, `Microprogramada`, `Pipeline + BTB + gshare`, `Pipeline + Caché L1`), mostrando periodo de reloj y tiempo total en nanosegundos (`ns`).
- **Exportación de resultados:** Tanto el diagrama espacio-tiempo como la tabla comparativa se pueden exportar con un clic a **CSV**, **PNG** o **PDF**.
- **Carga más rápida y mejor accesibilidad:** La escena 3D (`CinematicaIntro`) se carga de forma diferida (`React.lazy`), reduciendo el JavaScript inicial de **1 484 kB a 444 kB**, se agregó un botón directo para saltar la intro desde el menú y se mejoraron contraste, etiquetas ARIA y cierre con tecla `Escape`.

---

## 5. Organización interna y pruebas

- El antiguo `ProcesadorMips` monolítico se dividió en componentes especializados (`Alu`, `UnidadControl`, `UnidadControlCableada`, `UnidadControlMicroprogramada`, `ForwardingUnit`, `HazardDetectionUnit`, `BranchTargetBuffer`, `Cache`, `UnidadMulDiv`, `CoprocesadorCp0` y `DecodificadorMips`) reemplazando cadenas mágicas por enums y objetos tipados.
- Se crearon **39 pruebas JUnit 5** en backend (incluyendo verificación contra resultados esperados de **MARS/SPIM**) y **6 pruebas Vitest** en frontend.

---

## Cómo ejecutar y probar esta versión en tu laptop

### 1. Backend (Puerto 8080)
```bash
cd backend
mvn spring-boot:run
```
Para correr las 39 pruebas unitarias del backend:
```bash
cd backend
mvn test
```

### 2. Frontend (Puerto 5173)
En otra terminal:
```bash
cd frontend
npm run dev
```
*(Opcional)* Si el backend corre en otra URL, define `VITE_API_URL` en un archivo `frontend/.env`.

Para correr las pruebas y compilación del frontend:
```bash
cd frontend
npm test
npm run build
```
