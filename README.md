# AGATHA · App móvil de campo

App Android nativa (Kotlin + Jetpack Compose) para los técnicos de campo que atienden las
alertas tempranas del sistema **AGATHA** sobre el gasoducto Otero-Santana. Los sensores IoT
del ducto generan alertas en la plataforma web; la app las lleva al celular del técnico, le
permite inspeccionar y clasificar cada evento en sitio y sincroniza lo registrado aunque no
haya señal.

Cubre las épicas **HE-04 a HE-08** del backlog (historias móviles AGT-25, 27, 29–40 y 154 en
Jira). Desde el Backlog 1.3 la **plataforma web es la fuente de verdad**: niveles, estados,
clasificación, etiquetas y formatos son exactamente los de la web.

## Contenido

- [Funciones](#funciones)
- [Stack](#stack)
- [Arquitectura](#arquitectura)
- [Puesta en marcha](#puesta-en-marcha)
- [Configuración y secretos](#configuración-y-secretos)
- [Compilar y probar](#compilar-y-probar)
- [CI y distribución](#ci-y-distribución)
- [Convenciones del equipo](#convenciones-del-equipo)
- [Documentación](#documentación)

## Funciones

| Área | Qué hace |
|---|---|
| **Alertas** (HE-04) | Bandeja con alertas activas y pendientes de clasificar, niveles Amarillo, Naranja y Rojo, y avisos grises de falta de comunicación. Push por FCM con un sonido distinto por nivel; tocar la notificación abre el detalle. |
| **Detalle y gestión** (HE-05) | Clasificación (Confirmada / Falsa alarma), etiqueta y observaciones, con las mismas reglas de la web: nada se edita una vez guardado. Gráfica de telemetría del sensor. |
| **Inspección** (HE-06) | Reporte de inspección con mantenimiento y hasta 5 fotos (JPG/PNG, comprimidas en el celular) tomadas con la cámara o elegidas de la galería. |
| **Sincronización** (HE-07) | Offline-first: todo se guarda primero en el celular y una cola lo envía cuando vuelve la red, con reintentos y aviso de conflictos si otro cliente cambió la alerta antes. Franja de conectividad en todas las pantallas. |
| **Mapa e historial** (HE-08) | Mapa de sensores sobre OpenStreetMap, lista de dispositivos e historial de alertas de cada sensor, con exportación a Excel. |

No hay inicio de sesión: cada registro guarda fecha, hora y **origen** ("App móvil" más el id
del dispositivo). La app se identifica ante el backend con una key fija por build (ver
[Configuración y secretos](#configuración-y-secretos)).

La app está en **español** (idioma por defecto) e **inglés**, y sigue el idioma del celular.

## Stack

| | |
|---|---|
| Lenguaje y UI | Kotlin 2.3, Jetpack Compose (Material 3), Navigation Compose |
| Arquitectura | MVVM + repositorios, inyección con Hilt |
| Datos locales | Room (cola de sincronización y caché offline), DataStore |
| Red | Retrofit 3, OkHttp 5, kotlinx.serialization |
| Trabajo en segundo plano | WorkManager |
| Push | Firebase Cloud Messaging |
| Fotos y mapa | CameraX, Coil, osmdroid |
| Build | AGP 8.13, Gradle 8.14, JDK 17 |
| Android | mínimo 13 (API 33), objetivo API 36 |

## Arquitectura

Una sola Activity con Compose y capas separadas por paquete
(`app/src/main/java/com/hivend/agatha/`):

```
ui/        Pantallas Compose y sus ViewModels (alerts, alertdetail, inspection, map,
           devices, history, sync, telemetry) y componentes compartidos
domain/    Modelos y contratos de repositorio, sin dependencias de Android
data/      Implementación: remote/ (Retrofit, una API por subpaquete), local/ (Room),
           sync/ (WorkManager), repository/, export/
push/      Recepción de FCM, notificaciones y registro del token
core/      Navegación, inyección de dependencias, origen del dispositivo y utilidades
```

Todas las llamadas salen por el cliente compartido de `data/remote/NetworkModule.kt`, que
agrega la key de la app y convierte cada respuesta en un `ApiResult`. El detalle completo
(patrones, navegación, sistema visual y decisiones) está en
[`docs/ARQUITECTURA_Y_DISENO.md`](docs/ARQUITECTURA_Y_DISENO.md).

## Puesta en marcha

**Requisitos:** Android Studio Narwhal o más reciente, JDK 17 y un celular o emulador con
Android 13 o superior.

1. Clona el repositorio y ábrelo en Android Studio (`Open` → carpeta del proyecto). La
   primera sincronización descarga Gradle 8.14.5; si falta la plataforma API 36, Android
   Studio ofrece instalarla.
2. Copia `google-services.json` de Firebase en `app/`. Lo entrega el equipo; sin él el build
   falla.
3. Agrega la key del backend en `local.properties` (siguiente sección).
4. Ejecuta la configuración `app` sobre el emulador o el celular.

## Configuración y secretos

Ningún secreto vive en el repositorio. Cada máquina los pone en `local.properties` (ignorado
por git) y el CI los toma de los secrets de GitHub.

```properties
# local.properties (Android Studio agrega sdk.dir solo)
sdk.dir=/ruta/a/Android/Sdk

# Key de la app para el backend (encabezado X-API-Key). La entrega backend por canal privado.
AGATHA_API_KEY=

# Opcionales
AGATHA_API_BASE_URL=https://otro-servidor/   # cambia el backend; termina en "/"
MAPS_API_KEY=                                # solo si se vuelve al SDK de Google Maps

# Solo para generar QA o release firmados en local
RELEASE_STORE_FILE=/ruta/fuera/del/repo/agatha-release.jks
RELEASE_STORE_PASSWORD=
RELEASE_KEY_ALIAS=
RELEASE_KEY_PASSWORD=
```

- **`AGATHA_API_KEY`**: sin ella la app compila, pero el backend responde 401 y la app
  muestra "Actualice la aplicación". Detalles en
  [`docs/MOBILE_AUTH_GUIDE.md`](docs/MOBILE_AUTH_GUIDE.md).
- **Firma de release**: QA y release se niegan a compilar sin las cuatro variables
  `RELEASE_*`. Todas las versiones deben firmarse con el mismo keystore; con otro, el celular
  no acepta la actualización.

## Compilar y probar

```bash
./gradlew assembleDebug lintDebug testDebugUnitTest   # verificación mínima antes de cada commit
./gradlew connectedDebugAndroidTest                    # pruebas en emulador o celular
```

El APK de debug queda en `app/build/outputs/apk/debug/app-debug.apk`. Cada variante tiene su
propio paquete, así que las tres pueden convivir en el mismo celular.

| Variante | Paquete | Para quién |
|---|---|---|
| `debug` | `com.hivend.agatha.debug` | Desarrollo local |
| `qa` | `com.hivend.agatha.qa` | Equipo del proyecto (sale de `develop`) |
| `release` | `com.hivend.agatha` | Técnicos del piloto (sale de `master`) |

Para revisar la app en inglés en un emulador:
`adb shell cmd locale set-app-locales com.hivend.agatha.debug --locales en-US`
(con `--locales ""` vuelve al idioma del sistema).

## CI y distribución

Dos workflows en `.github/workflows/`:

- **Android CI** (`android-ci.yml`): en cada push a `develop`, `master` o `feature/**` y en
  cada pull request compila, corre lint y las pruebas unitarias. No necesita secretos.
- **Android distribution** (`android-distribute.yml`): en cada push a `develop` o `master`
  (salvo cambios solo de documentación) repite esas verificaciones y sube el APK firmado a
  **Firebase App Distribution**:
  - `develop` → **AGATHA QA**, grupo `equipo-desarrollo`, con los últimos commits como notas.
  - `master` → **AGATHA**, grupo `tecnicos-piloto`, con las notas de
    `distribution/release-notes.txt` (actualízalo antes de cada versión).

El `versionCode` es el número de commits de la rama, así que cada versión distribuida
reemplaza a la anterior en el celular.

Secrets que necesita el repositorio (Settings › Secrets and variables › Actions):

| Secret | Uso |
|---|---|
| `GOOGLE_SERVICES_JSON` | Contenido de `google-services.json` |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | Cuenta de servicio para subir a App Distribution |
| `RELEASE_KEYSTORE_BASE64` | Keystore de release en base64 |
| `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` | Firma de release |
| `AGATHA_API_KEY_QA` | Key del backend para QA; también la usa el release si no hay una de producción |
| `AGATHA_API_KEY_PROD` | Key de producción, solo si es distinta de la de QA |

## Convenciones del equipo

- **Código en inglés** (clases, funciones, propiedades); comentarios y KDoc pueden ir en
  español.
- **Ningún texto visible escrito en el código**: todo va en `res/values/strings.xml`
  (español) y `res/values-en/strings.xml` (inglés), en el mismo cambio.
- **Ramas**: se trabaja en `develop` o en `feature/*`; `master` solo recibe merges por pull
  request.
- **Commits**: uno por tarea, con prefijo de Conventional Commits (`feat:`, `fix:`,
  `refactor:`, `docs:`, `test:`, `ci:`, `build:`, `chore:`) y la clave de Jira en el cuerpo
  cuando implementa una historia. Antes de cada commit debe pasar la verificación mínima.

Las reglas completas para quien trabaje en el código están en [`CLAUDE.md`](CLAUDE.md).

## Documentación

| Documento | Contenido |
|---|---|
| [`ARQUITECTURA_Y_DISENO.md`](docs/ARQUITECTURA_Y_DISENO.md) | Arquitectura, patrones, navegación y sistema visual |
| [`BACKLOG_V1_3_APP_MOVIL.md`](docs/BACKLOG_V1_3_APP_MOVIL.md) | Reglas funcionales vigentes (RN-01 a RN-18); leer antes de tocar alertas, inspección, mapa o sincronización |
| [`MOBILE_ALERTS_API_GUIDE.md`](docs/MOBILE_ALERTS_API_GUIDE.md) | Contrato de la API de alertas del backend |
| [`MOBILE_AUTH_GUIDE.md`](docs/MOBILE_AUTH_GUIDE.md) | Key de la app (`X-API-Key`), respuestas 401/403 y rotación |
| [`CONTRATO_PUSH_FCM.md`](docs/CONTRATO_PUSH_FCM.md) y [`GUIA_PRUEBAS_PUSH.md`](docs/GUIA_PRUEBAS_PUSH.md) | Notificaciones push: contrato y cómo probarlas |
| [`REQUISITOS_API_SINCRONIZACION.md`](docs/REQUISITOS_API_SINCRONIZACION.md) | Lo que la sincronización offline pide al backend |
| [`referencias-web/`](docs/referencias-web/) | Capturas de la plataforma web que la app debe igualar |
