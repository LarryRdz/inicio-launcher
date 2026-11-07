# Inicio · launcher para Android TV

Launcher ligero para teles con Android TV / Google TV, controlado con el mando. Nació en una TCL G07
y funciona en cualquier tele o box con Android 8 o superior.

- **Sin permiso de Internet**: no puede mostrar anuncios ni descargar nada.
- Filas de apps personalizables (mover, renombrar, ocultar), reloj, entradas HDMI y fondo propio.
- Animaciones fluidas a 1080p60 y bajo consumo de memoria (~70–90 MB).
- Incluye el salvapantallas «Reposo» (reloj sobre la luz del tema).

## Instalar en la tele

### Opción A: con la app Downloader (sin PC)
1. En la tele, instala **Downloader** (de AFTVnews) desde la Play Store.
2. Ajustes de la tele → Privacidad/Seguridad → **Fuentes desconocidas** → permitir a Downloader.
3. Abre Downloader y escribe esta dirección:
   ```
   https://github.com/LarryRdz/inicio-launcher/releases/latest/download/inicio.apk
   ```
4. Pulsa *Instalar*.

### Opción B: con un USB
Descarga `inicio.apk` desde [Releases](https://github.com/LarryRdz/inicio-launcher/releases/latest),
cópialo a un pendrive y ábrelo en la tele con un explorador de archivos.

### Opción C: con ADB desde el PC
```
adb connect IP_DE_LA_TELE:5555
adb install inicio.apk
```

## Ponerlo como pantalla de inicio
Al pulsar el botón **Inicio** del mando, Android puede preguntar qué launcher usar: elige **Inicio** →
*Siempre*. Si la tele no pregunta (pasa en muchas Xiaomi con PatchWall o Google TV), se fija por ADB:
```
adb shell cmd package set-home-activity dev.larry.inicio/.Home
```
Para volver al launcher original basta con desinstalar Inicio (o fijar el original con el mismo comando).

La primera vez pide permiso de almacenamiento: acéptalo para que la configuración quede en
`/sdcard/Inicio/`.

## Uso con el mando
- **OK**: abre la app · **mantener OK** (o botón Menú): opciones de la app (mover, renombrar, ocultar…)
- **Inicio**: vuelve arriba
- **Personalizar** (arriba): tema, tamaño de tarjetas, fondo, reloj, filas…

## Configuración
Todo se guarda en `/sdcard/Inicio/config.json` y se recarga solo al cambiarlo
(ejemplo en [`config.ejemplo.json`](config.ejemplo.json)). Para un fondo propio, copia una imagen como
`/sdcard/Inicio/wallpaper.jpg` y elige *Fondo → Imagen propia*.

## Compilar
Java puro, sin Gradle: `./build.sh` compila dentro de Docker con aapt2 + javac + d8 y deja
`out/inicio.apk`. Necesita un Android SDK (plataforma 34 y build-tools 34.0.0) en `../.sdk`.
Si no hay `inicio.keystore`, se genera una clave nueva (un APK firmado con otra clave no puede
actualizar al de Releases: hay que desinstalar primero).
