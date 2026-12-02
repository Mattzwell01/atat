# ATAT - Alerta Temprana de Altas Temperaturas

Aplicación móvil Android para el caso **"Alerta temprana por altas temperaturas"** (DSY1105 · Desarrollo de Aplicaciones Móviles), desarrollado para una empresa de servicios avícola y ganadero.

La app permite a operarios y supervisores consultar desde el celular, dentro y fuera de la granja, las condiciones ambientales de cada galpón (temperatura y humedad), identificar qué galpones están en estado **normal**, **advertencia** o **crítico**, recibir avisos automáticos cuando se supera el límite crítico y registrar las acciones que se toman en terreno.

---

## Integrantes

| Nombre | Rol |
|---|---|
| Matias Alexis Contreras Droguett | Desarrollo completo (diseño, implementación, pruebas) |

---

## 1. Contexto y problema

Actualmente, operarios y supervisores monitorean las condiciones de los galpones mediante rondas de inspección. La información no está centralizada en ninguna aplicación móvil, lo que dificulta consultar temperaturas, humedad, alertas y eventos críticos desde terreno, y puede retrasar la toma de decisiones.

La propuesta es una app móvil que muestre el estado de cada galpón en tiempo casi real, permita generar alertas ante temperaturas críticas, y deje registro de las acciones realizadas, **funcionando también sin conexión a internet** (consultando la información reciente almacenada en el dispositivo).

---

## 2. Funcionalidades implementadas

### 2.1 Pantallas

| Pantalla | Funcionalidad |
|---|---|
| **Inicio** | Resumen de la granja (galpones normales / en advertencia / críticos, alertas activas y temperatura promedio), selector de perfil de usuario y listado de galpones con su estado en vivo. |
| **Detalle de galpón** | Condiciones actuales (temperatura, humedad, umbral aplicado y fecha de actualización), recursos del dispositivo, gráfico del historial de mediciones, alertas del galpón y eventos registrados. |
| **Alertas** | Listado con filtros **Activas / Resueltas / Todas**. Permite marcar una alerta como vista y resolverla (queda en el historial). |
| **Historial** | Historial de mediciones con filtro por galpón y gráfico de barras con la línea del límite crítico. |
| **Registrar acción** | Formulario validado para que el operario registre una incidencia o mantención: galpón, tipo de acción, temperatura, humedad, responsable y observación. |
| **Umbrales de alerta** | Formulario validado para que el supervisor ajuste los límites de advertencia y crítico de cada galpón, con vista previa de cómo se verá el galpón. |

### 2.2 Perfiles de usuario (según el caso)

- **Operario**: consulta el estado de los galpones, identifica alertas y registra las acciones realizadas.
- **Supervisor**: revisa múltiples galpones, consulta los eventos críticos e históricos, marca alertas como vistas o las resuelve, y configura los umbrales.
- **Jefatura**: accede a la información resumida de la granja para apoyar el seguimiento y la toma de decisiones.

### 2.3 Persistencia local

Todo queda guardado en el dispositivo con **DataStore Preferences** (serialización con kotlinx.serialization):

- galpones con su estado y sus umbrales,
- historial de mediciones (últimas 90),
- alertas activas y resueltas,
- eventos registrados por los operarios.

Al abrir la app se carga primero la información local (respuesta inmediata) y después se actualiza desde la API. Si no hay conexión, la app lo informa y sigue mostrando los datos guardados.

### 2.4 Consumo de API (datos simulados)

El caso permite, para el MVP académico, trabajar con una API y datos simulados. La clase `MonitoreoApi` simula el comportamiento de un servicio real: aplica una latencia de 1,5 segundos y devuelve seis galpones con temperatura y humedad que evolucionan en cada consulta (un galpón tiene tendencia al alza y otro al bajamiento, para poder ver en vivo el paso de advertencia a crítico).

### 2.5 Validación de formularios

- Cada campo de los formularios muestra **ícono de estado** (check verde o error rojo), borde y **mensaje de retroalimentación**.
- La lógica de validación está **centralizada y desacoplada** de la interfaz: el archivo `validacion/Validadores.kt` contiene funciones puras de Kotlin, sin dependencias de Android ni de Compose.
- Los errores aparecen en vivo mientras el usuario escribe y se validan nuevamente antes de guardar, con validación de formulario para las reglas que abarcan más de un campo (por ejemplo, el límite crítico debe ser mayor que el de advertencia).

---

## 3. Recursos nativos del dispositivo

| Recurso | Uso en la app | Permiso |
|---|---|---|
| **Notificaciones** | Aviso en el sistema cuando un galpón entra en estado crítico, con canal de notificación propio. | `POST_NOTIFICATIONS` (Android 13+) |
| **Ubicación (GPS)** | Calcula la distancia en kilómetros entre el dispositivo y el galpón consultado. | `ACCESS_COARSE_LOCATION` |
| **Sensor de temperatura ambiente** | Muestra la temperatura medida por el propio celular como apoyo al operario. | No requiere permiso (degrada con "no disponible en este equipo") |
| **Estado de conexión** | Indica si hay conexión a internet y avisa cuando la app está mostrando datos locales. | `ACCESS_NETWORK_STATE` |
| **Vibración** | Vibración corta al generarse una alerta crítica. | `VIBRATE` |

---

## 4. Arquitectura del proyecto

MVVM con Repository, organizado por capas y responsabilidades:

```
app/src/main/java/com/example/atat/
├── MainActivity.kt                 Activity, creación del canal de notificaciones
├── data/
│   ├── model/Modelos.kt            Galpon, Medicion, Alerta, Evento, EstadoGalpon, Perfil, Resumen
│   ├── remoto/MonitoreoApi.kt      API simulada (latencia y evolución de los datos)
│   ├── local/AlmacenLocal.kt       Persistencia con DataStore Preferences + JSON
│   └── MonitoreoRepository.kt      Estado central y reglas de negocio (alertas, umbrales)
├── nativo/                         Notificador, UbicacionDispositivo, SensorTemperatura,
│                                   Conectividad, Vibrador
├── ui/
│   ├── navegacion/AtatApp.kt       NavHost, barra superior, barra inferior y permisos
│   ├── screen/                     Inicio, DetalleGalpon, Alertas, Historial,
│   │                               RegistrarIncidencia, ConfigurarUmbrales
│   ├── componentes/Componentes.kt  TarjetaGalpon, ChipEstado, IndicadorTemperatura,
│   │                               CampoValidado, GraficoMediciones, TarjetaResumen
│   ├── viewmodel/                  MainViewModel, RegistroViewModel, UmbralesViewModel
│   └── theme/                      Paleta, tema Material 3 y tipografía
├── util/                           Fechas.kt (fechas ISO) y Formatos.kt (números)
└── validacion/Validadores.kt       Reglas de validación puras (sin Android ni Compose)
```

**Puntos clave del diseño**

- El `MonitoreoRepository` es único (patrón singleton): todos los ViewModel comparten la misma instancia y por lo tanto los mismos datos en memoria.
- El estado se expone con `StateFlow`; la interfaz solo lee, nunca escribe directamente.
- El estado de cada galpón (normal / advertencia / crítico) **se calcula** a partir de la temperatura y de sus umbrales, por lo que al cambiar un umbral la app se actualiza al instante.
- Las animaciones (barra de temperatura, color de estado, transiciones entre pantallas) están implementadas con `animateFloatAsState`, `animateColorAsState` y `AnimatedVisibility`.

---

## 5. Stack tecnológico

| Elemento | Versión |
|---|---|
| Lenguaje | Kotlin 2.2.10 |
| Interfaz | Jetpack Compose (BOM 2026.02.01) + Material 3 |
| Arquitectura | MVVM + Repository + Navigation Compose |
| Navegación | `androidx.navigation:navigation-compose` 2.10.2 |
| Estado / ciclo de vida | `androidx.lifecycle:*` 2.11.0 (ViewModel, `collectAsStateWithLifecycle`) |
| Persistencia | `androidx.datastore:datastore-preferences` 1.2.1 + `kotlinx-serialization-json` 1.9.0 |
| Íconos | `androidx.compose.material:material-icons-extended` |
| Android Gradle Plugin | 9.4.1 |
| Gradle | 9.6.0 (wrapper incluido) |
| minSdk / targetSdk / compileSdk | 24 / 37 / 37 |

---

## 6. Requisitos para ejecutar el proyecto

- Android Studio (versión con soporte para AGP 9.x).
- JDK 17 o superior.
- Android SDK con la plataforma **API 37** instalada y un emulador (o un dispositivo Android 7.0 o superior) disponible.

---

## 7. Pasos para ejecutar

### Opción A · Android Studio

1. Clonar o abrir el proyecto en Android Studio.
2. Esperar a que Gradle sincronice (la primera vez descarga las dependencias).
3. Seleccionar un emulador o un dispositivo conectado.
4. Presionar **Run ▶** en `MainActivity`.

### Opción B · Línea de comandos

```bash
# Compilar el APK de depuración
./gradlew assembleDebug

# Instalar y ejecutar en el dispositivo/emulador conectado
./gradlew installDebug
adb shell am start -n com.example.atat/.MainActivity
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

---

## 8. Verificación realizada

La aplicación se probó en un emulador (Android API 37) recorriendo los flujos completos:

- arranque en frío y carga de datos desde la API simulada;
- navegación entre las seis pantallas;
- validación en vivo y validación al enviar el formulario de incidencia (íconos, bordes y mensajes por campo);
- registro de un evento y su visualización posterior en el detalle del galpón;
- generación automática de una alerta crítica con su notificación en la barra de estado y su vibración;
- escalamiento de una alerta de advertencia a crítica;
- cambio de umbrales y propagación inmediata al estado del galpón;
- persistencia de galpones, alertas y eventos tras cerrar y reabrir la aplicación;
- solicitud en tiempo de ejecución de los permisos de notificación y de ubicación, y cálculo de la distancia al galpón.

---

## 9. Limitaciones y trabajo futuro

- Los datos provienen de una **API simulada** en el propio código, sin conexión a un sistema productive real, según lo permitido para el MVP académico del caso.
- La ubicación usa la última posición conocida por el sistema: no se solicita GPS en tiempo real, para no consumir batería.
- El sensor de temperatura ambiente no está disponible en todos los equipos; la app lo informa y sigue funcionando.
- Como mejoras futuras se consideran: sincronización con un servidor real, exportación de reportes de eventos, cámara para registrar evidencia fotográfica y modo de trabajo completamente offline con cola de sincronización.
# atatAppFrontend
