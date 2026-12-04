# Simulador de Procesador MIPS-32 con Pipeline de 5 Etapas (RA3)

Simulador interactivo cliente-servidor que modela ciclo a ciclo un procesador **MIPS-32**, su *datapath*, señales de control, pipeline de 5 etapas (**IF, ID, EX, MEM, WB**), ejecución secuencial (`SIN_PIPELINE`), diagrama espacio-tiempo y técnicas de optimización frente a riesgos (*hazards*).

## Estructura del Repositorio

```text
├── backend/          # API REST y motor de simulación MIPS-32 (Java 17 + Spring Boot)
├── frontend/         # Interfaz web interactiva con React, Tailwind CSS, Framer Motion y 3D
├── .gitignore        # Exclusiones del monorepo
└── README.md         # Documentación general
```

## Características del Backend

* **ISA MIPS-32:** Soporta 12 instrucciones (`ADD`, `SUB`, `AND`, `OR`, `SLT`, `ADDI`, `LW`, `SW`, `BEQ`, `BNE`, `J`, `NOP`) y directivas de ensamblador `.DATO <dirBytes> <valor>` y `.REG <$reg> <valor>`.
* **Datapath y Registros:** Banco de 32 registros (`$zero`–`$ra`), memoria de datos alineada a palabras de 4 bytes, ALU y registros de segmentación (`IF/ID`, `ID/EX`, `EX/MEM`, `MEM/WB`).
* **Unidad de Control:** Genera las señales `RegDst`, `ALUSrc`, `MemtoReg`, `RegWrite`, `MemRead`, `MemWrite`, `Branch`, `Jump`, `ALUOp` y `ALUControl`. Configurable entre `CABLEADA` (Hardwired) y `MICROPROGRAMADA`.
* **Modos de Ejecución:** `SIN_PIPELINE` (secuencial, 5 ciclos por instrucción) y `PIPELINE` (5 etapas en paralelo con matriz para diagrama espacio-tiempo).
* **Riesgos y Optimizaciones Configurables:**
  * **Forwarding:** Adelantamiento `EX/MEM -> ALU` y `MEM/WB -> ALU` (`ForwardA`, `ForwardB`).
  * **Detección de Riesgos (Stalls):** Burbujas en *Load-Use*, dependencias RAW sin forwarding y riesgos estructurales al activar `memoriaUnificada`.
  * **Predicción de Saltos:** Políticas `SIEMPRE_NO_TOMADO`, `SIEMPRE_TOMADO`, `DINAMICA_1BIT` y `DINAMICA_2BIT`, con resolución configurable en etapa `EX` o `ID` y vaciado (*flush*) ante fallos de predicción.

## Características del Frontend

* **Introducción 3D y Menú Principal:** Escena de entrada con Three.js / React Three Fiber (`CinematicaIntro.jsx`) y configuración inicial del programa base y modo de ejecución.
* **Datapath Interactivo (`DatapathCanvas.jsx`):** Visualización de componentes, señales de datos, control, *forwarding* y alertas de *stall* / *flush* ciclo a ciclo.
* **Registros del Pipeline, Modo Secuencial y Diagrama Espacio-Tiempo (`PipelineView.jsx` y `SpaceTimeModal.jsx`):** Permite alternar entre los registros (`IF/ID`, `ID/EX`, `EX/MEM`, `MEM/WB`) o el estado secuencial y el diagrama espacio-tiempo por ciclos.
* **Panel de Estado y Terminal (`StatePanel.jsx` y `TerminalLog.jsx`):** Consulta en tiempo real de registros, memoria de datos y bitácora de eventos por ciclo.
* **Comparativa de Rendimiento (`ComparisonModal.jsx`):** Tabla comparativa de ciclos, CPI, *speedup*, burbujas, *flushes*, *forwardings* y precisión del predictor entre escenarios.
* **Modo Enfoque:** Permite ocultar paneles laterales para concentrarse en la simulación y salir fácilmente con el botón o la tecla `Escape`.

---

## Ejecución del Proyecto (Orden Recomendado)

Para que el simulador funcione correctamente, **inicia primero el backend** en `http://localhost:8080` y luego levanta el **frontend**.

### 1. Inicializar el Backend (Puerto 8080)

Abre una terminal en la carpeta `backend/`:

```bash
cd backend

# Linux / macOS
./mvnw spring-boot:run

# Windows (PowerShell / CMD)
.\mvnw.cmd spring-boot:run
```

*(Opcional)* Para ejecutar las pruebas unitarias del backend:

```bash
cd backend
./mvnw test
```

Espera a que la consola muestre que la aplicación Spring Boot arrancó en el puerto `8080`.

### 2. Inicializar el Frontend

Abre **otra terminal** en la carpeta `frontend/`, instala dependencias la primera vez y arranca el servidor de desarrollo:

```bash
cd frontend
npm install
npm run dev
```

Vite mostrará la URL local (por lo general `http://localhost:5173`). Ábrela en tu navegador y asegúrate de que el backend siga corriendo en `http://localhost:8080`.

Para generar una compilación de producción del frontend:

```bash
cd frontend
npm run build
```

---

## Endpoints de la API (`/api/simulador`)

| Método y Ruta | Descripción |
| :--- | :--- |
| `GET /ejemplos` | Devuelve los 6 programas MIPS-32 predefinidos (`BASICO_SIN_RIESGOS`, `RIESGO_DATOS_RAW`, `RIESGO_LOAD_USE`, `LOAD_USE_REORDENADO`, `RIESGO_CONTROL_BUCLE`, `RIESGO_ESTRUCTURAL`). |
| `POST /sesiones` | Crea e inicia una sesión con los parámetros de hardware y programa elegidos. |
| `POST /operaciones` | Crea e inicia una sesión a partir de una operación interactiva (`ADD`, `SUB`, `AND`, `OR`, `SLT`, `ADDI`, `LW`, `SW`, `BEQ`, `BNE`). |
| `POST /paso?sesionId=` | Avanza 1 ciclo de reloj y devuelve el estado del datapath, registros, señales y diagrama espacio-tiempo. |
| `GET /estado?sesionId=` | Consulta el estado actual sin avanzar el reloj. |
| `POST /ejecutar-todo?sesionId=&maxCiclos=10000` | Ejecuta el programa completo hasta finalizar o alcanzar el límite de ciclos. |
| `POST /reset?sesionId=` | Reinicia la sesión al ciclo 0 con la misma configuración. |
| `GET /comparar?ejemplo=RIESGO_LOAD_USE` | Compara 6 escenarios arquitectónicos (ciclos, CPI, *speedup*, burbujas, *flushes*, forwardings y precisión del predictor). |
| `POST /comparar` | Igual que `GET /comparar`, pero aceptando configuración o programa propio en el cuerpo JSON. |

### Ejemplo de cuerpo JSON para `POST /api/simulador/sesiones`

```json
{
  "modo": "PIPELINE",
  "ejemplo": "RIESGO_LOAD_USE",
  "forwardingHabilitado": true,
  "deteccionRiesgosHabilitada": true,
  "prediccionSaltos": "DINAMICA_2BIT",
  "resolucionSaltoEnId": false,
  "memoriaUnificada": false,
  "escrituraMediaCiclo": true,
  "tipoUnidadControl": "CABLEADA",
  "tamMemoriaDatosPalabras": 64
}
```