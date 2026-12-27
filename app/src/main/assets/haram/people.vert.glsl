// The pilgrims: one upright picture for each, always facing the viewer.
layout(location = 0) in vec4 aWho;    // x, z, a number of their own, where they are in their step
layout(location = 1) in vec2 aTurn;   // the way they walk: x, z
uniform mat3 uLook;
uniform vec2 uScreen;
uniform float uZoom;
uniform vec3 uEye;
out vec2 vAt;
flat out vec4 vWho;
flat out vec2 vSide;                  // how much they are seen from the side, and from behind
out float vFar;
out vec2 vSpot;
uniform float uFlat;                  // 1: the soft shadow at their feet
void main() {
    vec2 c = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1));
    vec3 foot = vec3(aWho.x, .012, aWho.y), away = vec3(aWho.x - uEye.x, 0.0, aWho.y - uEye.z);
    float far = max(length(away), .01); away /= far;
    vec3 right = vec3(-away.z, 0.0, away.x);
    float tall = 1.58 + .26 * fract(aWho.z * 7.31);
    vec3 p = uFlat > .5 ? foot + vec3((c.x - .5) * 1.5, 0.0, (c.y - .5) * 1.5) : foot + right * (c.x - .5) * 1.1 * tall / 1.7 + vec3(0.0, (c.y * 1.08 - .02) * tall, 0.0);
    vAt = uFlat > .5 ? (c - .5) * 2.0 : vec2((c.x - .5) * 1.1 * 1.7, (c.y * 1.08 - .02) * 1.7) / 1.7;
    vWho = aWho; vSide = vec2(dot(aTurn, right.xz), dot(aTurn, away.xz)); vFar = far; vSpot = p.xz;
    vec3 v = (p - uEye) * uLook;      // the transpose: world to screen
    float w = v.z;
    float z = (5.0 - 1.0 / max(w, .05)) / (5.0 - .002);
    gl_Position = vec4(v.x / uZoom * uScreen.y / uScreen.x, v.y / uZoom, w * (2.0 * z - 1.0), w);
}
