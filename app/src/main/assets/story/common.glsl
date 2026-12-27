// Shared by the worlds of the stories: sky, clouds, light, noise, and how a frame is finished.
// Places and nature only. No prophet, no person and no angel is ever drawn.
// x right, y up, z forward, in metres.
precision highp float;
precision highp int;
out vec4 oColor;
uniform vec2 uScreen;
uniform float uTime, uFade, uZoom, uSeed;
uniform mat3 uLook;        // screen to world
uniform vec3 uEye;
uniform vec3 uSun, uMoon;  // directions
uniform vec4 uAir;         // clouds, storm, haze, lightning
uniform vec4 uP;           // what the world is told; its own file says how it reads them
// KIND is a constant, put in when the world is built: one world, one small program.

const float PI = 3.14159265;

float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * .1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
vec2 hash2(vec2 p) { return vec2(hash(p), hash(p + 41.7)); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
float noise3(vec3 p) { float z = floor(p.z), f = fract(p.z); f = f * f * (3.0 - 2.0 * f); return mix(noise(p.xy + z * 37.3), noise(p.xy + (z + 1.0) * 37.3), f); }
const mat2 TURN = mat2(.8, -.6, .6, .8);
float fbm(vec2 p) { float a = .5, s = 0.0; for (int i = 0; i < 4; i++) { s += a * noise(p); p = TURN * p * 2.03 + 7.1; a *= .5; } return s; }
float fbm3(vec3 p) { float a = .5, s = 0.0; for (int i = 0; i < 3; i++) { s += a * noise3(p); p = p * 2.1 + 5.3; a *= .5; } return s; }
float sq(float x) { return x * x; }
float smin(float a, float b, float k) { float h = max(k - abs(a - b), 0.0) / k; return min(a, b) - h * h * k * .25; }
float box(vec3 p, vec3 b) { vec3 q = abs(p) - b; return length(max(q, 0.0)) + min(max(q.x, max(q.y, q.z)), 0.0); }

// ---- light: the sun by day, the moon at night, and nothing between them
float dayness() { return smoothstep(-.02, .32, uSun.y); }
float dusk() { return exp(-sq((uSun.y - .02) / .15)); }
float night() { return 1.0 - smoothstep(-.26, -.03, uSun.y); }
vec3 lightDir() { return uSun.y > -.07 ? normalize(vec3(uSun.x, max(uSun.y, .035), uSun.z)) : uMoon; }
vec3 lightColor() {
    vec3 sun = mix(vec3(3.2, 1.25, .42), vec3(2.5, 2.2, 1.8), smoothstep(.02, .42, uSun.y)) * smoothstep(-.07, .06, uSun.y);
    vec3 moon = vec3(.13, .18, .28) * smoothstep(.07, .2, -uSun.y);
    return (sun + moon) * (1.0 - .88 * uAir.y) * (1.0 - .45 * uAir.x) + uAir.w * vec3(1.5, 1.7, 2.2);
}
vec3 skyBase(vec3 d) {
    float day = dayness(), n = night(), k = pow(clamp(1.0 - max(d.y, 0.0), 0.0, 1.0), 3.2);
    float by = .5 + .5 * dot(normalize(vec2(d.x, d.z) + 1e-5), normalize(uSun.xz + 1e-5));
    vec3 top = mix(vec3(.030, .045, .13), vec3(.085, .22, .52), day); top = mix(top, vec3(.0035, .007, .022), n);
    vec3 low = mix(vec3(.16, .15, .25), vec3(.52, .66, .80), day); low = mix(low, vec3(.018, .032, .068), n);
    vec3 c = mix(top, low, k);
    c += dusk() * (vec3(1.05, .36, .10) * pow(k, 1.5) * (.16 + by * by) + vec3(.22, .08, .16) * k * .5);
    vec3 grey = vec3(.055, .066, .080) * (.35 + .9 * k) * (.25 + day);
    c = mix(c, grey, uAir.y * .93);
    return c + uAir.w * vec3(.5, .6, .85) * (.3 + .7 * k);
}
vec3 stars(vec3 d) {
    vec3 a = abs(d);
    vec2 u = a.y > a.x && a.y > a.z ? d.xz / a.y : a.x > a.z ? d.yz / a.x + 3.0 : d.xy / a.z + 7.0;
    vec3 c = vec3(0);
    for (int i = 0; i < 2; i++) {
        vec2 g = floor(u * 70.0), f = fract(u * 70.0) - .5;
        float h = hash(g + float(i) * 19.0), b = smoothstep(i == 0 ? .955 : .985, 1.0, h);
        float r = length(f - (hash2(g + 3.0) - .5) * .7);
        c += b * exp(-r * r * (i == 0 ? 160.0 : 60.0)) * (.75 + .25 * sin(uTime * (1.0 + 3.0 * h) + h * 90.0)) * mix(vec3(.75, .85, 1.0), vec3(1.0, .88, .70), hash(g + 8.0)) * (i == 0 ? .9 : 1.8);
        u *= .53;
    }
    // The band of the galaxy.
    float m = dot(d, normalize(vec3(.75, .42, -.35)));
    float band = exp(-m * m * 14.0) * (.30 + fbm3(d * 5.0) * fbm3(d * 13.0 + 3.0) * 3.2);
    return c + band * vec3(.045, .052, .085);
}
float cloudAt(vec2 u) { u += vec2(uTime * .012, uSeed * 3.7); vec2 w = TURN * u * 1.7; w = vec2(noise(w), noise(w + 9.3)) + .5 * vec2(noise(w * 2.3 + 4.0), noise(w * 2.3 + 17.0)); return fbm(TURN * u * 1.15 + .62 * w) * .86 + .14 * noise(u * 9.0 + 2.0 * w); }
vec3 moonIn(vec3 d) {
    float m = acos(clamp(dot(d, uMoon), -1.0, 1.0));
    vec3 e = (d - uMoon * dot(d, uMoon)) / .036;
    vec3 side = normalize(cross(vec3(0, 1, 0), uMoon)); vec2 q = vec2(dot(e, side), e.y);
    // A crescent: what is left of the disc past another one.
    float face = smoothstep(1.0, .93, length(q)) * smoothstep(.80, .92, length(q - vec2(-.46, .20)));
    return (face * vec3(1.6, 1.52, 1.28) * (.72 + .28 * noise(e.xy * 3.0 + e.z)) + exp(-m * 9.0) * vec3(.07, .085, .12) + exp(-m * 45.0) * vec3(.14, .14, .13));
}
vec3 sky(vec3 d) {
    vec3 c = skyBase(d);
    float up = max(d.y, 0.0), n = night() * (1.0 - uAir.y);
    float veil = 0.0; vec3 lit = vec3(0);
    if (uAir.x > .01 && d.y > .005) {
        vec2 u = d.xz / (d.y + .13) * 1.15;
        float q = cloudAt(u), edge = mix(.72, .30, uAir.x);
        veil = smoothstep(edge, edge + .28, q) * smoothstep(.0, .12, d.y);
        vec3 l = uSun.y > -.12 ? uSun : uMoon;
        float self = clamp((q - cloudAt(u + l.xz * .16)) * 3.2 + .5, 0.0, 1.0), near = pow(max(dot(d, l), 0.0), 5.0);
        vec3 glow = mix(vec3(1.5, .55, .22), vec3(1.05, 1.0, .95), dayness()) * smoothstep(-.13, .06, uSun.y) + vec3(.035, .045, .07) * night();
        lit = mix(c * .55, glow * (.55 + 1.3 * near), .15 + .85 * self * (1.0 - .8 * uAir.y)) ;
        lit = mix(lit, vec3(.05, .058, .072) * (.35 + dayness()) * (.5 + 1.2 * self), uAir.y * .9) + uAir.w * vec3(.7, .85, 1.15) * self;
    }
    if (n > .01) c += stars(d) * n * smoothstep(-.02, .22, d.y);
    float s = max(dot(d, uSun), 0.0), clear = 1.0 - uAir.y;
    vec3 warm = mix(vec3(1.0, .48, .17), vec3(1.0, .93, .80), smoothstep(.02, .4, uSun.y)) * smoothstep(-.10, .0, uSun.y);
    c += warm * clear * (pow(s, 3500.0) * 26.0 + pow(s, 90.0) * .55 + pow(s, 9.0) * .20);
    if (night() > .01) c += night() * clear * moonIn(d);
    return mix(c, lit, veil * .94);
}
// What the air does over distance: haze takes the colour of the sky behind it, and glows towards the sun.
vec3 air(vec3 c, vec3 d, float t, float density) {
    float k = 1.0 - exp(-t * density * (.10 + 2.2 * uAir.z));
    vec3 h = skyBase(normalize(vec3(d.x, .045, d.z)));
    h += lightColor() * pow(max(dot(d, lightDir()), 0.0), 7.0) * .07; h *= .86;
    return mix(c, h, clamp(k, 0.0, 1.0));
}
float rainAt(vec2 s) {
    float r = 0.0;
    for (int i = 0; i < 3; i++) {
        float z = 1.0 + float(i) * .8; vec2 u = s * vec2(26.0, 2.2) * z + vec2(s.y * 3.0, uTime * (7.0 + float(i)));
        vec2 g = floor(u); float h = hash(g + float(i) * 13.0);
        r += step(.80, h) * smoothstep(.10, .0, abs(fract(u.x) - .5)) * smoothstep(.0, .3, fract(u.y)) * smoothstep(1.0, .5, fract(u.y)) / z;
    }
    return r;
}

// The ark: boards and nails (54:13), closed above, with small lit openings. o is its middle on the water line.
float ark(vec3 p) {
    float z = p.z / 27.0, k = clamp(1.0 - z * z, 0.0, 1.0), sheer = 1.5 * z * z;
    float w = 6.2 * sqrt(k) * mix(.62, 1.0, smoothstep(-4.5, 2.5, p.y));
    float hull = max(max(abs(p.x) - w, p.y - 4.2 - sheer), -p.y - 4.6 + 2.6 * z * z);
    float y = p.y - 4.0;
    float cabin = max(max(abs(p.x) - 3.9, abs(p.z) - 13.5), max(y - 4.4, -y));
    float roof = max(max((y - 4.4) * .86 + abs(p.x) * .5 - 2.35, abs(p.z) - 14.4), 4.0 - y);
    return min(hull * .72, min(cabin, roof));
}
vec3 arkWood(vec3 p, out float lamp) {
    float board = p.y * 1.5, seam = smoothstep(.0, .10, abs(fract(board) - .5) * 2.0 - .0);
    float grain = fbm(vec2(p.z * .5, p.y * 9.0) + floor(board) * 7.0);
    vec2 nail = vec2(fract(p.z * .45 + .37 * floor(board)) - .5, fract(board) - .5) * vec2(2.2, .67);
    vec3 c = mix(vec3(.085, .045, .022), vec3(.24, .135, .065), grain) * (.45 + .55 * seam) * (.7 + .5 * hash(vec2(floor(board), 3.0)));
    c *= 1.0 - .6 * smoothstep(.09, .05, length(nail));
    vec2 q = vec2(abs(fract(p.z / 4.4) - .5) * 4.4, p.y - 6.3);
    lamp = step(4.6, p.y) * step(abs(p.z), 12.0) * smoothstep(.62, .5, max(q.x * 1.3, abs(q.y)));
    return c;
}

vec2 aim() { return (gl_FragCoord.xy * 2.0 - uScreen) / min(uScreen.x, uScreen.y) * uZoom; }
vec3 lens(vec3 c, vec2 s) {
    vec2 e = (gl_FragCoord.xy * 2.0 - uScreen) / uScreen;
    // A little rest for the eyes behind the words, given before the film is exposed, so that lights stay lights.
    c = max(c * 1.22 * (1.0 - .40 * smoothstep(.70, .10, abs(e.y - .06))) - .010, 0.0);
    c = (c * (2.51 * c + .03)) / (c * (2.43 * c + .59) + .14);
    c = pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2));
    c = mix(c, c * c * (3.0 - 2.0 * c), .60); c = mix(vec3(dot(c, vec3(.3, .59, .11))), c, 1.14);
    c *= 1.0 - .34 * smoothstep(.35, 1.5, length(e));
    return c * uFade + (hash(gl_FragCoord.xy + fract(uTime) * 91.0) - .5) * .014;
}
