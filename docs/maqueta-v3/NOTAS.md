# Inicio v3: notas de diseño

Maqueta: `index.html` (ábrela en Chrome; se maneja con las flechas, Enter = OK, mantener Enter = menú, Escape =
Atrás). Medidas y animaciones: `tokens.md`. Lo que quiere el usuario y por qué:
`../superpowers/specs/2026-12-04-inicio-v3-estetica.md` (léelo primero).

## Dirección elegida: «una sola luz, un solo material»
Una superficie casi negra, plana y quieta, y encima ocho piezas de **material satinado hecho a mano**. La única
riqueza de la pantalla está en esas tarjetas y en cómo aparecen las cosas, nunca en efectos.

Por qué así:
- El usuario rechaza el Inicio actual por parecer «un launcher chino intentando demostrar más de lo que es»:
  partículas, aura, reflejos, tarjeta central gigante. Aquí no queda nada de eso: ni halo, ni reflejo, ni carrusel.
- Pidió **tarjetas 16:9 con un pack de iconos propio**: blanco satinado, con relieve, detalles en el negro de su
  pack ICONOS (aclarado para la tele) y color solo donde corresponde. El material se hereda de ICONOS al pie
  de la letra (una luz arriba a la izquierda, relieve con copia desplazada, sin brillos, negro cálido en las
  sombras), así que los banners son de la misma familia que sus iconos del móvil.
- **El fondo comparte la luz de las tarjetas**: la diagonal del fondo cae desde arriba a la izquierda, igual que la
  rampa satinada y el relieve. Por eso todo parece un único objeto iluminado y no piezas pegadas. El grano del
  fondo tiene una función: es el tramado que evita las bandas de los degradados oscuros en una tele de 8 bits.
- **Movimiento de «revelado»** (su referencia: la barra lateral de ChatGPT). Lo que se abre aparece con una
  máscara de borde suave que avanza y el texto «se escribe» al pasar ese borde. Es **una sola entrada por
  contenedor**: el panel y su texto los revela el mismo barrido, sin escalonar las filas. Lo frecuente es seco:
  el foco tarda 120 ms y al volver a Inicio con el botón del mando no hay animación.
- **Tipografía**: Red Hat Display Light para las cifras (un «4» abierto y un «7» tenso; con un peso ligero de
  verdad, que Instrument Sans no tiene) y Red Hat Text para las palabras. Comparada con Instrument Sans, Geist y
  Hanken Grotesk con el contenido real; Geist se descartó por su aire de herramienta de programador.
- **Composición en dos ejes**: el izquierdo (Personalizar, rejilla y memoria) y el derecho (reloj, rejilla y
  clima). No hay nada centrado. Memoria y clima riman: la misma estructura de etiqueta, cifra y texto, a la
  misma altura.
- **Foco sin efectos**: escala 1,06, anillo de 1 dp separado de la tarjeta, nombre que se revela y el resto de
  tarjetas un 22 % más apagadas, que además reduce el deslumbramiento de ocho tarjetas blancas de noche.

## Direcciones descartadas
- **Fila única de 8 tarjetas**: a 960 dp de ancho, cada tarjeta se quedaría en unos 90 dp y el relieve no se
  apreciaría. Con desplazamiento lateral volverían las tarjetas cortadas en el borde, que es parte de lo que el
  usuario rechaza. La rejilla de 4×2 lo enseña todo sin desplazarse.
- **Base de cada tarjeta en el color de la marca**: ocho bloques de colores compitiendo, lo contrario a
  «color solo en las apps y algún detalle».
- **Solo tipografía (sin tarjetas)**: descartada por el propio usuario, que quiere tarjetas.
- **Panel Personalizar a la derecha**: el revelado de izquierda a derecha (el que gusta al usuario) haría que
  el texto apareciera desde el lado contrario al borde. A la izquierda sale de donde está su botón y el texto
  se escribe en el sentido de lectura.
- **Reflejo al enfocar** (antes le gustaba): fuera por el «todo plano» que pidió ahora.

## Pendiente de decidir con el usuario
1. **Base blanca o grafito.** Pidió blanco; la maqueta trae las dos (Personalizar → Tarjetas). Hay que verlas
   **en la tele, de noche**: el blanco puede deslumbrar. Si molesta, la primera palanca es bajar la base a
   `#F2F2F3 → #E1E2E5 → #CFD0D5` antes de cambiar de material.
2. **El botón APPS** del mando (ver el brief): no afecta a la maqueta.
3. Los logos son reinterpretaciones para uso personal. Si alguno no se reconoce a 3 m, hay que redibujarlo
   (el más dudoso es SmartTube, cuyo logo real es distinto).

## Lo que la maqueta no expresa (y quien lo monte debe saber)
- **Desenfoque**: en el navegador se usa un `filter: blur` sobre una copia de Inicio. En la tele **no**: al
  abrir Personalizar se captura Inicio en un bitmap reducido a ¼, se desenfoca **una vez** (p. ej. RenderEffect
  en un hilo aparte o un desenfoque de caja en Java sobre 480×270) y se pinta estático. Nunca por fotograma.
- **Máscaras**: en Android, el barrido es un `LinearGradient` con `PorterDuff.Mode.DST_IN` dibujado sobre la
  capa (`setLayerType(LAYER_TYPE_HARDWARE)` solo mientras dura la animación), cuya matriz se traslada con un
  `ValueAnimator`. El borde suave mide ~20 % del ancho del elemento (16 % en el menú).
- **Banners**: usar los PNG de `assets/banners/`, no el SVG (VectorDrawable no tiene texto ni relieve). Para
  regenerarlos tras un cambio: abrir `index.html?banner=<id>&base=<blanco|grafito>` en una ventana de 768×432
  (Chrome sin cabecera: `--window-size=768,432 --screenshot=...`). Ids: ltube, smarttube, youtube, twitch, rtve,
  downloader, tienda, ajustes.
- **Fondo y grano**: `assets/generar.py` los regenera (`python3 -I generar.py <carpeta>`). El fondo se pinta
  como bitmap sin escalar; no hay que sustituirlo por un `GradientDrawable` (salen bandas).
- **Abrir una app**: la maqueta muestra «Abriendo…» sobre negro solo para simularlo. En la tele, el fundido es
  de 180 ms y luego se lanza la app como hoy (respetando `Portero.appAt`).
- **Hora en 12 h**: «9:47 p. m.»; el sufijo va en Text 13 sp `tinta-2`.
- **Clima y memoria**: usan los datos que ya existen. Si falta el dato, se oculta el bloque entero (nada de «--»).
- **Nombre largo** («Tienda de aplicaciones»): en la segunda fila el nombre queda a 15 dp de la etiqueta
  «Memoria». Es aceptable porque solo aparece con el foco; no lo acerques más.
- **Renombrar** en la tele necesita el teclado del sistema: el campo de la maqueta es una simplificación.
- **Movimiento reducido**: respetar la escala de animación del sistema (0 → todo por opacidad, ver `tokens.md`).

## Revisión de animaciones (aplicada antes de entregar)
| Antes | Después | Por qué |
| --- | --- | --- |
| Nombre revelado en cada pulsación de flecha | Solo si el foco reposa ≥ 180 ms | La cruceta se usa cientos de veces al día |
| Foco 140 ms | 120 ms ease-out | Acción de teclado muy frecuente: casi imperceptible |
| Transiciones de color en las filas | Cambio instantáneo | Navegación con teclado |
| Menú de la última columna barriendo de izquierda a derecha | Barre desde la tarjeta hacia fuera | El origen es quien lo abre |
| Ocultar con ease-in-out 260 ms | Salida ease-out 160 ms; las demás se recolocan a la vez | Las salidas son más cortas y no esperan |

## Archivos
- `index.html`: la maqueta. Parámetros: `?estado=tienda|menu|personalizar|ajustar`, `?base=grafito` y
  `?quieto` (sin animaciones, para capturas).
- `capturas/`: 1 principal · 2 foco en Tienda · 3 menú de la app · 4 Personalizar · 5 principal en grafito ·
  6 foco en Personalizar (todas a 1920×1080).
- `assets/`: fuentes Red Hat (OFL), `fondo.png`, `grano.png`, `generar.py` y `banners/` (16 PNG).
