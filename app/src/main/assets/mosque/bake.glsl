// Draws one face of the cube map: what is seen from uEye, and what the app needs to light it later.
layout(location = 0) out vec4 oRoom;    // colour, squeezed into 0..1
layout(location = 1) out vec4 oShape;   // normal (2), mirror, distance
uniform vec3 uEye;
uniform int uFace;
uniform float uSize;
uniform vec3 uShift;   // where in the pixel, and a number that differs from pass to pass

vec2 fold(vec3 n) {
    n /= abs(n.x) + abs(n.y) + abs(n.z);
    vec2 o = n.y >= 0.0 ? n.xz : (1.0 - abs(n.zx)) * vec2(n.x >= 0.0 ? 1.0 : -1.0, n.z >= 0.0 ? 1.0 : -1.0);
    return o * .5 + .5;
}
void main() {
    vec2 q = (gl_FragCoord.xy + uShift.xy) / uSize * 2.0 - 1.0;
    vec3 d = uFace == 0 ? vec3(1.0, -q.y, -q.x) : uFace == 1 ? vec3(-1.0, -q.y, q.x) : uFace == 2 ? vec3(q.x, 1.0, q.y)
           : uFace == 3 ? vec3(q.x, -1.0, -q.y) : uFace == 4 ? vec3(q.x, -q.y, 1.0) : vec3(-q.x, -q.y, -1.0);
    vec3 n; float keep, t;
    vec3 c = max(look(uEye, normalize(d), hash(gl_FragCoord.xy + uShift.z * 61.0), n, keep, t), 0.0);
    oRoom = vec4(sqrt(c / (1.0 + c)) + (hash(gl_FragCoord.xy + 5.0) - .5) / 255.0, 1.0);
    oShape = vec4(fold(n), keep, sqrt(min(t, 90.0) / 90.0));
}
