# Simulador de Procesador MIPS-32 con Pipeline de 5 Etapas (RA3)

Simulador cliente-servidor que modela ciclo a ciclo un procesador **MIPS-32**, sus rutas de datos (*datapath*), señales de control, pipeline de 5 etapas (**IF, ID, EX, MEM, WB**) y técnicas de optimización frente a riesgos (*hazards*).

## Estructura del Repositorio

```text
├── backend/          # API REST y motor de simulación MIPS-32 (Java 17 + Spring Boot)
├── frontend/         # Interfaz web interactiva (en desarrollo)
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

## Ejecución

### Backend (puerto 8080)

```bash
cd backend

# Linux / macOS
./mvnw spring-boot:run

# Windows
mvnw.cmd spring-boot:run
```

Pruebas:

```bash
cd backend
./mvnw test
```

### Frontend

Cuando la interfaz esté lista en `frontend/`, abrir `frontend/index.html` apuntando a `http://localhost:8080/api/simulador`.

## Endpoints de la API (`/api/simulador`)

| Método y Ruta | Descripción |
| :--- | :--- |
| `GET /ejemplos` | Devuelve los 6 programas MIPS-32 predefinidos (`BASICO_SIN_RIESGOS`, `RIESGO_DATOS_RAW`, `RIESGO_LOAD_USE`, `LOAD_USE_REORDENADO`, `RIESGO_CONTROL_BUCLE`, `RIESGO_ESTRUCTURAL`). |
| `POST /sesiones` | Crea e inicia una sesión con los parámetros de hardware y programa elegidos. |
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