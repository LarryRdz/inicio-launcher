# Inicio v3: estética acordada con el usuario

Fecha: 2026-12-04 · Rama: `rediseno-v3` · Estado: **acordado en conversación, base de la maqueta**.
Este documento recoge todo lo que el usuario ha dicho sobre cómo quiere que se vea y se mueva Inicio v3.
Manda sobre cualquier otra preferencia anterior (incluido el brief), salvo los límites técnicos de la tele.
Si vas a diseñar, maquetar o montar algo de Inicio v3, léelo entero antes de empezar.

Lo marcado como **[decisión del diseñador]** no lo dijo el usuario: es una interpretación razonada que se
puede corregir. Todo lo demás son palabras o decisiones suyas.

> ## Estado vigente (4-dic, tarde): manda sobre lo que hay debajo
> - **Base elegida: `docs/maqueta-v3/m1.html`.** La maqueta final se construye sobre este boceto **sin cambiarlo**;
>   el usuario pedirá los cambios después. Todos los valores ajustables están al principio del archivo
>   (bloque `:root` del CSS y bloque «Ajustes de la lupa» del JS).
> - **Distribución M1**: reloj, fecha, clima y memoria a la izquierda; a la derecha, una **lista vertical de apps
>   con nombre**, ordenada por uso, con **lupa al estilo del Dock de Apple**: la app enfocada se agranda y las
>   vecinas decrecen con la distancia; la lupa viaja de forma continua con un muelle sin rebote.
> - **Iconos sin caja** en reposo, en gris. Solo la app elegida recibe su **color** y una **placa de grafito
>   satinado** con grano. Sin anillo de foco. Icono al 62 % de su tarjeta, con aire en los bordes.
> - **Del pack ICONOS solo se toman el satinado y el color**; nada de su lógica de construcción (relieve, luz
>   diagonal, huecos). La sección 5 de abajo queda superada en ese punto.
> - **SmartTube fuera** (el usuario usa LTube; hay que desinstalarlo). LTube usa su propio logo (rectángulo
>   redondeado con triángulo calado), rediseñado cuando se haga el pack.
> - **Personalizar sale por la derecha.**
> - Pendiente: pack de iconos definitivo, menú de pulsación larga y Personalizar dentro de M1.
> - Descartados: rejilla 4×2 de `index.html` (queda como referencia) y la variante sin nombres `m1-iconos.html`.

## 1. La idea en una frase
Una superficie oscura, plana y quieta donde solo viven lo esencial y unas tarjetas de material satinado
hechas a mano; la calidad se nota en el detalle y en cómo aparecen las cosas, nunca en efectos.

## 2. Qué no quiere (anti-objetivos)
- Que parezca **«un launcher chino intentando demostrar más de lo que es»**. Es el juicio del usuario sobre
  el Inicio actual (capturas `../firetv/capturas/minimal/` y `estuco/`).
- **Partículas, auras, halos, motas** de fondo. Nada de ambiente «decorativo».
- **Tanto efecto en las tarjetas**: reflejos bajo la tarjeta, sombras grandes, tarjeta central gigante que
  crece, carrusel con tarjetas cortadas en los bordes.
- Nada genérico, nada «de plantilla», nada que parezca hecho por IA: degradados de colores morados,
  tarjetas con brillo de cristal, iconos de librería, tipografía por defecto sin pensar.
- Apariciones de golpe o deslizamientos de «cuadro sólido» (un panel opaco que entra de lado a lado).
- Ya hechos y descartados (no repetir): cristal con reflejos, Ambilight, «Una luz», estuco veneciano con
  motas, reloj de placas.

## 3. Qué quiere
- **Minimalista y elegante**: pocos elementos, solo los esenciales, **poca carga visual**, cada pequeño
  detalle cuidado (cada píxel, cada fotograma, la fuente bien elegida).
- **Aire nuevo**: estética desde cero, no un retoque del actual.
- **Fondo oscuro de calidad**: no un negro plano y barato. **[decisión del diseñador]** Como no se pueden usar
  imágenes de Internet sin licencia, el fondo se fabrica: casi negro neutro con un degradado muy amplio y un
  grano finísimo precalculado (una sola imagen, sin coste por fotograma).
- **Color solo en las apps y en algún detalle**. El launcher en sí es neutro: negro, grafito, blanco.
- Blanco neutro, nada de tonos amarillos o ámbar (preferencia anterior, sigue vigente).
- Esquinas pequeñas (preferencia anterior, sigue vigente).

## 4. Contenido y composición de la pantalla
Se conserva **el contenido**, no el aspecto: todo se rediseña desde cero.

```
                                                      21:47
                                                      jueves, 4 de diciembre



   [ app ] [ app ] [ app ] [ app ] [ app ] [ app ] [ app ] [ app ]



 Memoria ── 1,2 de 1,8 GB                             ☁ 14°  Nublado
                                                      Girona
```

- **Arriba a la derecha**: hora y fecha. El reloj se diseña por completo de nuevo (fuera las placas).
- **Abajo a la izquierda**: la memoria libre (barra + «1,2 de 1,8 GB»), donde está hoy.
- **Abajo a la derecha**: el clima. Al usuario **le gusta el conjunto actual** y quiere conservarlo como
  grupo: el lugar («Girona»), el icono del tiempo (la nube), los grados y el estado en palabra («Nublado»).
- **Centro**: las apps, en una fila (ver 5).
- Apps: LTube, SmartTube, YouTube, Twitch, RTVE Play, Downloader, Tienda de aplicaciones (nueva,
  importante) y Ajustes. Menú de pulsación larga (mover, ocultar, renombrar) y panel «Personalizar».

## 5. Las tarjetas de las apps
- **Rectángulos horizontales con la proporción de la tele (16:9)**, como los banners clásicos de Android TV.
  Todas del mismo tamaño, en fila. Sin tarjeta central que crezca ni tarjetas cortadas.
- **El pack de iconos lo creamos nosotros**: el launcher no usa el banner que trae cada app, sino uno propio
  por paquete (imagen precalculada). Los logos son reinterpretaciones para uso personal, reconocibles pero
  redibujadas en el material del pack.
- **Material** (palabras del usuario): «una superficie plana satinada, pero con textura»; «el rectángulo tal
  cual, satinado, pero va a tener profundidad y relieve… para formar los logos, con colores donde
  corresponda, pero todo con relieve y forma, pero como tal que sea una base satinada».
- **Color de la base**: el usuario pidió **«una base satinada blanca… pero con detalles negros»**, con
  el **tono de negro de su pack ICONOS pero un poco más claro para la tele**.
- **Referencia obligatoria**: el pack ICONOS del usuario (`github.com/LarryRdz/ICONOS`, privado; copia
  local en `~/Documents/Codex/2026-12-02-iconos-dark-necesito-que-me-cambies/ICONOS/`). Leer
  `referencias/conjunto.png` y `.agents/skills/iconos-dark/references/estetica.md` y
  `teoria-del-diseno.md`. De ahí se hereda, tal cual:
  - una sola luz, arriba a la izquierda; degradados cortos y lineales en diagonal;
  - volumen con tres pistas y ningún brillo: escalón de valor entre planos, filo de luz fino arriba-izquierda
    con su par oscuro abajo-derecha, sombra suave abajo-derecha;
  - relieve de detalle: copia desplazada +0,45 u en negro (α 0,42) y −0,36 u en blanco (α 0,55) detrás
    de la forma (en unidades de una cara de 72);
  - un solo acento saturado y plano por icono; sin contorno exterior; blanco apagado `#f2f2f2`, el blanco
    puro solo en el punto más claro; sombras con negro cálido `#1a1214`, nunca negro puro;
  - rampa de grafito del pack `#515151 / #383838 / #1f1f1f` y rampa de blancos `#ffffff → #d2d3d9`.
- **[decisión del diseñador]** Para la tele: base de blanco satinado con la rampa de blancos de ICONOS; los
  detalles «negros» usan el grafito del pack aclarado ~8 niveles (`#5a5a5a / #414141 / #282828`). Como ocho
  tarjetas blancas sobre negro pueden deslumbrar de noche, la maqueta ofrece en «Personalizar» la variante
  con base de grafito para comparar. El relieve es una imagen precalculada: la GPU no calcula luz.

## 6. Movimiento: lo que el usuario considera elegante
Referencia del usuario: la barra lateral de la app de ChatGPT (actualización de finales de noviembre de
2026). En sus palabras: no se abría «como la típica tarjeta que parecía un cuadro sólido que se deslizaba»;
«era un difuminado que empezaba a aparecer muy poco a poco… el fondo se iba retrocediendo, el difuminado iba
apareciendo y las letras iban apareciendo de izquierda a derecha, con una animación muy elegante, muy sutil,
pero muy bien hecha, muy bien pensada». Y: difuminados que «no salen de golpe», que «tienen un porqué» y en
los que «cada elemento se difumina de cierta manera».

Lo que se extrae:
- Las cosas **se revelan**, no aparecen: con dirección, con borde suave y por partes.
- El fondo **cede**: retrocede y se apaga un poco cuando algo pasa delante.
- El texto **se escribe** de izquierda a derecha con un borde difuso.
- Cada elemento tiene su propia forma de aparecer, y esa forma explica de dónde viene.

Cómo se traduce a la tele (sin desenfoque en tiempo real, prohibido en la GPU Mali):
- **Texto que se revela**: máscara con degradado (alfa) que avanza de izquierda a derecha sobre el texto.
- **Fondo que retrocede**: escala ~0,98 y oscurecimiento por opacidad de una capa negra.
- **Panel que se enfoca**: versión desenfocada del fondo **precalculada una vez**; el panel la deja ver con
  un borde de máscara suave que se abre. Nunca se desenfoca por fotograma.
- **[decisión del diseñador]** Los revelados lentos y cuidados son para lo que se abre (Personalizar, menú de
  pulsación larga, entrada de la pantalla). La navegación entre apps es rápida y seca (≤ 200 ms, `ease-out`):
  ahí la elegancia es la respuesta inmediata. Todo por debajo de 300 ms salvo ambiente; respetar
  reduced-motion (sin máscaras que avanzan: aparición por opacidad simple).

## 7. Foco
- Se maneja solo con la cruceta: el foco tiene que ser **muy claro** sin recurrir a efectos.
- El reflejo al enfocar, que antes gustaba, **queda fuera** por el «todo plano». **[decisión del
  diseñador]** El foco se marca con algo plano y preciso: un ligero aumento de escala, un filo fino y el
  nombre de la app que se revela debajo.

## 8. Pendiente de decidir con el usuario
- Qué hace el botón APPS (ver brief).
- La tipografía concreta y el diseño del reloj se proponen en la maqueta.
- Base blanca o grafito para las tarjetas: la maqueta enseña las dos; el usuario elige al verla en la tele.

## 9. Forma de trabajar que pide el usuario
- Proceso de diseño pensado y explicado, no un resultado suelto.
- Preguntar las dudas que cambien el diseño, de una en una.
- Todo lo que se sepa sobre su estética tiene que quedar escrito y en GitHub para que cualquier persona o
  agente que continúe lo sepa.
