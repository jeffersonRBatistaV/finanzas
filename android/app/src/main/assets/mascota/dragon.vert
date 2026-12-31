// Piel con dos huesos por vértice. GLSL ES 1.00: sirve en cualquier Android y en el visor web.
attribute vec3 aPos;
attribute vec3 aNormal;
attribute float aMaterial;
attribute vec4 aColor;   // rgb + brillo
attribute vec2 aUv;
attribute vec2 aHuesos;
attribute float aPeso;
uniform mat4 uHuesos[14];
uniform mat4 uVista;
uniform mat4 uProyeccion;
varying vec3 vNormal;
varying vec3 vPos;
varying vec3 vBase;
varying vec4 vColor;
varying vec2 vUv;
varying float vMaterial;

void main() {
    mat4 m = uHuesos[int(aHuesos.x + 0.5)] * aPeso + uHuesos[int(aHuesos.y + 0.5)] * (1.0 - aPeso);
    vec4 p = uVista * (m * vec4(aPos, 1.0));
    vPos = p.xyz;
    vBase = aPos;
    vNormal = mat3(uVista[0].xyz, uVista[1].xyz, uVista[2].xyz) * (mat3(m[0].xyz, m[1].xyz, m[2].xyz) * aNormal);
    vColor = aColor;
    vUv = aUv;
    vMaterial = aMaterial;
    gl_Position = uProyeccion * p;
}
