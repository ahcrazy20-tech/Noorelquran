// What is on the screen: the baked mosque around the listener, the ayah hanging in the air, its
// light on the walls, its reflection in the marble, and dust in the sunbeams.
precision highp float;
out vec4 oColor;
uniform samplerCube uRough, uRoom, uShape;
uniform sampler2D uText;
uniform float uSharp;      // 0: the quick first bake, 1: the full one
uniform mat3 uLook;        // screen to mosque
uniform vec2 uScreen;
uniform float uZoom;
uniform vec3 uEye;
uniform vec4 uPanel;       // centre x, y, z and half the width of the ayah
uniform float uPanelTall;  // height / width
uniform float uTextOn, uVoice, uTime, uExposure, uFadeIn, uDust;

vec3 open3(vec3 e) { e = min(e * e, .985); return e / (1.0 - e); }
vec3 unfold(vec2 e) {
    e = e * 2.0 - 1.0;
    vec3 n = vec3(e.x, 1.0 - abs(e.x) - abs(e.y), e.y);
    if (n.y < 0.0) n.xz = (1.0 - abs(n.zx)) * vec2(n.x >= 0.0 ? 1.0 : -1.0, n.z >= 0.0 ? 1.0 : -1.0);
    return normalize(n);
}
float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * .1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }

// The ayah where the ray o + d meets its plane. The image is stored top row first.
vec2 onPanel(vec3 o, vec3 d, out float t) {
    t = (uPanel.z - o.z) / d.z;
    vec3 p = o + d * t;
    return vec2((p.x - uPanel.x) / uPanel.w, (p.y - uPanel.y) / (uPanel.w * uPanelTall)) * .5 + .5;
}
vec4 ayah(vec2 u, float blur) {
    if (u.x <= 0.0 || u.x >= 1.0 || u.y <= 0.0 || u.y >= 1.0) return vec4(0.0);
    return textureLod(uText, vec2(u.x, 1.0 - u.y), blur);
}
float glow(vec2 u) {
    float s = 0.0;
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 2.39996, r = sqrt(float(i) + .5) * .042;
        s += ayah(u + vec2(cos(a), sin(a) / uPanelTall) * r, 5.0).a;
    }
    return s / 12.0;
}
// Dust that drifts slowly, seen only where there is light behind it.
float dust(vec2 u, float seed) {
    u += vec2(sin(uTime * .05 + seed), uTime * .006 + seed * 3.0);
    vec2 g = floor(u), f = fract(u) - .5;
    float h = hash(g + seed * 17.0);
    vec2 c = vec2(sin(uTime * (.10 + h * .2) + h * 40.0), cos(uTime * (.08 + h * .17) + h * 70.0)) * .3;
    return step(.62, h) * smoothstep(.035 + .03 * h, 0.0, length(f - c)) * (.5 + .5 * sin(uTime * (.4 + h) + h * 90.0));
}

void main() {
    vec2 s = (gl_FragCoord.xy * 2.0 - uScreen) / uScreen.y * uZoom;
    vec3 d = normalize(uLook * vec3(s, 1.0));
    vec3 room = open3(mix(texture(uRough, d).rgb, texture(uRoom, d).rgb, uSharp));
    vec3 blur = open3(uSharp > .5 ? textureLod(uRoom, d, 5.0).rgb : textureLod(uRough, d, 3.0).rgb);
    room += max(blur - .55, 0.0) * .16;
    vec4 shape = texture(uShape, d);
    float far = shape.a * shape.a * 90.0;
    vec3 n = unfold(shape.rg), p = uEye + d * far;

    // The room steps back a little behind the words, and their light falls on what is around them.
    float t; vec2 u = onPanel(uEye, d, t);
    vec3 gold = vec3(1.0, .74, .34);
    float on = uTextOn * step(0.0, t);
    vec2 v = (u - .5) * 2.0;
    room *= 1.0 - on * .52 * smoothstep(1.35, .35, length(v * vec2(.86, 1.0)));
    vec3 l = uPanel.xyz - p; float d2 = dot(l, l); l /= sqrt(d2);
    float peak = max(room.r, max(room.g, room.b));
    vec3 paint = room / (peak + .04);
    float light = uTextOn * (.35 + 1.1 * uVoice);
    room += paint * gold * light * (max(dot(n, l), 0.0) * .8 + .1) * 1.9 / (d2 + 3.0) * step(far, 60.0);

    if (shape.b > .015) {
        float t2; vec3 r = reflect(d, n);
        // Water and polished stone are never perfectly flat.
        r.xz += (vec2(sin(p.x * 9.0 + uTime * .7), sin(p.z * 7.0 - uTime * .6)) * .0035);
        vec2 m = onPanel(p, r, t2);
        // Only the light of the words is mirrored: the words themselves are never on the floor.
        if (t2 > 0.0) room += shape.b * uTextOn * gold * glow(m) * (1.2 + 1.6 * uVoice);
    }
    float m = dust(vec2(atan(d.x, d.z), d.y) * 9.0, 1.0) + dust(vec2(atan(d.x, d.z), d.y) * 15.0, 2.0) * .7;
    room += m * uDust * blur * .55;

    vec3 c = room * uExposure * (1.0 + .05 * uVoice);
    c = clamp((c * (2.51 * c + .03)) / (c * (2.43 * c + .59) + .14), 0.0, 1.0);
    if (on > 0.0) {
        vec4 a = ayah(u, 0.0) * on;
        c += gold * gold * glow(u) * on * (.16 + .50 * uVoice);
        // The colour was multiplied by its alpha when it was painted: undo that before the curve.
        c = c * (1.0 - a.a) + pow(min(a.rgb / max(a.a, .004), 1.0), vec3(2.2)) * a.a * (1.0 + .25 * uVoice);
    }
    vec2 e = s / uZoom, corner = vec2(uScreen.x / uScreen.y, 1.0);
    c *= 1.0 - .34 * dot(e, e) / dot(corner, corner);
    c = pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2)) * uFadeIn;
    oColor = vec4(c + (hash(gl_FragCoord.xy) - .5) / 255.0, 1.0);
}
