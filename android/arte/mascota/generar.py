"""Genera los modelos 3D de la mascota (huevo, cría, joven, adulto). Diseño propio.

    blender -b --factory-startup --python arte/mascota/generar.py -- app/src/main/assets/mascota

El cuerpo se esculpe como la unión suave de formas simples (campo de distancia con OpenVDB) y se le
suman cuernos, garras, alas y ojos como piezas aparte. Ejes: Y arriba, +Z hacia donde mira, +X su izquierda.

Formato .drg (little endian): "DRG1", u16 huesos, u16 vértices, u32 índices, f32 alto, f32 radio;
por hueso: i16 padre, u16 cero, 3×f32 pivote; por vértice (28 bytes): 3×f32 posición, 3×i8 normal + u8 material,
3×u8 color + u8 brillo, 2×i8 uv, 2×u8 huesos, u8 peso del primero, 3 bytes cero; luego los índices u16.
"""
import math
import os
import struct
import sys

import bpy
import numpy as np
import openvdb

HUESOS = ["raiz", "cuerpo", "cuello", "cabeza", "mandibula", "alaI", "alaI2", "alaD", "alaD2",
          "cola1", "cola2", "cola3", "moneda", "lagrima"]
B = {n: i for i, n in enumerate(HUESOS)}
PADRES = [-1, 0, 1, 2, 3, 1, 5, 1, 7, 1, 9, 10, 0, 3]

PIEL, CUERNO, MEMBRANA, OJO, METAL, GRIETA1, GRIETA2, GRIETA3, GOTA, BOCA, CASCARA = range(11)


def srgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float) / 255


NEGRO, GRIS, VIENTRE = srgb(0x2A2733), srgb(0x4A4558), srgb(0x857C8C)
HUESO, ROJO, VINO = srgb(0xD8CFBF), srgb(0xB41E28), srgb(0x7A1822)
ORO, CARNE = srgb(0xE0A02C), srgb(0x8E2430)
V = lambda *a: np.array(a, float)


def unit(v):
    return v / (np.linalg.norm(v, axis=-1, keepdims=True) + 1e-9)


# ---------- Mallas ----------

class Malla:
    def __init__(self):
        self.p, self.n, self.c, self.g, self.m, self.uv, self.b, self.w, self.f = ([] for _ in range(9))
        self.total = 0

    def add(self, p, n, f, color, mat, hueso, brillo=0.3, uv=None, peso=None):
        k = len(p)
        self.p.append(np.asarray(p, float))
        self.n.append(unit(np.asarray(n, float)))
        self.c.append(np.broadcast_to(color, (k, 3)).copy())
        self.g.append(np.broadcast_to(brillo, (k,)).copy())
        self.m.append(np.full(k, mat))
        self.uv.append(np.zeros((k, 2)) if uv is None else uv)
        if peso is None:
            i = B[hueso]
            self.b.append(np.tile([i, i], (k, 1)))
            self.w.append(np.ones(k))
        else:
            self.b.append(peso[0])
            self.w.append(peso[1])
        self.f.append(np.asarray(f, int) + self.total)
        self.total += k

    def escribir(self, ruta, pivotes):
        p, n, c, g, m, uv, b, w, f = (np.concatenate(x) for x in
                                      (self.p, self.n, self.c, self.g, self.m, self.uv, self.b, self.w, self.f))
        assert len(p) < 65536, len(p)
        d = np.zeros(len(p), dtype=[("p", "<f4", 3), ("n", "i1", 3), ("m", "u1"), ("c", "u1", 3), ("g", "u1"),
                                    ("uv", "i1", 2), ("b", "u1", 2), ("w", "u1"), ("z", "u1", 3)])
        d["p"], d["n"], d["m"] = p, np.round(n * 127), m
        d["c"], d["g"] = np.round(np.clip(c, 0, 1) * 255), np.round(np.clip(g, 0, 1) * 255)
        d["uv"], d["b"], d["w"] = np.round(np.clip(uv, -1, 1) * 127), b, np.round(w * 255)
        quieto = b[:, 0] != B["moneda"]
        alto = p[quieto][:, 1].max()
        radio = np.hypot(p[quieto][:, 0], p[quieto][:, 2]).max()
        with open(ruta, "wb") as s:
            s.write(b"DRG1" + struct.pack("<HHIff", len(HUESOS), len(p), f.size, alto, radio))
            for nombre, padre in zip(HUESOS, PADRES):
                s.write(struct.pack("<hHfff", padre, 0, *pivotes.get(nombre, (0, 0, 0))))
            s.write(d.tobytes())
            s.write(f.astype("<u2").tobytes())
        print(f"MODELO {os.path.basename(ruta)}: {len(p)} vertices, {len(f)} triangulos, "
              f"{os.path.getsize(ruta) // 1024} KB, alto {alto:.2f}, radio {radio:.2f}")


def curva(pts, n):
    """Catmull-Rom por los puntos (de cualquier dimensión)."""
    pts = np.asarray(pts, float)
    q = np.vstack([2 * pts[0] - pts[1], pts, 2 * pts[-1] - pts[-2]])
    out = []
    for t in np.linspace(0, len(pts) - 1, n):
        i = min(int(t), len(pts) - 2)
        u = t - i
        a, b, c, d = q[i:i + 4]
        out.append(0.5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u ** 3))
    return np.array(out)


def tubo(M, pts, radios, color, mat, hueso, n=14, lados=9, brillo=0.6, anillos=0, aplana=1.0, color2=None, peso=None):
    """Tubo que sigue la curva; termina en punta si el último radio es casi cero."""
    c = curva(np.column_stack([np.asarray(pts, float), radios]), n)
    ctr, r = c[:, :3], np.maximum(c[:, 3], 0.001)
    t = unit(np.gradient(ctr, axis=0))
    lado = np.cross(t[0], V(0, 1, 0.01))
    if np.linalg.norm(lado) < 1e-3:
        lado = V(1, 0, 0)
    P, N, C, F = [], [], [], []
    for i in range(n):
        lado = unit(lado - t[i] * lado.dot(t[i]))
        alto = np.cross(t[i], lado)
        k = 1 + (0.13 * math.sin(i / (n - 1) * anillos * 2 * math.pi) if anillos else 0)
        for j in range(lados):
            a = 2 * math.pi * j / lados
            o = lado * math.cos(a) * aplana + alto * math.sin(a)
            P.append(ctr[i] + o * r[i] * k)
            N.append(lado * math.cos(a) / aplana + alto * math.sin(a))
            C.append(color if color2 is None else color + (color2 - color) * (i / (n - 1)))
            if i < n - 1:
                x, y = i * lados + j, i * lados + (j + 1) % lados
                F += [(x, x + lados, y), (y, x + lados, y + lados)]
    for extremo, s in ((0, -1), (n - 1, 1)):
        P.append(ctr[extremo] + t[extremo] * r[extremo] * 0.6 * s)
        N.append(t[extremo] * s)
        C.append(C[extremo * lados])
        base = extremo * lados
        for j in range(lados):
            tri = (len(P) - 1, base + j, base + (j + 1) % lados)
            F.append(tri if s < 0 else (tri[0], tri[2], tri[1]))
    P = np.array(P)
    M.add(P, N, F, np.array(C), mat, hueso, brillo, peso=peso(P) if peso else None)


def esfera(M, c, r, color, mat, hueso, ejes=None, n=14, brillo=0.6, uv=False, espejo=1):
    ejes = np.eye(3) if ejes is None else ejes
    P, N, U, F = [], [], [], []
    for i in range(n + 1):
        for j in range(n * 2):
            a, b = math.pi * i / n, math.pi * j / n
            s = V(math.sin(a) * math.cos(b), math.sin(a) * math.sin(b), math.cos(a))
            P.append(c + (s * r) @ ejes)
            N.append((s / r) @ ejes)
            U.append((s[0] * espejo, s[1]) if s[2] > -0.05 else (unit(s[:2] + 1e-6) * V(espejo, 1)))
            if i < n:
                k = n * 2
                x, y = i * k + j, i * k + (j + 1) % k
                F += [(x, x + k, y), (y, x + k, y + k)]
    M.add(P, N, F, color, mat, hueso, brillo, uv=np.array(U) if uv else None)


# ---------- Escultura por distancia ----------

class Escultura:
    """Unión suave de elipsoides y conos redondeados, cada uno atado a un hueso."""

    def __init__(self):
        self.formas = []

    def elipse(self, c, r, hueso, k=0.08, lados=False):
        for s in ((1, -1) if lados else (1,)):
            c2, r2 = np.asarray(c, float) * V(s, 1, 1), np.asarray(r, float)

            def d(p, c2=c2, r2=r2):
                q = p - c2
                a = np.linalg.norm(q / r2, axis=-1)
                g = np.linalg.norm(q / (r2 * r2), axis=-1)
                return np.where(a < 1e-4, -r2.min(), a * (a - 1) / np.maximum(g, 1e-6))
            self.formas.append((d, B[hueso], k))
        return self

    def cono(self, a, b, ra, rb, hueso, k=0.06, lados=False):
        for s in ((1, -1) if lados else (1,)):
            a2, b2 = np.asarray(a, float) * V(s, 1, 1), np.asarray(b, float) * V(s, 1, 1)

            def d(p, a2=a2, b2=b2):
                ab = b2 - a2
                t = np.clip(((p - a2) @ ab) / (ab @ ab), 0, 1)
                return np.linalg.norm(p - a2 - t[..., None] * ab, axis=-1) - (ra + (rb - ra) * t)
            self.formas.append((d, B[hueso], k))
        return self

    def cadena(self, pts, radios, huesos, k=0.06, n=16):
        c = curva(np.column_stack([np.asarray(pts, float), radios]), n)
        for i in range(n - 1):
            h = huesos[min(len(huesos) - 1, i * len(huesos) // (n - 1))]
            self.cono(c[i, :3], c[i + 1, :3], c[i, 3], c[i + 1, 3], h, k)
        return self

    def dist(self, p):
        total = None
        for d, _, k in self.formas:
            x = d(p)
            if total is None:
                total = x
            else:
                h = np.maximum(k - np.abs(total - x), 0) / k
                total = np.minimum(total, x) - h * h * k * 0.25
        return total

    def pesos(self, p, suave=0.05):
        """Los dos huesos más cercanos de cada punto y cuánto manda el primero."""
        w = np.zeros((len(p), len(HUESOS)))
        for d, h, _ in self.formas:
            w[:, h] = np.maximum(w[:, h], np.exp(-np.maximum(d(p), -0.03) / suave))
        orden = np.argsort(-w, axis=1)[:, :2]
        a, b = np.take_along_axis(w, orden, 1).T
        return orden, a / (a + b + 1e-12)

    def normales(self, p, relieve=None, e=0.004):
        f = (lambda q: self.dist(q) - relieve(q)) if relieve else self.dist
        return unit(np.stack([f(p + e * np.eye(3)[i]) - f(p - e * np.eye(3)[i]) for i in range(3)], -1))

    def malla(self, lo, hi, paso, triangulos, relieve=None):
        ejes = [np.arange(lo[i], hi[i], paso) for i in range(3)]
        campo = np.empty([len(e) for e in ejes], np.float32)
        yz = np.stack(np.meshgrid(ejes[1], ejes[2], indexing="ij"), -1)
        for i, x in enumerate(ejes[0]):
            p = np.concatenate([np.full(yz.shape[:2] + (1,), x), yz], -1)
            d = self.dist(p)
            if relieve:
                cerca = np.abs(d) < 0.08
                if cerca.any():
                    d[cerca] -= relieve(p[cerca])
            campo[i] = d
        g = openvdb.FloatGrid(1.0)
        g.copyFromArray(np.clip(campo, -4 * paso, 4 * paso))
        pts, quads = g.convertToQuads(0.0)
        pts = pts * paso + np.asarray(lo, float)
        me = bpy.data.meshes.new("cuerpo")
        me.from_pydata(pts.tolist(), [], quads.tolist())
        ob = bpy.data.objects.new("cuerpo", me)
        bpy.context.scene.collection.objects.link(ob)
        bpy.context.view_layer.objects.active = ob
        ob.modifiers.new("t", "TRIANGULATE")
        r = ob.modifiers.new("d", "DECIMATE")
        r.ratio = min(1.0, triangulos / (2 * len(quads)))
        ev = ob.evaluated_get(bpy.context.evaluated_depsgraph_get()).to_mesh()
        ev.calc_loop_triangles()
        p = np.array([v.co[:] for v in ev.vertices])
        f = np.array([t.vertices[:] for t in ev.loop_triangles])
        n = self.normales(p, relieve)
        cara = np.cross(p[f[:, 1]] - p[f[:, 0]], p[f[:, 2]] - p[f[:, 0]])
        if np.mean(np.sum(cara * n[f[:, 0]], 1)) < 0:
            f = f[:, ::-1]
        return p, n, f


def suaviza(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


# ---------- Dragón ----------

def cola_en(c, t):
    return curva(c, 60)[int(t * 59)]


def dragon(M, e):
    """[e] trae las proporciones de la etapa."""
    H, hr = V(*e["cabeza"]), e["rcabeza"]          # centro y radio de la cabeza
    caderas, pecho = V(*e["caderas"]), V(*e["pecho"])
    rc, rp = V(*e["rcaderas"]), V(*e["rpecho"])
    nuca = H + V(0, -0.55, -0.35) * hr
    base_cuello = pecho + V(0, rp[1] * 0.55, -0.02)
    ho = e["hocico"]                               # largo del hocico, en radios de cabeza
    grosor = e["cuello"]

    s = Escultura()
    s.elipse(caderas, rc, "cuerpo", 0.1).elipse(pecho, rp, "cuerpo", 0.16)
    medio = (base_cuello + nuca) / 2 + V(0, 0, e["curva"])
    s.cadena([base_cuello, medio, nuca], [grosor * 1.35, grosor, grosor * 0.95], ["cuerpo", "cuello", "cuello"], 0.1, 7)
    # Cabeza: cráneo, pómulos, cejas y hocico. La mandíbula va aparte para poder abrirla
    s.elipse(H, V(0.98, 0.86, 1.0) * hr, "cabeza", 0.08)
    s.elipse(H + V(0.52, -0.22, 0.38) * hr, V(0.36, 0.34, 0.45) * hr, "cabeza", 0.06, True)
    punta = H + V(0, -0.24, 0.72 + ho) * hr
    s.cono(H + V(0, -0.10, 0.45) * hr, punta, 0.46 * hr, e["nariz"] * hr, "cabeza", 0.05)
    s.elipse(punta + V(0, 0.02, 0.02) * hr, V(1.15, 0.8, 1.0) * e["nariz"] * hr, "cabeza", 0.04)
    s.elipse(punta + V(0.14, 0.62 * e["nariz"], 0.10) * hr, V(0.10, 0.09, 0.13) * hr, "cabeza", 0.03, True)
    s.cono(H + V(0.24, 0.36, 0.86) * hr, H + V(0.80, 0.60, 0.40) * hr, 0.10 * hr, 0.13 * hr, "cabeza", 0.04, True)
    # Piernas: sentado, con los muslos a los lados
    m = V(*e["muslo"])
    s.elipse(m, V(*e["rmuslo"]), "cuerpo", 0.07, True)
    pie = V(*e["pie"])
    rpie = e["rpie"]
    s.elipse(pie, V(0.85, 0.62, 1.35) * rpie, "raiz", 0.05, True)
    for dx in (-0.5, 0.05, 0.6):
        s.elipse(pie + V(dx, -0.12, 1.15 - abs(dx) * 0.3) * rpie, V(0.34, 0.42, 0.48) * rpie, "raiz", 0.025, True)
    # Brazos
    hombro, codo, mano = (V(*x) for x in e["brazo"])
    ra = e["rbrazo"]
    s.cono(hombro, codo, ra * 1.35, ra, "cuerpo", 0.06, True).cono(codo, mano, ra, ra * 0.72, "cuerpo", 0.03, True)
    s.elipse(mano, V(1, 0.85, 1) * ra, "cuerpo", 0.03, True)
    for dx in (-0.6, 0, 0.6):
        s.elipse(mano + V(dx, -0.35, 0.75) * ra, V(0.33, 0.33, 0.6) * ra, "cuerpo", 0.02, True)
    # Cola: sale atrás y rodea el cuerpo
    s.cadena(e["cola"], e["rcola"], ["cuerpo", "cola1", "cola1", "cola2", "cola2", "cola3", "cola3"], 0.07, 15)

    zmax = np.interp  # atajo

    def frente(p):
        """1 en el vientre y la garganta, 0 en el resto."""
        y = p[:, 1]
        centro_z = zmax(y, [caderas[1], pecho[1], base_cuello[1], nuca[1]], [caderas[2], pecho[2], base_cuello[2], nuca[2]])
        ancho = zmax(y, [0.05, caderas[1], pecho[1], base_cuello[1], nuca[1]],
                     [rc[0] * .45, rc[0] * .66, rp[0] * .62, grosor * .8, grosor * .5])
        a = suaviza(ancho, ancho * 0.86, np.abs(p[:, 0])) * suaviza(0.0, 0.05, p[:, 2] - centro_z - 0.05)
        return a * suaviza(nuca[1] + 0.05, nuca[1] - 0.05, y) * suaviza(0.03, 0.08, y)

    paso_placa = e["placa"]

    def relieve(p):
        """Placas del vientre y escamas apenas marcadas en lomo y muslos."""
        v = frente(p)
        x = (p[:, 1] + 0.35 * p[:, 0] ** 2) / paso_placa
        placa = (x - np.floor(x))
        alto = (np.minimum(placa / 0.82, (1 - placa) / 0.18)) * 0.016
        return v * alto

    lo, hi = V(*e["caja"][0]), V(*e["caja"][1])
    p, n, f = s.malla(lo, hi, e["paso"], e["tris"], relieve)
    v = frente(p)[:, None]
    lomo = suaviza(0.1, 0.9, n[:, 1])[:, None] * 0.35
    color = NEGRO + (GRIS - NEGRO) * lomo
    y = (p[:, 1] + 0.35 * p[:, 0] ** 2) / paso_placa
    surco = suaviza(0.0, 0.16, np.minimum(y - np.floor(y), np.ceil(y) - y))[:, None]
    color = color * (1 - v) + (VIENTRE * (0.55 + 0.45 * surco)) * v
    M.add(p, n, f, color, PIEL, None, 0.35 + 0.15 * v[:, 0], peso=s.pesos(p))

    # Mandíbula
    j = Escultura()
    bisagra = H + V(0, -0.54, 0.25) * hr
    pj = punta + V(0, -0.36, -0.08) * hr
    j.cono(bisagra + V(0, 0, 0.05) * hr, pj, 0.36 * hr, e["nariz"] * 0.82 * hr, "mandibula", 0.05)
    j.elipse(bisagra + V(0.22, 0.02, 0.1) * hr, V(0.28, 0.24, 0.36) * hr, "mandibula", 0.05, True)
    p, n, f = j.malla(bisagra - hr * 1.0, pj + hr * 0.6, hr * 0.05, 1400)
    arriba = suaviza(0.55, 0.85, n[:, 1])[:, None]
    M.add(p, n, f, NEGRO * 1.15 + (CARNE - NEGRO * 1.15) * arriba, PIEL, "mandibula", 0.35)
    # Lengua y dientes
    lz = lambda t, y=0.0, x=0.0: bisagra + (pj - bisagra) * t + V(x, y, 0) * hr
    tubo(M, [lz(0.1, .22), lz(0.55, .26), lz(0.95, .2)], [.12 * hr, .11 * hr, .03 * hr], ROJO, BOCA, "mandibula", 8, 8, 0.5, aplana=1.5)
    for lado in (1, -1):
        for t, tam in e["dientes"]:
            b = H + (punta - H) * t + V(lado * (0.40 - 0.16 * t), -0.24, 0) * hr
            tubo(M, [b, b + V(lado * .02, -0.09, 0.0) * hr * tam, b + V(0, -0.20, 0.02) * hr * tam],
                 [0.055 * hr * tam, 0.04 * hr * tam, 0.002], HUESO, CUERNO, "cabeza", 5, 6)

    for lado in (1, -1):
        esfera(M, punta + V(lado * 0.17, 0.62 * e["nariz"] + 0.02, 0.20) * hr, V(.05, .035, .05) * hr, NEGRO * 0.2, BOCA, "cabeza", n=6, brillo=0.1)

    # Ojos: el iris, la pupila y los párpados los pinta el sombreador con las uv
    for lado in (1, -1):
        d = unit(V(lado * e["mira"], 0.10, 0.80))
        lx = unit(np.cross(V(0, 1, 0), d))
        ejes = np.stack([lx, np.cross(d, lx), d])
        c = H + V(lado * e["ojox"], 0.17, 0.60) * hr
        t = e["ojo"] * hr
        esfera(M, c, V(t, t * 0.92, t * 0.62), NEGRO, OJO, "cabeza", ejes, 16, 1.0, True, -lado)
        c2 = c + (lx * -lado * 0.2 - np.cross(d, lx) * 0.95) * t + d * t * 0.35
        if lado > 0:
            lagrima = c2
            esfera(M, c2 + V(0, -0.05, 0.02) * hr, V(.075, .11, .06) * hr, srgb(0x6EAAFF), GOTA, "lagrima", ejes, 8, 1.0)

    # Cuernos
    for lado in (1, -1):
        for base, pts, r in e["cuernos"]:
            q = [H + V(lado * (base[0] + x), base[1] + y, base[2] + z) * hr for x, y, z in pts]
            rs = list(np.linspace(1, 0.45, len(q) - 1) * r * hr) + [0.002]
            tubo(M, q, rs, srgb(0x8F8577), CUERNO, "cabeza", 22, 10, 0.55, 7, color2=srgb(0xEFE7D8))

    # Garras
    for lado in (1, -1):
        for dx in (-0.5, 0.05, 0.6):
            b = (pie + V(dx, -0.10, 1.48 - abs(dx) * 0.3) * rpie) * V(lado, 1, 1)
            tubo(M, [b, b + V(0, 0.06, 0.24) * rpie, b + V(0, -0.22, 0.48) * rpie], [.2 * rpie, .15 * rpie, .002], HUESO, CUERNO, "raiz", 7, 7)
        for dx in (-0.6, 0, 0.6):
            b = (mano + V(dx, -0.40, 1.15) * ra) * V(lado, 1, 1)
            tubo(M, [b, b + V(0, -.1, .3) * ra, b + V(0, -0.5, .45) * ra], [.2 * ra, .14 * ra, .002], HUESO, CUERNO, "cuerpo", 6, 6)

    # Púas del lomo: de la nuca a la cola, apoyadas en la superficie
    camino = curva(np.vstack([H + V(0, 0.4, -0.7) * hr, nuca + V(0, 0, -0.1), base_cuello + V(0, 0, -rp[2] * .6),
                              pecho + V(0, 0, -rp[2]), caderas + V(0, 0.1, -rc[2]), np.array(e["cola"])[2:]]), e["puas"] + 2)[:-1]
    for i, q in enumerate(camino):
        t = i / (len(camino) - 1)
        eje = unit(camino[min(i + 1, len(camino) - 1)] - camino[max(i - 1, 0)])
        fuera = unit(np.cross(np.cross(eje, V(0, 1, 0) if t > 0.55 else V(0, 0.2, -1)), eje))
        x = q - fuera * 0.05
        for _ in range(40):                      # avanza hasta salir del cuerpo
            dd = s.dist(x[None])[0]
            if abs(dd) < 0.002:
                break
            x = x - fuera * dd
        tam = e["pua"] * (0.55 + 0.45 * math.sin(math.pi * min(1, t * 1.25 + 0.12))) * (1 - 0.35 * t)
        tubo(M, [x - fuera * 0.03, x + fuera * tam * .6 + eje * tam * .15, x + fuera * tam + eje * tam * 0.55],
             [tam * .30, tam * .2, .002], ROJO * 0.75, CUERNO, None, 7, 7, 0.5, aplana=0.55, color2=ROJO * 1.15,
             peso=lambda P, x=x: tuple(np.repeat(a, len(P), 0) for a in s.pesos(x[None])))
    # Punta de la cola: una hoja
    c = np.array(e["cola"], float)
    fin, eje = c[-1], unit(c[-1] - c[-2])
    q = e["pua"]
    tubo(M, [fin - eje * .05, fin + eje * q * .15, fin + eje * q * .55, fin + eje * q * 1.3, fin + eje * q * 2.3],
         [e["rcola"][-1] * .8, q * .28, q * .74, q * .42, .002],
         ROJO * 0.6, CUERNO, "cola3", 18, 10, 0.4, aplana=0.32, color2=ROJO * 1.05)

    alas(M, e)
    boca = punta + V(0, -0.2, 0.05) * hr
    moneda(M, V(0, 0, 0), 0.13, "moneda", V(0, 0, 1))
    return {"cuerpo": (0, 0.1, 0), "cuello": tuple(base_cuello), "cabeza": tuple(nuca), "mandibula": tuple(bisagra),
            "alaI": tuple(e["ala"][0]), "alaI2": tuple(e["ala"][1]),
            "alaD": tuple(V(*e["ala"][0]) * V(-1, 1, 1)), "alaD2": tuple(V(*e["ala"][1]) * V(-1, 1, 1)),
            "cola1": tuple(c[1]), "cola2": tuple(cola_en(c, .45)), "cola3": tuple(cola_en(c, .72)),
            "moneda": tuple(boca), "lagrima": tuple(lagrima)}


def alas(M, e):
    hombro, muneca, *puntas = (V(*x) for x in e["ala"])
    r = e["rala"]
    for lado in (1, -1):
        L = V(lado, 1, 1)
        h1, h2 = ("alaI", "alaI2") if lado > 0 else ("alaD", "alaD2")

        def peso(P, h1=h1, h2=h2, L=L):
            """Del hombro a la muñeca manda el primer hueso; de ahí afuera, el segundo."""
            q = np.asarray(P) * L
            t = suaviza(0.35, 1.1, (q - hombro) @ (muneca - hombro) / ((muneca - hombro) @ (muneca - hombro)))
            return np.tile([B[h1], B[h2]], (len(q), 1)), 1 - t

        codo = (hombro + muneca) / 2 + V(0.02, -0.10, -0.05) * r * 14
        tubo(M, [hombro * L, codo * L, muneca * L], [r * 1.5, r * 1.1, r], NEGRO * 1.1, PIEL, None, 14, 9, 0.4, peso=peso)
        dedos = []
        for p in puntas[:-1]:
            medio = (muneca + p) / 2 + unit(p - muneca)[[1, 0, 2]] * V(1, -1, 0) * -0.07 * np.linalg.norm(p - muneca)
            q = curva([muneca, medio, p], 13)
            dedos.append(q)
            tubo(M, [muneca * L, medio * L, p * L], [r * .85, r * .55, r * .12], NEGRO * 1.2, PIEL, None, 13, 7, 0.4, peso=peso)
        # El último borde de la membrana baja por el costado del cuerpo
        dedos.append(curva([muneca, codo * .75 + puntas[-1] * .25, puntas[-1]], 13))
        g = muneca + V(0.02, 0.05, 0.02) * r * 14
        tubo(M, [muneca * L, (muneca + g) / 2 * L, (g + V(.02, .05, .03)) * L], [r * .9, r * .6, .002], HUESO, CUERNO, h2, 7, 7)
        for a, b in zip(dedos, dedos[1:]):
            nu, nv = 13, 9
            P = np.zeros((nu, nv, 3))
            C = np.zeros((nu, nv, 3))
            for i in range(nu):
                u = i / (nu - 1)
                for k in range(nv):
                    w = k / (nv - 1)
                    arco = 4 * w * (1 - w)
                    u2 = u * (1 - 0.20 * arco)          # borde festoneado
                    x = u2 * (nu - 1)
                    i0 = min(int(x), nu - 2)
                    pa = a[i0] + (a[i0 + 1] - a[i0]) * (x - i0)
                    pb = b[i0] + (b[i0 + 1] - b[i0]) * (x - i0)
                    P[i, k] = pa + (pb - pa) * w + V(0, 0, -0.10) * arco * u * np.linalg.norm(a[-1] - b[-1])
                    C[i, k] = VINO + (ROJO - VINO) * (0.75 * u * arco + .1)
            du, dv = np.gradient(P, axis=0), np.gradient(P, axis=1)
            du[0] = du[1]
            dv[0] = dv[1]
            N = unit(np.cross(du, dv)).reshape(-1, 3)
            P = P.reshape(-1, 3) * L
            N = N * L
            F = [(i * nv + k, (i + 1) * nv + k, i * nv + k + 1) for i in range(nu - 1) for k in range(nv - 1)]
            F += [(i * nv + k + 1, (i + 1) * nv + k, (i + 1) * nv + k + 1) for i in range(nu - 1) for k in range(nv - 1)]
            M.add(P, N, F, C.reshape(-1, 3), MEMBRANA, None, 0.35, peso=peso(P))


def moneda(M, c, r, hueso, eje, n=20):
    eje = unit(np.asarray(eje, float))
    a = unit(np.cross(eje, V(0.31, 0.95, 0.11)))
    b = np.cross(eje, a)
    perfil = [(0, .13, 1, 0), (.72, .13, 1, 0), (.72, .13, .7, -.7), (.80, .2, .7, -.7), (.80, .2, 1, 0), (.95, .2, 1, 0),
              (1, .15, .4, 1), (1, -.15, -.4, 1), (.95, -.2, -1, 0), (.8, -.2, -1, 0), (.72, -.13, -1, 0), (0, -.13, -1, 0)]
    P, N, F = [], [], []
    for i, (rr, h, ne, nr) in enumerate(perfil):
        for j in range(n):
            t = 2 * math.pi * j / n
            o = a * math.cos(t) + b * math.sin(t)
            P.append(c + (o * rr + eje * h) * r)
            N.append(eje * ne + o * nr)
            if i < len(perfil) - 1:
                x, y = i * n + j, i * n + (j + 1) % n
                F += [(x, x + n, y), (y, x + n, y + n)]
    M.add(P, N, F, ORO, METAL, hueso, 0.9)


# ---------- Huevo ----------

def huevo(M):
    """Huevo con escamas sobre un nido de monedas. Las grietas son vetas que el sombreador enciende según la XP."""
    alto, ancho, cy = 0.62, 0.47, 0.70

    def radio(t):       # t: 0 arriba, pi abajo
        return ancho * math.sin(t) * (1 + 0.16 * math.cos(t) * -1)

    def sup(a, h, alza):
        """Punto y normal de la cáscara: ángulo alrededor (0 = frente), altura -1..1 y cuánto sobresale."""
        t = math.acos(np.clip(h, -1, 1))
        r = radio(t)
        nn = unit(V(math.sin(a) * math.sin(t) / ancho, math.cos(t) / alto, math.cos(a) * math.sin(t) / ancho))
        return V(r * math.sin(a), cy + alto * math.cos(t), r * math.cos(a)) + nn * alza, nn

    def escama(a0, t0, da, dt):
        """Un escudo que termina en punta hacia abajo, con quilla al centro y el borde levantado."""
        P, N, C, F = [], [], [], []
        nu, nv = 7, 7
        for i in range(nv):
            v = i / (nv - 1)
            medio = (1 - max(0.0, (v - 0.45) / 0.55) ** 1.8) * min(1.0, 0.8 + v)
            for j in range(nu):
                u = j / (nu - 1) * 2 - 1
                alza = 0.004 + 0.030 * v + 0.012 * (1 - abs(u)) * math.sin(math.pi * min(1, v * 0.9 + .1)) - 0.012 * abs(u) ** 3
                q, nn = sup(a0 + u * da * medio, math.cos(min(math.pi, t0 + v * dt)), alza)
                P.append(q)
                N.append(nn)
                C.append(srgb(0x2A2436) + (srgb(0x6A5478) - srgb(0x2A2436)) * (v ** 1.5) * (1 - .35 * abs(u)))
                if i < nv - 1 and j < nu - 1:
                    x = i * nu + j
                    F += [(x, x + nu, x + 1), (x + 1, x + nu, x + nu + 1)]
        P, N = np.array(P), np.array(N)
        G = P.reshape(nv, nu, 3)
        g = np.cross(np.gradient(G, axis=0), np.gradient(G, axis=1)).reshape(-1, 3)
        g = np.where(np.sum(g * N, 1, keepdims=True) < 0, -g, g)
        M.add(P, unit(g) + N * 0.25, F, np.array(C), CASCARA, "cuerpo", 0.55)

    n = 24                          # fondo liso debajo de las escamas
    Pf, Nf = zip(*(sup(2 * math.pi * j / (n * 2), math.cos(math.pi * i / n), 0) for i in range(n + 1) for j in range(n * 2)))
    Ff = []
    for i in range(n):
        for j in range(n * 2):
            x, y = i * n * 2 + j, i * n * 2 + (j + 1) % (n * 2)
            Ff += [(x, x + n * 2, y), (y, x + n * 2, y + n * 2)]
    M.add(Pf, Nf, Ff, srgb(0x1C1824), CASCARA, "cuerpo", 0.3)
    filas = 15
    for k in range(filas):
        t0 = 0.06 + (math.pi * 0.86) * k / filas
        cuantas = max(6, round(radio(t0 + 0.12) * 2 * math.pi / 0.150))
        for i in range(cuantas):
            escama(2 * math.pi * (i + 0.5 * (k % 2)) / cuantas, t0 - 0.03, math.pi / cuantas * 1.04, 0.36)

    def grieta(mat, puntos, ancho0):
        """Una veta en zigzag sobre la cáscara: puntos (ángulo alrededor, altura -1..1)."""
        c = np.array(puntos, float)
        fin = []
        for a, b in zip(c, c[1:]):
            fin += [a + (b - a) * u for u in np.linspace(0, 1, 5)[:-1]]
        fin = np.array(fin + [c[-1]])
        P, N, F = [], [], []
        m = len(fin)
        d = unit(np.gradient(fin, axis=0))
        for i in range(m):
            w = ancho0 * math.sin(math.pi * (0.06 + 0.9 * i / (m - 1))) ** 0.7
            for s in (-1, 0, 1):
                q, nn = sup(fin[i, 0] - d[i, 1] * w * s, fin[i, 1] + d[i, 0] * w * s * .8, 0.056 if s == 0 else 0.044)
                P.append(q)
                N.append(nn)
        for i in range(m - 1):
            for s in (0, 1):
                a = i * 3 + s
                F += [(a, a + 1, a + 3), (a + 1, a + 4, a + 3)]
        M.add(P, N, F, ROJO, mat, "cuerpo", 1.0)

    grieta(GRIETA1, [(-.05, .82), (.12, .66), (-.10, .52), (.10, .36), (-.04, .22), (.13, .08)], .045)
    grieta(GRIETA2, [(-.10, .52), (-.32, .44), (-.42, .26), (-.62, .22), (-.72, .04)], .04)
    grieta(GRIETA2, [(-.04, .22), (-.20, .06), (-.14, -.10), (-.30, -.24)], .035)
    grieta(GRIETA3, [(.10, .36), (.34, .40), (.46, .24), (.70, .28), (.84, .12), (1.05, .14)], .045)
    grieta(GRIETA3, [(.13, .08), (.32, -.04), (.28, -.20), (.48, -.34)], .04)
    grieta(GRIETA3, [(.12, .66), (.40, .70), (.62, .58)], .035)

    azar = np.random.default_rng(7)
    for i in range(46):         # nido de monedas
        a = i * 2.399963
        cerca = i / 46
        r = 0.30 + 0.40 * cerca + azar.uniform(-.03, .03)
        y = 0.20 * (1 - cerca) + 0.035 + azar.uniform(0, .03)
        fuera = V(math.cos(a), 0, math.sin(a))
        moneda(M, V(r * math.cos(a), y, r * math.sin(a)), 0.135, "raiz",
               V(0, 1, 0) + fuera * azar.uniform(.1, .75) + azar.normal(0, .12, 3), 16)
    moneda(M, V(0, 0, 0), 0.13, "moneda", V(0, 0, 1))
    return {"cuerpo": (0, 0.1, 0), "moneda": (0, 1.5, 0)}


# ---------- Etapas ----------

CRIA = dict(
    cabeza=(0, 1.02, 0.12), rcabeza=0.36, hocico=0.22, nariz=0.27, mira=0.42, ojox=0.50, cuello=0.17, curva=0.0, ojo=0.40, placa=0.085,
    caderas=(0, 0.32, -0.04), rcaderas=(.30, .30, .28), pecho=(0, 0.55, 0.02), rpecho=(.22, .24, .20),
    muslo=(.24, .20, .10), rmuslo=(.13, .17, .19), pie=(.25, .075, .26), rpie=.115,
    brazo=[(.19, .60, .10), (.27, .49, .20), (.20, .44, .31)], rbrazo=.055,
    cola=[(0, .22, -.20), (.05, .14, -.40), (.26, .10, -.48), (.47, .13, -.38), (.60, .27, -.30)], rcola=[.17, .12, .085, .055, .025],
    cuernos=[((.40, .62, -.15), [(0, 0, 0), (.08, .28, -.10), (.10, .46, -.28)], .15)],
    dientes=[(.95, 1.0)], puas=11, pua=.13,
    ala=[(.13, .68, -.14), (.40, .98, -.26), (.68, .86, -.32), (.60, .62, -.32), (.16, .48, -.20)], rala=.028,
    caja=((-.8, -.04, -.75), (.8, 1.45, .75)), paso=.0125, tris=13000)

JOVEN = dict(
    cabeza=(0, 1.42, 0.20), rcabeza=0.27, hocico=0.72, nariz=0.24, mira=0.62, ojox=0.55, cuello=0.135, curva=-0.05, ojo=0.37, placa=0.085,
    caderas=(0, 0.38, -0.10), rcaderas=(.32, .34, .33), pecho=(0, 0.76, 0.02), rpecho=(.25, .30, .23),
    muslo=(.29, .27, .08), rmuslo=(.15, .23, .25), pie=(.31, .08, .32), rpie=.125,
    brazo=[(.22, .88, .10), (.33, .68, .22), (.24, .60, .38)], rbrazo=.062,
    cola=[(0, .24, -.32), (.05, .13, -.62), (.38, .10, -.78), (.72, .10, -.56), (.84, .14, -.20), (.78, .20, .08)],
    rcola=[.20, .145, .11, .08, .05, .02],
    cuernos=[((.42, .60, -.25), [(0, 0, 0), (.10, .34, -.34), (.14, .60, -.80), (.10, .98, -1.12)], .14),
             ((.78, .10, -.35), [(0, 0, 0), (.16, .02, -.28), (.24, .10, -.58)], .09)],
    dientes=[(.70, .8), (.97, 1.15)], puas=17, pua=.17,
    ala=[(.10, .92, -.12), (.62, 1.52, -.42), (1.10, 1.40, -.52), (1.12, .98, -.54), (.82, .70, -.50), (.14, .56, -.30)], rala=.036,
    caja=((-1.0, -.04, -1.0), (1.05, 1.80, .85)), paso=.0135, tris=17000)

ADULTO = dict(
    cabeza=(0, 1.98, 0.32), rcabeza=0.25, hocico=1.15, nariz=0.23, mira=0.66, ojox=0.60, cuello=0.155, curva=-0.10, ojo=0.38, placa=0.095,
    caderas=(0, 0.46, -0.14), rcaderas=(.38, .42, .40), pecho=(0, 0.98, 0.02), rpecho=(.33, .37, .29),
    muslo=(.36, .33, .08), rmuslo=(.18, .29, .31), pie=(.39, .095, .38), rpie=.150,
    brazo=[(.30, 1.14, .10), (.46, .88, .22), (.34, .76, .46)], rbrazo=.082,
    cola=[(0, .28, -.42), (.05, .16, -.78), (.46, .12, -1.02), (.92, .12, -.78), (1.10, .16, -.30), (1.02, .24, .10), (.90, .34, .34)],
    rcola=[.26, .19, .15, .115, .08, .05, .02],
    cuernos=[((.40, .60, -.25), [(0, 0, 0), (.12, .36, -.50), (.20, .60, -1.15), (.12, 1.10, -1.70)], .17),
             ((.78, .22, -.35), [(0, 0, 0), (.24, .04, -.42), (.38, .20, -.90)], .11),
             ((.70, -.28, -.20), [(0, 0, 0), (.18, -.12, -.24), (.26, -.10, -.52)], .08)],
    dientes=[(.50, .7), (.74, .85), (.98, 1.3)], puas=23, pua=.23,
    ala=[(.12, 1.20, -.12), (.84, 2.10, -.52), (1.52, 1.98, -.66), (1.66, 1.42, -.72), (1.40, .92, -.68), (.94, .72, -.60), (.16, .64, -.40)],
    rala=.048, caja=((-1.2, -.04, -1.3), (1.4, 2.35, 1.1)), paso=.0155, tris=22000)


def main():
    destino = sys.argv[sys.argv.index("--") + 1]
    os.makedirs(destino, exist_ok=True)
    for nombre, hacer in (("huevo", huevo), ("cria", lambda M: dragon(M, CRIA)),
                          ("joven", lambda M: dragon(M, JOVEN)), ("adulto", lambda M: dragon(M, ADULTO))):
        M = Malla()
        piv = hacer(M)
        M.escribir(os.path.join(destino, nombre + ".drg"), piv)


main()
