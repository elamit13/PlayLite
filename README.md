# PlayLite

Reproductor nativo de **video y música para Android**, ligero, rápido, **sin anuncios ni rastreadores**, y optimizado tanto para dispositivos modernos (Android 13–16) como para celulares de bajos recursos (desde Android 7.0 / API 24).

> **Aviso de transparencia:** Esta aplicación fue **creada y desarrollada íntegramente con Inteligencia Artificial (IA)**.

[![Descargar APK](https://img.shields.io/github/v/release/elamit13/PlayLite?label=Descargar%20APK&style=for-the-badge&color=4CAF50)](https://github.com/elamit13/PlayLite/releases/latest)
[![Hecho con IA](https://img.shields.io/badge/Hecho%20con-Inteligencia%20Artificial-6C63FF?style=for-the-badge)](https://github.com/elamit13/PlayLite#-aviso)
[![Donar con PayPal](https://img.shields.io/badge/Donar-PayPal-00457C?style=for-the-badge&logo=paypal&logoColor=white)](https://paypal.me/elamit13)

---

## Características principales

- **Todos los formatos de video y audio:** Motor **AndroidX Media3 (ExoPlayer)** + **NextLib FFmpeg** para reproducir MKV, MP4, AVI, WebM, FLV, TS, MOV, MP3, FLAC, ALAC, Opus, AAC, AC3, DTS, WAV, OGG y transmisiones HLS/DASH.
- **Segundo plano y pantalla apagada:** Servicio nativo `MediaSessionService` con controles en notificación y pantalla de bloqueo.
- **Comportamiento configurable de la notificación (Ajustes → Notificación del reproductor):**
  - **Fija mientras la app esté abierta:** nunca se cierra al estar en pausa por mucho tiempo mientras la app siga abierta.
  - **Siempre abierta hasta deslizarla:** permanece visible incluso si cierras la app; la única forma de cerrarla es deslizando la notificación como cualquier otra.
  - **Predeterminado:** comportamiento estándar de Android.
- **Biblioteca inteligente y personalizable:**
  - Vista de carpetas jerárquica (por ejemplo `Halo → Halo 2 → ...`) o plana, con carpeta contenedora y nombre del OST/álbum.
  - Filtro de carpetas para decidir exactamente qué carpetas incluir u omitir en Música.
  - Lista de **Favoritos**, **Listas de reproducción personalizadas**, **Recientes** y **Reanudación automática**.
- **Reproductor de audio y video completo:**
  - Visualizaciones intercambiables: portada del álbum, barra de niveles en tiempo real (PCM de 20 bandas) y letras sincronizadas (`.lrc`).
  - Selector de pistas de audio y subtítulos incrustados o externos (`.srt`, `.ass`, `.vtt`).
  - **Ecualizador nativo + Bass Boost** y **Temporizador de apagado** configurable (minutos o al terminar la pista).
- **Integración con Google Drive y enlaces en línea:**
  - Sincroniza carpetas y archivos públicos de Google Drive con navegación por rutas (*breadcrumbs*) y selector rápido de fuentes (`Celular`, `Todo Drive`, enlaces guardados).
  - Motor dual: streaming nativo por bloques cerrados (`DriveChunkedDataSource`) con cambio automático al reproductor oficial adaptativo de Drive cuando Google aplica cuota de descarga directa.
- **Privacidad y seguridad primero:**
  - Cero anuncios, cero analíticas, cero telemetría.
  - Conexiones HTTPS obligatorias (`usesCleartextTraffic=false`), respaldo desactivado (`allowBackup=false`) y protección contra enlaces locales inseguros (SSRF).
  - Sin permisos de cámara, micrófono ni ubicación.

---

## Descarga e instalación

1. Descarga el archivo **`PlayLite-v4.1.0.apk`** desde la sección [Releases](https://github.com/elamit13/PlayLite/releases/latest).
2. Abre el archivo en tu Android y permite la instalación de aplicaciones desde esa fuente si el sistema lo solicita.
3. Concede los permisos de almacenamiento multimedia para que la app detecte tu música y videos locales.

---

## Compilación desde el código fuente

Requisitos: **JDK 17+ (recomendado JDK 21)** y **Android SDK 36**.

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

> Para firmar tu propia compilación release, crea un archivo local `keystore.properties` (ignorado por Git) con `storeFile`, `storePassword`, `keyAlias` y `keyPassword`.

---

## Apoya el proyecto

Si **PlayLite** te resulta útil y quieres apoyar su desarrollo continuo sin anuncios:

[![Apoyar con PayPal](https://img.shields.io/badge/Apoyar%20con%20PayPal-Donar-00457C?style=for-the-badge&logo=paypal&logoColor=white)](https://paypal.me/elamit13)

---

### Aviso
# Hecho totalmente con IA.
