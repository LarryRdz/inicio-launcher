# Inicio v3: estética nueva, tienda e integraciones (punto de partida)

Fecha: 2026-12-04 · Rama: `rediseno-v3` · Estado: **brief, pendiente de maqueta**.
Este documento recoge todo lo necesario para empezar la próxima sesión directamente por la maqueta.
Lo que es del aparato concreto (IP, ADB, métricas, paquetes desactivados) vive fuera del repo, en
`../firetv/` (`README.md`, `PLAN_RAM.md`, `changes.log`, `ftv.sh`).

## Qué se quiere
1. **Estética nueva desde cero** para Inicio en el Fire TV Stick 4K Max. Primero la maqueta; después un
   plan estructurado; después código.
2. **Integraciones**: que las apps que dependen de servicios de Amazon funcionen. Caso conocido: Twitch no
   inicia sesión (pantalla «Amazon Appstore connection failure»).
3. **Acceso a la tienda de aplicaciones** (Amazon Appstore) desde Inicio.
4. **Anti-objetivo**: romper el Portero. Hoy el botón Inicio del mando lleva siempre a Inicio (batería 11/11)
   y eso no puede empeorar.

## Diagnóstico ya hecho (2026-12-04)
- Twitch (`tv.twitch.android.viewer` 13.0.0.1) se instaló desde la tienda (`installer = com.amazon.venezia`)
  y la necesita para iniciar sesión. La tienda se desactivó el 2026-11-14 para ahorrar ~28 MB de RAM.
  ⇒ Reactivar `com.amazon.venezia` arregla Twitch **y** da acceso a la tienda.
- Con la tienda desactivada, el launcher de Amazon llena el log de errores cada 5 s
  (`VeneziaAppsLibraryRepos: Cursor was null … dev.larry.inicio`): otro motivo para reactivarla.
- Fire OS se actualizó a 8.1.8.6; volvió a activar `firebat`, `perfcollection`, `cloud9` y `bueller.music`.
  No afecta al rediseño, pero hay que contarlo en las medidas de RAM.

## Conflicto a resolver: el botón APPS
El botón APPS del mando lanza `amzn://apps/android`. Hoy lo atiende `Atajo` (abre LTube) porque la tienda
estaba apagada. Con la tienda activa habrá **dos** candidatos para ese enlace (Atajo y venezia); hay que
decidir cuál gana y comprobar que Android no muestre un selector. Opciones a valorar en el plan:
- APPS sigue abriendo LTube (Atajo con prioridad o venezia sin el filtro) y la tienda se abre desde Inicio
  con un intent explícito a venezia.
- APPS vuelve a abrir la tienda y LTube se abre desde Inicio.
**Decisión pendiente del usuario.**

## Lo que no se puede romper (Portero)
- `Portero.java`: servicio de accesibilidad que solo escucha `com.amazon.tv.launcher`
  (`res/xml/portero.xml`); al ver `HomeActivity_vNext` comprueba la ventana activa a 0/0,3/0,8/1,6/3 s y abre
  `Home` con el extra `dev.larry.inicio.portero`. `Portero.appAt` descarta comprobaciones antiguas cuando se
  abre una app a propósito (lo usa `Atajo`; **cualquier nuevo lanzador que abra apps desde fuera de Home
  debe hacer lo mismo**).
- No renombrar `Home`, `Portero` ni el paquete `dev.larry.inicio`: el servicio habilitado en el sistema es
  `dev.larry.inicio/dev.larry.inicio.Portero`. Reinstalar con `adb install` lo desactiva: instalar siempre con
  `../firetv/instalar.sh`, que lo reactiva.
- La tienda (venezia) es otro paquete: reactivarla no cambia lo que ve el Portero, pero hay que repetir la
  batería después (abrir la tienda y pulsar Inicio desde ella).
- No usar uiautomator/mobile-mcp para capturas (desconecta el Portero): `adb exec-out screencap -p`.
- **Batería de aceptación** (`../firetv/pruebas/prueba.sh`): Inicio corto, triple y ráfaga de 5 cada 0,3 s,
  desde una app, desde Inicio, desde la tienda y durante Calma → 11/11 en Inicio; pulsación larga → menú
  rápido de Fire TV; reinicio → arranca en Inicio.

## Restricciones técnicas de la tele (para que la maqueta sea realista)
- Interfaz a **1920×1080, 60 Hz**; se navega con cruceta (foco siempre visible, nada de ratón ni hover).
- GPU Mali modesta: nada de rotación 3D, ni `BlurMaskFilter` por fotograma, ni dos bitmaps a pantalla completa
  fundiéndose, ni tramado por fotograma; precalcular texturas. Medir siempre en caliente con `gfxinfo`
  (objetivo 0 % de fotogramas lentos navegando) y PSS de Inicio ≤ ~85 MB.
- RAM total 1,7 GB y el sistema vive al límite: cada efecto se paga.
- Código Java sin Gradle (`build.sh` en Docker); vista previa en el PC con Robolectric (`../preview/run.sh`).
- Lo que se conserva salvo que se diga lo contrario: Calma (salvapantallas), Atajo, Portero, configuración en
  `/sdcard/Inicio/config.json`. La TCL usa el mismo código: la estética nueva debe ir detrás de una clave
  de `config.json` (como hoy `"estilo": "unaluz"`) para no cambiarla sin querer.
- Movimiento: interfaz por debajo de 300 ms con `ease-out`; ambiente puede ser lento; respetar reduced-motion.

## Apps que importan (contenido real para la maqueta)
LTube, SmartTube, YouTube, Twitch, RTVE Play, Downloader, Ajustes, tienda de aplicaciones.
El usuario no usa Prime Video, Alexa por voz, Silk ni enviar desde el móvil. El sonido sale por un Echo
(audio multisala de Alexa): **no desactivar nada de Alexa ni de audio**.

## Historia de estilos (para no repetir)
v1 «luz que recorre el cristal» (cristal, reflejos) → Ambilight (luz de la app con foco) → «Una luz»
(sala a oscuras, una sola fuente de luz) → estuco veneciano con motas, reloj de placas `sans-serif-thin`
sin amarillo, Órbita. Preferencias conocidas: fondo oscuro, blanco neutro (nada de tonos amarillos/ámbar),
le gustaba el reflejo al enfocar, esquinas pequeñas. Capturas: `docs/screenshots/`, `../firetv/capturas/`.

## Pendiente de hablar antes de la maqueta
- **Qué no convence del Inicio actual / qué se quiere sentir al encender la tele** (pregunta abierta, sin
  respuesta todavía). Decide si es rediseño de lo que hay o una idea nueva.
- Qué hace el botón APPS (ver arriba).
- Si hay más integraciones rotas además de Twitch (probar inicio de sesión en cada app tras reactivar la tienda).

## Orden de trabajo acordado
1. Maqueta (navegador, 1920×1080, navegable con flechas) → el usuario elige dirección.
2. Diseño escrito y aprobado → plan estructurado (`superpowers:writing-plans`).
3. Implementación en `rediseno-v3`, reactivando la tienda y resolviendo APPS, con la batería del Portero
   tras cada cambio que toque lanzamientos.
