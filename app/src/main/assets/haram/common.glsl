// Shared by the two places of the Haram: light, sky, stone, and how a frame is finished.
// Everything is found by exact intersection, not by ray marching, so that one can walk through it
// on a phone. x, y (up), z in metres. An approximate model for practice, not a survey.
precision highp float;
precision highp int;
out vec4 oColor;
uniform mat3 uLook;        // screen to world
uniform vec2 uScreen;
uniform float uZoom;
uniform vec3 uEye;
uniform float uTime, uExposure, uFade, uPixel;
uniform vec3 uSun;         // direction to the sun, or to the moon at night
uniform vec3 uSunColor;
uniform vec3 uSkyTop, uSkyLow, uAmbient;
uniform float uLamps;      // 0 by day, 1 at night
uniform float uStars;
uniform vec3 uMoon, uSunTrue;
uniform float uMoonLit;

const float PI = 3.14159265;

float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * .1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
float fbm(vec2 p) { float a = .5, s = 0.0; for (int i = 0; i < 4; i++) { s += a * noise(p); p = p * 2.03 + 7.1; a *= .5; } return s; }
// A line of half width w around d = 0, smoothed over the width of a pixel, and fading when it gets thinner than one.
float line(float d, float w, float foot) { float a = max(foot, 1e-4); return (1.0 - smoothstep(w - a * .5, w + a, abs(d))) * min(1.0, 1.6 * w / a + .1); }
float cover(float d, float foot) { return 1.0 - smoothstep(-foot, foot, d); }
float cell(float x, float n) { return abs(fract(x / n + .5) - .5) * n; }
float star8(vec2 p, float r) { p = abs(p); return min(max(p.x, p.y) - r, (p.x + p.y) * .7071 - r); }

vec3 marble(vec2 p, float dark) {
    float v = fbm(p * vec2(1.1, 1.4) + 1.9 * fbm(p * .7));
    return mix(vec3(.80, .79, .76), vec3(.60, .59, .57), smoothstep(.45, .85, v)) * (1.0 - dark);
}

vec3 sky(vec3 d) {
    vec3 c = mix(uSkyLow, uSkyTop, pow(clamp(d.y, 0.0, 1.0), .55));
    float s = max(dot(d, uSun), 0.0);
    c += uSunColor * (pow(s, 900.0) * 6.0 + pow(s, 24.0) * .05);
    if (uStars > 0.0 && d.y > 0.0) {
        vec3 a = abs(d);
        vec2 u = a.y > a.x && a.y > a.z ? d.xz / a.y : a.x > a.z ? d.yz / a.x + 3.0 : d.xy / a.z + 7.0;
        vec2 g = floor(u * 90.0), f = fract(u * 90.0) - .5;
        float h = hash(g);
        // The lights of the Haram drown all but the brightest stars.
        c += uStars * .5 * step(.982, h) * smoothstep(.16, .0, length(f - (vec2(hash(g + 3.0), hash(g + 9.0)) - .5) * .5)) * vec3(.85, .92, 1.0);
        c += uLamps * vec3(.030, .032, .040) * pow(1.0 - clamp(d.y, 0.0, 1.0), 3.0);
    }
    if (uMoonLit > 0.0) {
        float m = acos(clamp(dot(d, uMoon), -1.0, 1.0));
        vec3 e = (d - uMoon * dot(d, uMoon)) / .032;
        vec3 face = e - uMoon * sqrt(max(1.0 - dot(e, e), 0.0));
        float lit = .03 + smoothstep(-.05, .12, dot(face, uSunTrue));
        c += smoothstep(.034, .031, m) * lit * vec3(2.4, 2.3, 2.0) * (.75 + .25 * noise(e.xy * 3.0 + e.z)) + uMoonLit * exp(-m * 11.0) * vec3(.10, .12, .17);
    }
    return c;
}

// Distance to a box centred at c with half size b; -1 when missed. n is the side that was hit.
float hitBox(vec3 o, vec3 d, vec3 c, vec3 b, out vec3 n) {
    vec3 m = 1.0 / d, k = abs(m) * b, q = m * (o - c), t1 = -q - k, t2 = -q + k;
    float a = max(max(t1.x, t1.y), t1.z), z = min(min(t2.x, t2.y), t2.z);
    n = -sign(d) * step(t1.yzx, t1.xyz) * step(t1.zxy, t1.xyz);
    return a > z || a < 0.0 ? -1.0 : a;
}
// How much of the sun gets past a box: 0 behind it, 1 clear of it, soft in between.
float pastBox(vec3 o, vec3 d, vec3 c, vec3 b, float soft) {
    vec3 m = 1.0 / d, k = abs(m) * b, q = m * (o - c), t1 = -q - k, t2 = -q + k;
    float a = max(max(t1.x, t1.y), t1.z), z = min(min(t2.x, t2.y), t2.z);
    if (z < 0.0) return 1.0;
    return clamp((a - z) / (soft * max(a, .1)) + .5, 0.0, 1.0);
}
// An upright cylinder: distance, or -1. y0..y1 is its height.
float hitPost(vec3 o, vec3 d, vec2 c, float r, float y0, float y1, out vec3 n) {
    vec2 p = o.xz - c; float a = dot(d.xz, d.xz), b = dot(p, d.xz), h = b * b - a * (dot(p, p) - r * r);
    n = vec3(0, 1, 0);
    if (h < 0.0) return -1.0;
    float t = (-b - sqrt(h)) / a, y = o.y + d.y * t;
    if (t > 0.0 && y > y0 && y < y1) { n = vec3((p + d.xz * t) / r, 0.0).xzy; return t; }
    t = (y1 - o.y) / d.y; vec2 q = p + d.xz * t;
    return t > 0.0 && d.y < 0.0 && dot(q, q) < r * r ? t : -1.0;
}

vec3 finish(vec3 c, vec2 s) {
    c *= uExposure;
    c = clamp((c * (2.51 * c + .03)) / (c * (2.43 * c + .59) + .14), 0.0, 1.0);
    vec2 e = s / uZoom, corner = vec2(uScreen.x / uScreen.y, 1.0);
    c *= 1.0 - .26 * dot(e, e) / dot(corner, corner);
    return pow(c, vec3(1.0 / 2.2)) * uFade + (hash(gl_FragCoord.xy) - .5) / 255.0;
}
vec2 aim() { return (gl_FragCoord.xy * 2.0 - uScreen) / uScreen.y * uZoom; }
