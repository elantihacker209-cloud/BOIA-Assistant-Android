# BOIA 2.2 — Proyecto Android

Esta versión combina la interfaz Android de BOIA 2.1 con las mejoras de la actualización enviada por el usuario:
- Modos General, Historiador, Programador, Tutor, Traductor e Investigador.
- Preferencias y memoria general editables.
- Modo de revisión cuidadosa (mejora el formato de comprobación; no transforma el modelo en uno mayor).
- Notas de continuidad para historias.
- Adjuntar hasta 3 imágenes por mensaje y conservarlas en IndexedDB.
- Análisis visual local opcional con Florence-2 Base.
- Generación de imágenes local opcional con DreamLite Mobile a través de Diffusers.js.
- Selector de archivos nativo Android y guardado de imágenes generadas en Descargas/BOIA.

## Construir APK

Requisitos: Android SDK API 35, JDK 17 y Gradle 8.9.
Comando: `gradle :app:assembleDebug`.
APK: `app/build/outputs/apk/debug/app-debug.apk`.

### Compilar usando GitHub Actions desde Android
1. Crea un repositorio vacío en GitHub.
2. Sube el contenido de este ZIP manteniendo carpetas.
3. Abre la pestaña Actions.
4. Ejecuta `Build BOIA APK` con `Run workflow`.
5. Descarga el artefacto `BOIA-2.2-APK` y extrae `app-debug.apk`.

El flujo produce un APK de depuración, no una publicación de Play Store. No he compilado ni probado este APK en un dispositivo físico.

## Motor de texto local
- Modelo: `onnx-community/Qwen2.5-0.5B-Instruct`, Transformers.js 3.8.1.
- Se intenta WebGPU y luego WASM/CPU según disponibilidad.
- Descarga de modelo y motor requiere conexión inicial. El modelo es pequeño, por lo que la calidad de razonamiento es limitada.
- El modo Investigador solo analiza contenido y fuentes aportados por el usuario; no incluye navegación web en vivo.

## Imágenes
### Adjuntar y comprender
- El selector permite elegir hasta tres imágenes.
- Se comprimen en el dispositivo y se guardan en IndexedDB.
- La visión local usa `onnx-community/Florence-2-base` con Transformers.js, se carga bajo demanda.
- Florence-2 ofrece descripción/captioning detallado; no equivale a una VLM de chat de propósito general. BOIA convierte esa descripción en contexto textual para Qwen.

### Generar
- Usa `carlofkl/DreamLite-mobile` con `@huggingface/diffusers@0.0.1-preview.1`.
- Requiere WebGPU, navegador/WebView compatible y unos 3.6 GB de descarga inicial.
- Es una función experimental. La disponibilidad real se comprueba antes de descargar y el teléfono puede quedarse sin memoria.
- El modelo DreamLite Mobile publica licencia CC BY-NC 4.0; uso no comercial.

## Requisitos y limitaciones Android
- La app muestra su contenido desde un origen local HTTPS de WebViewAssetLoader.
- La disponibilidad de WebGPU depende de la versión del Android System WebView, los drivers y la GPU.
- Algunas funciones de generación local pueden no funcionar en determinados teléfonos.
- Los adjuntos se almacenan en la instalación local. Un respaldo JSON exporta conversaciones y referencias a imágenes, pero no empaqueta los archivos binarios en sí; pasar el backup a otro teléfono no copia las imágenes.

## Privacidad
- El modelo de texto se ejecuta localmente una vez descargado.
- Los modelos visuales también se ejecutan localmente; sus pesos se descargan de Hugging Face.
- No se conecta a Claude ni a una API de chat remota.
- Las dependencias JavaScript/modelos se descargan desde CDN/Hugging Face en la primera carga.
