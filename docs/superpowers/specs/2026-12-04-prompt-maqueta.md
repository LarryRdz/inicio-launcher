Eres el diseñador de la nueva estética de «Inicio», un launcher propio para un Fire TV Stick 4K Max. Tu trabajo es SOLO la maqueta visual: no toques código Android, ni la tele, ni nada fuera de la carpeta de entrega. Responde siempre en español.

## Contexto
- Inicio sustituye al launcher de Amazon (que no se puede quitar: un servicio llamado Portero lo tapa al pulsar el botón Inicio del mando). Eso ya funciona y no es asunto tuyo, pero tu diseño no puede depender de capturar teclas especiales.
- Repositorio: `/home/larry/Proyectos/activos/smart-tv/launcher/` (rama `rediseno-v3`). Lee primero `docs/superpowers/specs/2026-12-04-inicio-v3-brief.md`: tiene el contexto, las restricciones y la historia de estilos. Mira las capturas del Inicio actual en `docs/screenshots/` y `../firetv/capturas/` (sobre todo `estuco/` y `minimal/`) para saber de dónde venimos.
- Queremos una estética **desde cero**, no un retoque. Estilos ya hechos que no hay que repetir: cristal con reflejos, Ambilight (halo del color de la app), «Una luz» (sala a oscuras con una sola fuente de luz), estuco veneciano con motas y reloj de placas.
- Preferencias conocidas del usuario: fondo oscuro; blanco neutro (nada de tonos amarillos o ámbar); le gustaba el reflejo al enfocar; esquinas pequeñas; aspecto profesional, nada de plantilla.

## Cómo la quiero (lo escribe el usuario)
<!-- Escribe aquí cómo quieres la maqueta: sensación, estilo, colores, referencias, lo que odias, cómo se
     colocan las apps… Todo lo que pongas aquí manda sobre el resto del encargo. -->

Quiero algo minimalista elegante pocos elementos solo los esenciales todo plano, fondo negro con colores
solo el de las apps y algún detalle, negro me refiero a algún fondo obscuro de buena calidad que encuentres,
que sea MINIMALISTA. Quiero que cuides cada pequeño detalle, NO QUIERO NADA GENERICO […] QUIERO UN ACABADO
PENSADO CON SU PROCESO DE DISEÑO […] CADA PIXEL CADA ANIMACION ELEGANTE CUIDADA FRAME A FRAME UNA FUENTE
BIEN ELEGIDA BIEN CUIDADA, ABSOLUTAMENTE TODO.

Lo que salió de la conversación (tarjetas 16:9 con pack de iconos propio en blanco satinado con relieve,
composición, movimiento estilo «revelado», qué se conserva) está en
`docs/superpowers/specs/2026-12-04-inicio-v3-estetica.md`. **Léelo: manda sobre este encargo.**

## Antes de diseñar
Lee con atención «Cómo la quiero»: es lo más importante del encargo y manda sobre todo lo demás, salvo los
límites de la tele. Si está vacío o le falta algo que cambiaría el diseño, pregúntale al usuario, de una en una:
1. Qué no le convence del Inicio actual o qué quiere sentir al encender la tele.
2. Si tiene referencias que le gusten o que odie.
Después propón 2 o 3 direcciones distintas (una frase y una miniatura cada una) y deja que elija antes de hacer la maqueta completa.

## Qué tiene que tener la pantalla (contenido real)
- Apps: LTube, SmartTube, YouTube, Twitch, RTVE Play, Downloader, **Tienda de aplicaciones** (nueva, es importante) y Ajustes.
- Hora y fecha. Opcional: clima y memoria libre (ya existen como datos).
- Menú de una app con la pulsación larga de OK: mover, ocultar, renombrar.
- Panel «Personalizar» (lateral o superpuesto).
- Estado de foco muy claro: se maneja solo con la cruceta del mando, sin ratón ni hover.

## Límites de la tele (obligatorios, el diseño se tiene que poder montar)
- Lienzo fijo de **1920×1080 a 60 Hz**. La tele va a 320 dpi (medido): **1 dp = 2 px**, así que la pantalla mide **960×540 dp**. Maqueta en píxeles a 1920×1080, pero en `tokens.md` da las medidas en dp (píxeles ÷ 2) y los textos en sp (igual).
- GPU modesta (Mali). Prohibido:
  - rotaciones o inclinaciones 3D;
  - desenfoque (blur) en tiempo real o que cambie cada fotograma;
  - dos imágenes a pantalla completa fundiéndose;
  - sombras grandes animadas.
  Sí se puede: degradados, texturas precalculadas, escala y opacidad, trazos finos y una luz o halo precalculado.
- Interfaz por debajo de 300 ms con `ease-out`. Las animaciones de ambiente pueden ser lentas. Respetar `prefers-reduced-motion`.
- Tipografías: solo las que haya en Android (Roboto en todas sus variantes, `sans-serif-thin`, `-light`, `-condensed`, `serif`, `monospace`) o una fuente libre (OFL) que se pueda incluir como .ttf. Si usas una externa, déjala en la carpeta de entrega.
- Nada de imágenes de Internet sin licencia. Para los iconos de las apps usa marcadores sencillos (la app real pondrá su propio banner).

## Entrega (ruta exacta)
Deja todo en `/home/larry/Proyectos/activos/smart-tv/launcher/docs/maqueta-v3/`:
1. `index.html`: maqueta autocontenida (HTML + CSS + JS, sin frameworks ni CDN) a 1920×1080, escalada a la ventana y **navegable con las flechas, Enter (OK), mantener Enter (menú) y Escape (Atrás)**. Debe incluir la pantalla principal, el foco moviéndose, el menú de una app y el panel Personalizar.
2. `tokens.md`: el sistema para montarlo en Android sin adivinar:
   - colores en hex con nombre y uso;
   - tipografías, tamaños en sp, pesos e interlineado;
   - rejilla y medidas en dp (márgenes, tamaño de tarjeta, separación, esquinas, grosor de trazos);
   - estados: reposo, foco, pulsado y deshabilitado;
   - cada animación con qué se mueve, duración en ms y curva (cubic-bezier), y qué ocurre si se interrumpe.
3. `capturas/`: PNG a 1920×1080 de cada estado (principal, foco en Tienda, menú de app, Personalizar).
4. `NOTAS.md`: dirección elegida y por qué, direcciones descartadas, y todo lo que no se ha podido expresar en la maqueta.
5. Si hay fuentes o texturas: `assets/`.

Cuando termines, haz commit en la rama `rediseno-v3` solo de `docs/maqueta-v3/` (mensaje en español) y no hagas push. Otra sesión de Claude montará el diseño en Android a partir de estos archivos: si algo no está en `tokens.md` o `NOTAS.md`, no existe.
