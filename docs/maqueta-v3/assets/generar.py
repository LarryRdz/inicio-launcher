#!/usr/bin/env python3
"""Genera las texturas precalculadas de Inicio v3 (fondo y grano satinado).

Uso: python3 -I generar.py <carpeta_salida>
Las dos imágenes se calculan una vez; en la tele no se recalcula nada por fotograma.
"""
import sys, random
from PIL import Image, ImageFilter

out = sys.argv[1] if len(sys.argv) > 1 else "."
W, H = 1920, 1080
random.seed(7)

# Fondo: casi negro neutro con la luz del pack ICONOS (arriba a la izquierda).
# Diagonal de #19191A a #070708 con una curva suave (no lineal: la luz cae rápido y se queda en penumbra).
def lerp(a, b, t): return a + (b - a) * t
A, B = (25, 25, 26), (7, 7, 8)
fondo = Image.new("RGB", (W, H))
px = fondo.load()
diag = (W * W + H * H) ** 0.5
for y in range(H):
    for x in range(W):
        t = (x * W + y * H) / (diag * diag)           # proyección sobre la diagonal, 0..1
        t = min(1.0, max(0.0, t)) ** 0.62            # la luz se apaga antes del centro
        # Grano gaussiano de ±1,6 niveles: tramado contra las bandas de 8 bits.
        g = random.gauss(0, 1.6)
        px[x, y] = tuple(int(round(lerp(A[i], B[i], t) + g)) for i in range(3))
fondo.save(f"{out}/fondo.png", optimize=True)

# Grano satinado para las tarjetas: tesela de 256 px, gris medio con ruido fino y
# un desenfoque de 0,6 px para que sea «papel», no «arena». Se aplica en luz suave al 7 %.
T = 256
g = Image.new("L", (T, T))
gp = g.load()
for y in range(T):
    for x in range(T):
        gp[x, y] = max(0, min(255, int(128 + random.gauss(0, 34))))
g = g.filter(ImageFilter.GaussianBlur(0.6))
g.save(f"{out}/grano.png", optimize=True)
print("fondo.png y grano.png generados en", out)
