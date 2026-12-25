# La Biblia (APK para Android)

Aplicación nativa de Android escrita en **Kotlin** para leer la Biblia **100 % sin conexión**, con fondo blanco cálido suave (`#F5F1E8`) y modo pantalla completa sin barra de estado.

## Descarga directa
**[Descargar LaBiblia.apk (7.3 MB)](https://github.com/leonardopalaciosrenteria-arch/la-biblia-apk/raw/main/LaBiblia.apk)**

Activa «Instalar aplicaciones de fuentes desconocidas» en tu Android (7.0+) para instalarla.

## Funciones
- **Lectura completa sin conexión** (66 libros, 1 189 capítulos, 31 092 versículos).
- **Fondo papel suave** (*Cálido*, *Marfil* y *Crema*) y **barra de estado oculta**.
- **Buscador** sin distinguir tildes y salto directo a citas (ej. `Juan 3:16`, `Salmo 23`).
- **Favoritos, resaltados** (5 colores pastel) y **notas personales** guardadas localmente.
- **Lectura en voz alta (TTS)** en español con control de velocidad (`0.8x`–`1.5x`).
- **Versículo del día** y **4 planes de lectura** (*Evangelios en 30 días*, *Salmos y Proverbios en 31 días*, *Nuevo Testamento en 90 días*, *Toda la Biblia en 1 año*).
- **Importación opcional de JSON** desde Ajustes si posees un archivo autorizado de otra traducción.

## Traducción y atribución
Incluye el texto de:

> **Reina-Valera 1909, edición Sonido de Vida (RV-SDV)**, por Adrián Zax — [sonidodevida.com](https://sonidodevida.com). Licencia **CC BY 4.0**.

La revisión **Reina-Valera 1960** cuenta con derechos de autor de Sociedades Bíblicas Unidas y no se incluye en este repositorio sin licencia.

## Compilar
Requisitos: JDK 17+, Android SDK 35, Gradle 8.8.

```bash
gradle assembleRelease
```
