<h1 align="center">Inicio</h1>

<p align="center">
  <b>Una pantalla de inicio tranquila y rápida para Android TV, Google TV y Fire TV.</b><br>
  Sin anuncios. Sin rastreo. Tus apps, un reloj y un poco de luz.
</p>

<p align="center">
  <a href="https://github.com/LarryRdz/inicio-launcher/releases/latest"><img alt="Última versión" src="https://img.shields.io/github/v/release/LarryRdz/inicio-launcher?label=descargar&color=4c1"></a>
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84">
  <img alt="60 fps" src="https://img.shields.io/badge/animaciones-60%20fps-informational">
  <img alt="Sin anuncios" src="https://img.shields.io/badge/anuncios-ninguno-success">
  <a href="LICENSE"><img alt="Licencia MIT" src="https://img.shields.io/badge/licencia-MIT-blue"></a>
</p>

<p align="center"><a href="README.md">Read in English</a></p>

<p align="center">
  <img src="docs/screenshots/hero.png" alt="Inicio en una tele: un carrusel centrado de apps con la tarjeta enfocada iluminada en su color" width="900">
</p>

Las pantallas de inicio de las teles se han vuelto vallas publicitarias: tráilers que se reproducen
solos, filas patrocinadas y un mando que te lleva la contraria. **Inicio** va al revés. Enseña las apps
que tú eliges, hace que la que tiene el foco brille con su propio color y no estorba. Ocupa 70–80 MB
de memoria y anima a 60 fps en un stick de gama baja.

## En movimiento

<p align="center">
  <img src="docs/screenshots/orbit.gif" alt="Moviéndose por el carrusel Órbita con el mando" width="760">
</p>

## Capturas

| | |
|---|---|
| ![Inicio con la distribución Órbita](docs/screenshots/home.jpg) | ![La tarjeta enfocada ilumina la sala con su color](docs/screenshots/focus-rtve.jpg) |
| **Órbita.** La app enfocada queda en el centro y las demás orbitan alrededor. | **Luz.** Cada app brilla con su color, sacado de su banner. |
| ![Panel Personalizar](docs/screenshots/customize.jpg) | ![Salvapantallas Calma](docs/screenshots/calma.jpg) |
| **Personaliza** todo desde el mando. | **Calma**, el salvapantallas: tus fotos, de una en una, con un reloj discreto. |

## Lo mejor

**Diseño**
- **Órbita**: un carrusel centrado en el que la app enfocada crece y las demás se apartan. También hay
  fila centrada, cuadrícula y filas por categorías.
- **Una luz que es de la app**: la tarjeta enfocada ilumina la pared con su color y respira despacio.
- **Reloj de placas** con horas y minutos, una línea fina de segundos y la fecha. Abajo, memoria y clima.
- **Una pared, no un fondo de pantalla**: estuco veneciano gris azulado con polvo flotando. O tu propia
  imagen.
- Blancos neutros a cualquier hora, nunca amarillentos. Temas: Grafito, Nord, Aurora, Ámbar, Negro puro.

**Ligero y rápido**
- Animaciones a **60 fps**, sincronizadas con la pantalla.
- **70–80 MB** de memoria; suelta lo que no necesita mientras ves otra cosa.
- Arranque en frío en menos de un segundo. Java puro, sin frameworks, un APK de ~300 KB.

**Privado**
- Sin anuncios, sin analíticas, sin cuentas.
- La única conexión es la del clima, con [Open-Meteo](https://open-meteo.com) (sin clave ni registro).

**Pensado también para Fire TV**
- Fire OS no deja cambiar la pantalla de inicio. Inicio trae un pequeño ayudante, el **Portero**, que
  toma el relevo en cuanto aparece la de Amazon: botón Inicio, al encender, al salir de una app.
- El salvapantallas **Calma** sustituye a la Ambient Experience de Amazon.
- El botón **APPS** del mando abre LTube, un cliente de YouTube personal, si está instalado (hacerlo
  configurable está en la lista).

## Instalar

### Opción A: Downloader (sin ordenador)
1. Instala **Downloader** (AFTVnews) desde la tienda de tu tele.
2. Permite que instale apps desconocidas (Ajustes → Privacidad/Seguridad → Fuentes desconocidas).
3. Abre Downloader y escribe:
   ```
   https://github.com/LarryRdz/inicio-launcher/releases/latest/download/inicio.apk
   ```
4. Instala.

### Opción B: un USB
Descarga `inicio.apk` de [Releases](https://github.com/LarryRdz/inicio-launcher/releases/latest), cópialo
a un pendrive y ábrelo en la tele con un explorador de archivos.

### Opción C: ADB
```
adb connect IP_DE_LA_TELE:5555
adb install inicio.apk
```

### Ponerlo como pantalla de inicio
Pulsa **Inicio**. Si Android pregunta qué launcher usar, elige **Inicio** → *Siempre*. Si no pregunta
(pasa a menudo en Google TV y en Xiaomi con PatchWall):
```
adb shell cmd package set-home-activity dev.larry.inicio/.Home
```
Acepta el permiso de almacenamiento la primera vez, para que tu configuración quede en `/sdcard/Inicio/`.

### Extras para Fire TV
Fire OS ignora `set-home-activity`. Activa el Portero (un servicio de accesibilidad que solo mira la
pantalla de inicio de Amazon; no lee teclas ni contenido) y, si quieres, el salvapantallas Calma:
```
adb shell pm grant dev.larry.inicio android.permission.READ_EXTERNAL_STORAGE
adb shell pm grant dev.larry.inicio android.permission.WRITE_EXTERNAL_STORAGE
adb shell settings put secure enabled_accessibility_services dev.larry.inicio/dev.larry.inicio.Portero
adb shell settings put secure accessibility_enabled 1
# opcional: Calma en vez de la Ambient Experience de Amazon (reinicia una vez después)
adb shell settings put secure amazon_ambient_enabled 0
adb shell settings put secure screensaver_components dev.larry.inicio/.Calma
```
Reinstalar Inicio con `adb install` desactiva el Portero: vuelve a ejecutar las dos líneas de
accesibilidad. Para Calma, copia tus fotos (JPG de 1920×1080) a `/sdcard/Inicio/fondos/`.

## Uso

| Mando | Acción |
|---|---|
| **OK** | Abre la app |
| **Mantener OK** o **Menú** | Opciones de la app: mover, renombrar, ocultar |
| **Inicio** | Vuelve arriba |
| **Arriba** hasta la cabecera | **Personalizar** (tema, fondo, distribución, tamaño de tarjetas, reflejos, nombres) y **Ajustes** del sistema |

Todo se guarda en `/sdcard/Inicio/config.json` y se recarga solo cuando cambia, así que también puedes
editarlo desde el ordenador (ver [`config.ejemplo.json`](config.ejemplo.json)). Fondo propio: copia una
imagen como `/sdcard/Inicio/wallpaper.jpg` y elige *Fondo → Imagen propia*.

## Rendimiento

Medido en un Fire TV Stick 4K Max (2.ª gen., 1,7 GB de RAM, 1080p60), en caliente, con `dumpsys gfxinfo`:

| | Resultado |
|---|---|
| Reposo en la pantalla de inicio | 60 fps, 0 % de fotogramas lentos, p99 11 ms |
| Moverse por el carrusel | 0 % de fotogramas lentos, p99 10 ms |
| Salvapantallas Calma | 60 fps, 0 % de fotogramas lentos, p99 5 ms |
| Memoria (PSS) | 64–80 MB |
| Arranque en frío | ~0,9 s |

La textura de la pared se genera una vez y se guarda en disco; cada fotograma solo dibuja la pared, la
luz y el polvo.

## Compilar

Java puro, sin Gradle. `./build.sh` compila dentro de Docker con aapt2, javac y d8 y deja
`out/inicio.apk`. Necesita un Android SDK (plataforma 34, build-tools 34.0.0) en `../.sdk`.
`./deploy.sh` compila, instala y precompila (AOT) en una tele (`TV=ip:puerto ./deploy.sh`).

Si no hay `inicio.keystore`, se genera una clave nueva. Un APK firmado con otra clave no puede actualizar
el de Releases: hay que desinstalar primero.

## Volver atrás

Desinstala Inicio, o vuelve a fijar tu launcher anterior:
```
adb shell cmd package set-home-activity <paquete>/<actividad>
```
En Fire TV basta con desactivar el Portero:
```
adb shell settings put secure enabled_accessibility_services null
```

## Licencia

[MIT](LICENSE) © LarryRdz. Datos del clima de [Open-Meteo](https://open-meteo.com) (CC BY 4.0).
Los nombres, logos y banners de apps que salen en las capturas pertenecen a sus dueños.
