#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec3 vNormal;
varying vec3 vPos;
varying vec3 vBase;
varying vec4 vColor;
varying vec2 vUv;
varying float vMaterial;
uniform float uParpado;   // 0 abierto, 1 cerrado
uniform float uFiereza;   // 1 ceño fruncido, 0 redondo, -1 triste
uniform float uGrietas;   // 0 a 3
uniform float uBrasa;     // pulso de las grietas, 0 a 1
uniform float uLagrima;   // 1 visible

// Materiales (los pone generar.py): 0 piel, 1 cuerno, 2 membrana, 3 ojo, 4 metal, 5-7 grietas, 8 lágrima, 9 boca, 10 cáscara

vec3 lineal(vec3 c) { return c * c; }

// Escamas pequeñas en la piel, a partir de la posición de reposo
float escamas(vec3 p) {
    vec2 q = vec2(atan(p.x, p.z + 0.05) * 7.0, p.y * 22.0);
    q.x += 0.5 * mod(floor(q.y), 2.0);
    vec2 f = fract(q) - 0.5;
    return smoothstep(0.62, 0.25, length(f * vec2(0.9, 1.0) + vec2(0.0, 0.12)));
}

void main() {
    int mat = int(vMaterial + 0.5);
    if (mat == 8 && uLagrima < 0.5) discard;
    if (mat >= 5 && mat <= 7 && uGrietas + 4.5 < vMaterial) discard;
    vec3 n = normalize(vNormal);
    vec3 v = normalize(-vPos);
    if (dot(n, v) < 0.0 && mat == 2) n = -n;
    vec3 base = lineal(vColor.rgb);
    float brillo = vColor.a;
    vec3 emite = vec3(0.0);

    if (mat == 0) {
        float e = mix(escamas(vBase), 0.55, smoothstep(0.30, 0.40, vColor.g));
        base *= 0.78 + 0.40 * e;
        brillo *= 0.7 + 0.6 * e;
    } else if (mat == 3) {
        vec2 q = vUv;
        float r = length(q);
        float ang = atan(q.y, q.x);
        float fibras = 0.85 + 0.15 * sin(ang * 26.0) * smoothstep(0.2, 0.6, r);
        vec3 iris = mix(vec3(1.0, 0.22, 0.05), vec3(0.72, 0.005, 0.015), smoothstep(0.10, 0.70, r)) * fibras;
        iris = mix(iris, vec3(0.03, 0.0, 0.005), smoothstep(0.74, 0.92, r));
        float pupila = smoothstep(0.05, -0.05, length(q * vec2(3.6 - uFiereza, 1.25)) - 0.62);
        iris = mix(iris, vec3(0.004), pupila);
        float luz = smoothstep(0.20, 0.13, length(q - vec2(-0.26, 0.34)));
        luz += 0.55 * smoothstep(0.11, 0.06, length(q - vec2(0.28, -0.32)));
        float borde = mix(0.74 - 0.42 * uFiereza * q.x - 0.10 * abs(uFiereza), -1.05, uParpado);
        float parpado = smoothstep(borde - 0.03, borde + 0.03, q.y);
        float sombra = smoothstep(borde - 0.38, borde, q.y);
        emite = mix(iris * (1.0 - 0.6 * sombra) + luz * (1.0 - sombra), vec3(0.0), parpado);
        base = mix(vec3(0.0), base * 1.25, parpado);
        base *= 1.0 - 0.75 * smoothstep(0.10, 0.0, abs(q.y - borde));
        brillo = mix(0.9, 0.3, parpado);
    } else if (mat >= 5 && mat <= 7) {
        base = vec3(0.0);
        emite = mix(vec3(0.80, 0.05, 0.02), vec3(1.25, 0.42, 0.06), uBrasa);
        brillo = 0.0;
    }

    vec3 clave = normalize(vec3(-0.45, 0.75, 0.62));
    vec3 relleno = normalize(vec3(0.75, 0.15, 0.45));
    float d = max(dot(n, clave) * 0.85 + 0.15, 0.0);
    float cielo = 0.5 + 0.5 * n.y;
    vec3 ambiente = mix(vec3(0.24, 0.19, 0.20), vec3(0.50, 0.58, 0.72), cielo);
    vec3 luz = ambiente + vec3(1.55, 1.42, 1.25) * d + vec3(0.30, 0.34, 0.45) * max(dot(n, relleno), 0.0);
    // La membrana deja pasar luz de atrás
    if (mat == 2) luz += vec3(0.9, 0.35, 0.25) * (0.35 + 0.3 * max(-dot(n, clave), 0.0));
    vec3 h = normalize(clave + v);
    float esp = pow(max(dot(n, h), 0.0), mix(12.0, 90.0, brillo)) * brillo;
    float fres = pow(1.0 - max(dot(n, v), 0.0), 3.0);
    vec3 c = base * luz + emite;
    if (mat == 4) {
        // Metal: refleja un cielo con horizonte
        vec3 r = reflect(-v, n);
        float cie = smoothstep(-0.25, 0.75, r.y);
        c = base * (0.30 + 1.05 * cie + 0.5 * d) + vec3(1.0, 0.85, 0.5) * esp * 1.6;
    } else {
        c += vec3(1.0, 0.95, 0.9) * esp * 0.55;
        if (mat != 3 && !(mat >= 5 && mat <= 7)) c += vec3(0.34, 0.40, 0.62) * fres * (0.25 + 0.75 * cielo) * 0.55;
    }
    if (mat == 8) c = vec3(0.22, 0.50, 0.95) * (0.6 + 0.5 * d) + esp + fres * 0.5;
    c = c / (1.0 + 0.18 * c);
    gl_FragColor = vec4(sqrt(clamp(c, 0.0, 1.0)), 1.0);
}
