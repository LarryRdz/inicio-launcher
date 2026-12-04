# Inicio v3: tokens

Referencia para montar la maqueta (`index.html`) en Android sin adivinar. Lienzo: 1920×1080 px a 320 dpi:
**1 dp = 2 px**, pantalla de **960×540 dp**. Las medidas van en dp (y en px entre paréntesis); los textos en sp
(igual que dp). La estética que hay detrás está en `../superpowers/specs/2026-12-04-inicio-v3-estetica.md`.

Todo va detrás de `"estilo": "v3"` en `/sdcard/Inicio/config.json` (la TCL no cambia sin querer).

## 1. Color

### Superficie e interfaz
| Nombre | Hex | Uso |
| --- | --- | --- |
| `fondo` | imagen `assets/fondo.png` (media `#0F0F10`) | Fondo de Inicio. Diagonal `#19191A` → `#070708` con la luz arriba a la izquierda y grano de ±1,6 niveles. Es un bitmap fijo, nunca un degradado dibujado (bandas en 8 bits). |
| `tinta-1` | `#F2F2F2` | Texto principal, anillo de foco, hilo de pulsación larga. Blanco apagado de ICONOS, nunca `#FFFFFF`. |
| `tinta-2` | `#8C8C8E` | Texto secundario: fecha, «de 1,8 GB», «Nublado», valores en reposo, dos puntos del reloj. |
| `tinta-3` | `#5E5E61` | Etiquetas («Memoria», «Girona»), ayudas, icono de Personalizar en reposo. |
| `linea` | `#262628` | Pista de la barra de memoria. |
| `relleno-barra` | `#D4D4D6` | Relleno de la barra de memoria y la nube del clima. |
| `superficie` | `#F2F2F2` al 7,5 % (`#13F2F2F2`) | Fondo de la fila enfocada en menú y panel. |
| `menu` | `#161618` + borde interior 1 dp `#FFFFFF` al 6 % | Fondo del menú de la app. |
| `velo` | `#000000` | Capa que oscurece Inicio: 50 % con Personalizar abierto. |
| `panel-tinte` | `#0C0C0D` al 86 % | Sobre la instantánea desenfocada del panel. |
| `sombra-calida` | `#1A1214` | Sombras de tarjeta y del relieve. Nunca negro puro. |

### Material de las tarjetas (banners)
| Variante | Base (rampa diagonal 0 → 0,5 → 1) | Tinta (detalles «negros» o blancos) |
| --- | --- | --- |
| **Blanco satinado** (por defecto) | `#F9F9FA` → `#ECEDEF` → `#DCDDE2` | `#5A5A5B` → `#414142` → `#2A2A2B` (grafito de ICONOS aclarado ~8 niveles) |
| **Grafito** | `#565657` → `#3E3E40` → `#28282A` | `#F2F2F2` → `#E2E3E7` → `#CFD0D6` (blancos de ICONOS) |

### Acentos (solo dentro de los banners; un acento por app)
| App | Hex | Dónde |
| --- | --- | --- |
| YouTube | `#E62117` | Insignia |
| SmartTube | `#E8473A` | Triángulo |
| Twitch | `#9146FF` | Bocadillo |
| RTVE Play | `#F26B1D` | «rtve» |
| Downloader | `#EE8A2E` | Flecha |
| Tienda | `#F49B1A` | Sonrisa |
| LTube, Ajustes | — | Sin acento: tinta y hueco |

Cada acento lleva una rampa mínima: +10 % de blanco arriba a la izquierda y +16 % de negro abajo a la derecha.

## 2. Tipografía
Fuentes OFL incluidas en `assets/` (licencia en `assets/OFL-RedHat.txt`): `RedHatDisplay-VF.ttf` (cifras y
títulos) y `RedHatText-VF.ttf` (palabras). En Android: `Typeface.Builder(...).setFontVariationSettings("'wght' 300")`.
Se usan **cifras tabulares** (`font-feature-settings "tnum"`) en el reloj y en los datos para que nada baile.

| Elemento | Familia | Tamaño | Peso | Interlineado | Espaciado | Color |
| --- | --- | --- | --- | --- | --- | --- |
| Hora | Display | 38 sp | 300 | 38 sp | −0,012 em | `tinta-1`; «:» en `tinta-2` |
| Sufijo a. m. / p. m. | Text | 13 sp | 400 | — | +0,01 em | `tinta-2` |
| Fecha («viernes, 4 de diciembre») | Text | 13,5 sp | 400 | 17 sp | +0,005 em | `tinta-2` |
| Cifra de memoria y grados | Display | 22 sp | 300 | 22 sp | −0,01 em | `tinta-1` |
| Texto de dato («de 1,8 GB», «Nublado») | Text | 13 sp | 400 | — | 0 | `tinta-2` |
| Etiqueta («Memoria», «Girona») | Text | 11 sp | 400 | 14 sp | +0,01 em | `tinta-3` |
| Nombre de la app enfocada | Text | 13 sp | 500 | 16 sp | +0,005 em | `tinta-1` |
| Ayuda junto al nombre | Text | 13 sp | 400 | 16 sp | 0 | `tinta-3` |
| Opción de menú | Text | 13,5 sp | 400 | 30 dp de fila | 0 | `tinta-2`; foco `tinta-1` |
| Título del menú | Text | 11 sp | 400 | 14 sp | 0 | `tinta-3` |
| Título «Personalizar» | Display | 24 sp | 300 | 28 sp | −0,01 em | `tinta-1` |
| Fila del panel (clave y valor) | Text | 13 sp | 400 | 36 dp de fila | 0 | `tinta-2`; foco `tinta-1` |
| Grupo y notas del panel | Text | 11–12 sp | 400 | 17 sp | 0 | `tinta-3` |
| Wordmarks de los banners | Display | ver §5 | 600–800 | — | negativo | tinta / acento |

Fecha con `DateFormat` en `es-ES`, en minúscula: «viernes, 4 de diciembre». Nada en mayúsculas espaciadas.

## 3. Rejilla y medidas
Dos ejes verticales: **izquierdo en x = 90 dp** (180 px) y **derecho en x = 870 dp** (1740 px). Todo cuelga de uno de ellos.

| Elemento | Posición y tamaño |
| --- | --- |
| Márgenes | laterales 90 dp (180); superior ~50 dp (100); inferior 54 dp (108) |
| Personalizar | caja 26 dp de alto, esquina 6 dp; izquierda a 82 dp (164) para que el icono caiga en el eje; arriba a 56 dp (112). Icono 15×11 dp, trazo 1 dp, separación de 7 dp con el rótulo, relleno horizontal de 8 dp |
| Reloj | alineado a la derecha en el eje derecho; arriba a 50 dp (100); hora + 5 dp + fecha |
| Rejilla | 4 columnas × 2 filas; empieza en (90, 150) dp = (180, 300) px |
| Tarjeta | **180×101 dp** (360×202), esquina **5 dp** (10) |
| Separación | 20 dp entre columnas (40); 48 dp entre filas (96), que es donde vive el nombre |
| Nombre de la app | 9 dp por debajo del borde de la tarjeta ya escalada, alineado con su borde izquierdo escalado |
| Hilo de pulsación larga | 1 dp de alto (2), 4 dp por debajo de la tarjeta escalada, mismo ancho que ella |
| Anillo de foco | trazo 1 dp (2) a 3,5 dp (7) por fuera de la tarjeta, esquina 7,5 dp (15); escala con la tarjeta |
| Sombra de tarjeta (fija) | `0 1dp 1,5dp #1A1214/55 %` + `0 5dp 11dp #1A1214/35 %` |
| Memoria | etiqueta arriba a 436 dp (872); eje izquierdo; barra 84×2 dp, esquina 1 dp, 8 dp bajo la cifra |
| Clima | etiqueta arriba a 436 dp (872); eje derecho; nube 20×14 dp, 7 dp de separación entre nube, cifra y texto |
| Menú de la app | 160 dp de ancho, esquina 6 dp, relleno 9/6/6 dp; filas 30 dp, esquina 4,5 dp; 10 dp a la derecha de la tarjeta escalada (o a la izquierda en la última columna); arriba alineado con la tarjeta escalada |
| Panel Personalizar | 380 dp de ancho incluyendo el borde difuso; parte opaca hasta 310 dp y fundido hasta 380 dp; contenido a 60 dp del borde, 250 dp de ancho; título arriba a 50 dp; 22 dp bajo el título; filas 36 dp, esquina 5 dp |

## 4. Estados
| Elemento | Reposo | Foco | Pulsado | Deshabilitado / oculto |
| --- | --- | --- | --- | --- |
| Tarjeta | escala 1; capa negra encima al 22 % (blanco) o al 18 % (grafito) | escala **1,06**, capa al 0 %, anillo visible, nombre debajo | escala 1,02 durante 100 ms, después abre | Oculta: fuera de la rejilla, listada en Personalizar → Apps ocultas |
| Tarjeta con menú abierto | resto de tarjetas con la capa al 72 %; reloj, memoria y clima al 30 % | la enfocada no cambia | — | — |
| Tarjeta en «Mover» | — | escala **1,09**, nombre + «Muévela con las flechas. OK para soltarla.» | OK o Atrás la suelta | — |
| Renombrar | — | el nombre se vuelve campo con cursor de 1×14 dp que parpadea a 1 Hz; «OK para guardar» | OK guarda, Atrás cancela | — |
| Personalizar (arriba a la izquierda) | solo icono, `tinta-3` | icono `tinta-1`, rótulo «Personalizar» revelado, anillo de 1 dp | abre el panel | — |
| Fila de menú o panel | texto `tinta-2` | fondo `superficie`, texto `tinta-1`, flechas ◂ ▸ visibles en el panel | cambia el valor | — |

**Navegación con la cruceta:** en la rejilla, con las flechas (de la fila 1 hacia abajo va a la misma columna; si no hay
tarjeta, a la última). Arriba desde la fila 1 → Personalizar; abajo o derecha desde Personalizar → vuelve a la tarjeta de
la que salió. **OK corto** abre la app. **OK mantenido 500 ms** abre el menú. **Atrás** cierra menú o panel, y en
Inicio no hace nada. En el menú, izquierda (o derecha en la última columna) también lo cierra. En el panel, ◂ ▸ u OK
cambian el valor.

## 5. Banners (pack propio)
- Un banner por paquete, **precalculado**: `assets/banners/<blanco|grafito>-<id>.png` a 768×432 (el doble del
  tamaño en pantalla). Se muestran a 180×101 dp con esquina 5 dp recortando (`ViewOutlineProvider`) y se
  escalan al enfocar: la GPU no calcula luz ni relieve. Para regenerarlos: `index.html?banner=<id>&base=<b>`
  a una ventana de 768×432 (ver NOTAS).
- Construcción en unidades de 160×90 (1 u = 2,25 px en pantalla):
  - base con la rampa del material en diagonal (0,0) → (160,90);
  - aro: trazo de 1 u a 0,5 u del borde, blanco 50 % → 0 de arriba a la izquierda hacia el centro y negro 0 → 34 % hacia abajo a la derecha;
  - **relieve** de cada pieza: copia en `#1A1214` al 42 % desplazada (+0,6, +0,6) y copia blanca al 55 % en (−0,45, −0,45), detrás de la pieza;
  - **hundido** (triángulo de LTube y YouTube, aro de SmartTube, ojos de Twitch, eje de Ajustes): el hueco enseña la base con un filo de `#1A1214` al 55 % de 0,7 u arriba a la izquierda;
  - centrado óptico: el centro de la caja del logo cae en (80, 44), 1 u por encima del centro;
  - escala de los logos que son solo icono: Downloader ×1,24, Tienda ×1,20, Ajustes ×1,22 (igualan el peso de los wordmarks);
  - grano: `assets/grano.png` en luz suave al 55 %.
- Si se instala una app sin banner propio: tarjeta de la base con el **nombre** en Display 600 de 19 u en tinta,
  con relieve. Nunca el banner de la app.

## 6. Movimiento
Curvas: `ease-out` = `cubic-bezier(0.23, 1, 0.32, 1)` · `cajón` = `cubic-bezier(0.32, 0.72, 0, 1)` ·
`mover` = `cubic-bezier(0.77, 0, 0.175, 1)`. Solo escala, traslación, opacidad y máscaras con degradado precalculado.

| Animación | Qué se mueve | Duración | Curva | Si se interrumpe |
| --- | --- | --- | --- | --- |
| Foco entre tarjetas | escala 1 → 1,06 y capa de reposo 22 % → 0 % (y al revés en la que lo pierde); anillo por opacidad | **120 ms** | ease-out | Se retoma desde el valor actual (`ViewPropertyAnimator`; nunca reiniciar). |
| Nombre de la app | máscara con degradado (borde de ~20 % del ancho) que avanza de izquierda a derecha | 200 ms | ease-out | Si el foco cambió hace menos de 180 ms (flecha mantenida), el nombre cambia **sin animación**. |
| Pulsación larga | hilo de 1 dp que crece desde la izquierda | empieza a los 150 ms, dura 350 ms | **lineal** | Al soltar antes de 500 ms desaparece al instante y la pulsación cuenta como OK corto. |
| OK corto | tarjeta 1,06 → 1,02 → 1,06 y fundido a negro de 180 ms | 100 ms + 180 ms | ease-out | — |
| Menú: abrir | máscara que barre desde el lado de la tarjeta (borde de ~16 % del ancho) + resto de tarjetas y datos atenuados a la vez | **220 ms** | ease-out | Cerrar a medias: desaparece al instante. |
| Menú: cerrar | todo a la vez | 0 ms (instantáneo) | — | — |
| Panel: abrir | máscara de izquierda a derecha sobre panel y contenido a la vez (el texto «se escribe» al pasar el borde); Inicio escala a 0,985 con origen en el borde derecho y velo 0 → 50 % | **300 ms** | cajón | Re-abrir a medias: se retoma desde la posición actual de la máscara. |
| Panel: cerrar | lo mismo al revés, todo a la vez | 200 ms | ease-out | Ídem. |
| Fondo del panel | instantánea de Inicio reducida ×¼, desenfocada **una vez** al abrir (radio equivalente a 40 px) y saturación al 60 % | — | — | No se recalcula mientras está abierto. |
| Ocultar app | la tarjeta se desvanece y encoge a 0,96; deja su hueco al instante y las demás se recolocan a la vez | 160 ms (sale) / 260 ms (recolocar) | ease-out / mover | Recolocar se retoma desde la posición actual. |
| Mover app | las tarjetas afectadas se deslizan a su nueva casilla | 260 ms | mover | Igual. |
| Cambio de minuto | solo las cifras que cambian: máscara vertical de arriba abajo + opacidad 0,2 → 1 | 520 ms (ambiente) | ease-out | — |
| Entrada en frío | **solo al arrancar la tele**: máscara de izquierda a derecha sobre toda la rejilla; reloj y datos con opacidad a los 160 ms | 700 ms / 420 ms | ease-out | Al volver con el botón Inicio **no hay animación**. |

**Movimiento reducido** (`Settings.Global.ANIMATOR_DURATION_SCALE == 0` o la opción en config): las máscaras se
sustituyen por opacidad de 160 ms, Inicio no se encoge al abrir el panel y las tarjetas no se deslizan (solo opacidad).
