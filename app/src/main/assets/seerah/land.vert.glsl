#version 300 es
// The land itself: a net of points lifted to their real height. x east, y up, z south, in kilometres.
precision highp float;
precision highp int;
precision highp sampler2D;
uniform sampler2D uHeight;   // kilometres above the sea
uniform ivec2 uGrid;         // points across and down
uniform vec2 uSpan;
uniform float uTall;         // how much the heights are drawn larger than they are
uniform mat3 uLook;
uniform vec2 uScreen;
uniform float uZoom;
uniform vec3 uEye;
out vec3 vPos;
out vec2 vUv;
void main() {
    ivec2 i = ivec2(gl_VertexID % uGrid.x, gl_VertexID / uGrid.x);
    vUv = vec2(i) / vec2(uGrid - 1);
    ivec2 size = textureSize(uHeight, 0);
    float h = texelFetch(uHeight, ivec2(vUv * vec2(size - 1) + .5), 0).r;
    vPos = vec3((vUv.x - .5) * uSpan.x, max(h, 0.0) * uTall, (vUv.y - .5) * uSpan.y);
    vec3 q = (vPos - uEye) * uLook;
    float n = .02, f = 900.0;
    gl_Position = vec4(q.x / uZoom * uScreen.y / uScreen.x, q.y / uZoom, ((f + n) * q.z - 2.0 * f * n) / (f - n), q.z);
}
