#version 300 es
// The road: a ribbon that is as wide on the screen near and far.
precision highp float;
precision highp int;
layout(location = 0) in vec4 aPos;    // where, and how far along (0..1)
layout(location = 1) in vec3 aSide;   // across, and which edge
uniform mat3 uLook; uniform vec2 uScreen; uniform float uZoom; uniform vec3 uEye; uniform float uWide;
out float vAlong, vAcross, vFar;
void main() {
    float far = length(aPos.xyz - uEye);
    vec3 p = aPos.xyz + vec3(aSide.x, 0.0, aSide.y) * aSide.z * uWide * far + vec3(0.0, far * .0025, 0.0);
    vec3 q = (p - uEye) * uLook;
    vAlong = aPos.w; vAcross = aSide.z; vFar = far;
    float n = .02, f = 900.0;
    gl_Position = vec4(q.x / uZoom * uScreen.y / uScreen.x, q.y / uZoom, ((f + n) * q.z - 2.0 * f * n) / (f - n) - .0004 * q.z, q.z);
}
