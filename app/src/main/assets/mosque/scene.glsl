// The mosque: geometry as a distance field, its materials and its light.
// x: right, y: up, z: towards the qibla. Metres. Only what is asked for is ray marched, once per
// place and light: the app bakes it into a cube map and then only looks around in it.
uniform vec3 uSun;        // direction to the sun or the moon, in mosque space
uniform vec3 uSunColor;   // its light, 0 when it is below the horizon
uniform vec3 uSkyTop;
uniform vec3 uSkyLow;
uniform vec3 uAmbient;    // daylight that has bounced around
uniform float uLamps;     // 0..1
uniform float uStars;     // 0..1
uniform vec3 uMoon;       // direction to the moon
uniform float uMoonLit;   // the lit part, 0..1, and 0 when it is down
uniform vec3 uSunTrue;    // where the sun really is, also at night: it lights the moon
uniform float uPixel;     // the angle one pixel covers

float foot = .002;        // how wide a pixel is where the ray has landed: patterns are smoothed over it

const float PI = 3.14159265;
const float WALL = 6.0;    // the qibla wall
const float BACK = -29.6;  // the arcade that opens on the courtyard
const float SIDE = 16.0;
const float ROOF = 8.6;
const vec3 DOME = vec3(0.0, 9.6, -3.5);
const float DOME_R = 2.95;

const float M_STONE = 1.0, M_ARCH = 2.0, M_WALL = 3.0, M_FLOOR = 4.0, M_ROOF = 5.0, M_GOLD = 6.0,
            M_LAMP = 7.0, M_MIHRAB = 8.0, M_DOME = 9.0, M_WOOD = 10.0, M_OUT = 11.0, M_COLUMN = 12.0;

float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * .1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
float fbm(vec2 p) { float a = .5, s = 0.0; for (int i = 0; i < 4; i++) { s += a * noise(p); p = p * 2.03 + 7.1; a *= .5; } return s; }

// The centre of the nearest column, the centre of the bay and half its width, along x and along z.
vec3 bayX(float x) {
    float a = abs(x), s = x < 0.0 ? -1.0 : 1.0;
    float col = 3.5 + 5.0 * clamp(floor((a - 3.5) / 5.0 + .5), 0.0, 2.0);
    if (a < 3.5) return vec3(s * 3.5, 0.0, 3.5);
    return vec3(s * col, s * (6.0 + 5.0 * clamp(floor((a - 3.5) / 5.0), 0.0, 2.0)), 2.5);
}
vec3 bayZ(float z) {
    if (z > -7.0) return vec3(z > -3.5 ? 0.0 : -7.0, z > 0.0 ? 3.0 : -3.5, z > 0.0 ? 3.0 : 3.5);
    float k = clamp(floor((-7.0 - z) / 5.0), 0.0, 4.0);
    return vec3(-7.0 - 5.0 * clamp(floor((-7.0 - z) / 5.0 + .5), 0.0, 4.0), -9.5 - 5.0 * k, 2.5);
}

float box(vec3 p, vec3 b) { vec3 q = abs(p) - b; return length(max(q, 0.0)) + min(max(q.x, max(q.y, q.z)), 0.0); }
float cyl(vec3 p, float r, float h) { vec2 d = vec2(length(p.xz) - r, abs(p.y) - h); return min(max(d.x, d.y), 0.0) + length(max(d, 0.0)); }

// A horseshoe opening between two columns: negative inside it.
float opening(float u, float y, float halfBay) {
    float r = halfBay - .36, cy = halfBay > 3.2 ? 4.45 : 4.75;
    vec2 p = vec2(u, y - cy);
    return min(length(p) - r, max(abs(u) - r * .95, p.y));
}
float arcade(float across, float along, float y, float halfBay) {
    float o = opening(along, y, halfBay);
    float wall = max(max(abs(across) - .27, 4.02 - y), -o);
    float rim = max(max(abs(o + .02) - .09, abs(across) - .33), 4.1 - y);
    return min(wall, rim);
}
// The mihrab, windows and doors are cut out of the walls.
float niche(vec3 p) { return length(vec3(p.x, max(p.y - 3.1, 0.0), (p.z - WALL) * 1.05)) - 1.35; }
float arched(vec2 p, float w, float h) { p.y -= h; return p.y > 0.0 ? length(p) - w : max(abs(p.x) - w, -p.y - 2.0 * h); }

vec2 near(vec2 a, vec2 b) { return a.x < b.x ? a : b; }

// Where the lamps hang: one in every aisle bay, and a ring in every bay of the nave.
vec2 lamp(vec3 p, vec3 bx, vec3 bz) {
    if (abs(p.x) < 3.5) {
        vec3 q = p - vec3(0.0, 5.05, bz.y);
        float a = atan(q.z, q.x), n = PI / 8.0;
        float ring = length(vec2(length(q.xz) - 1.45, q.y)) - .045;
        a = mod(a, 2.0 * n) - n;
        vec3 l = vec3(cos(a) * length(q.xz) - 1.45, q.y - .17, sin(a) * length(q.xz));
        float glass = length(l * vec3(1.0, .72, 1.0)) - .075;
        float inner = length(vec2(length(q.xz) - .75, q.y - .45)) - .035;
        float rods = max(length(vec2(length(q.xz) - (1.45 - (q.y) * .54), a * length(q.xz))) - .014, max(-q.y, q.y - 2.4));
        return near(vec2(min(min(ring, inner), rods), M_GOLD), vec2(glass, M_LAMP));
    }
    vec3 q = p - vec3(bx.y, 4.5, bz.y);
    float body = length(q * vec3(1.0, .78, 1.0)) - .19;
    float cap = min(cyl(q - vec3(0, .27, 0), .085, .06), cyl(q + vec3(0, .26, 0), .06, .04));
    float chain = max(length(q.xz) - .012, max(-q.y, p.y - ROOF));
    return near(vec2(min(cap, chain), M_GOLD), vec2(body, M_LAMP));
}

vec2 map(vec3 p) {
    vec3 bx = bayX(p.x), bz = bayZ(p.z);
    vec2 r = vec2(p.y, M_FLOOR);
    // Columns
    vec3 c = vec3(p.x - bx.x, p.y, p.z - bz.x);
    bool hall = p.z > BACK - 1.5;
    if (abs(p.x) < 14.6 && hall) {
        float shaft = cyl(c - vec3(0, 1.75, 0), .245 - .022 * p.y * .35, 1.5);
        float base = min(box(c - vec3(0, .13, 0), vec3(.36, .13, .36)), cyl(c - vec3(0, .33, 0), .31, .07) - .02);
        float t = clamp((p.y - 3.12) / .58, 0.0, 1.0);
        float cap = max(length(max(abs(c.xz) - mix(.02, .27, t * t), 0.0)) - mix(.23, .08, t), max(3.1 - p.y, p.y - 3.7)) * .8;
        float ringed = length(vec2(length(c.xz) - .24, p.y - 3.1)) - .045;
        float block = box(c - vec3(0, 3.88, 0), vec3(.38, .18, .38));
        r = near(r, vec2(shaft, M_COLUMN));
        r = near(r, vec2(min(base, block), M_STONE));
        r = near(r, vec2(min(cap, ringed), M_GOLD));
    }
    // Arcades both ways
    float az = arcade(c.x, p.z - bz.y, p.y, bz.z);
    if (abs(p.x) > 14.5) az = 1e3;
    float ax = arcade(c.z, p.x - bx.y, p.y, bx.z);
    float front = max(BACK - .32 - p.z, p.y - 9.5);
    r = near(r, vec2(max(min(az, ax), front), M_ARCH));
    // Roof with the dome cut out of it
    vec3 d = p - DOME;
    float hole = length(vec3(d.x, max(d.y, 0.0), d.z)) - DOME_R;
    float top = min(p.y - 9.5, length(d) - DOME_R - .25);
    float roof = max(max(max(ROOF - p.y, top), -hole), BACK - .32 - p.z);
    // Battlements over the courtyard
    if (p.z < BACK + 2.0) roof = min(roof, box(vec3(mod(p.x + .55, 1.1) - .55, p.y - 9.75, p.z - BACK + .1), vec3(.3 - .16 * clamp((p.y - 9.5) * 1.6, 0.0, 1.0), .42, .16)) * .8);
    r = near(r, vec2(roof, hole < .25 ? M_DOME : M_ROOF));
    // Beams
    vec2 b = abs(mod(p.xz + .5, 1.0) - .5);
    float beam = max(max(min(b.x, b.y) - .07, abs(p.y - ROOF) - .16), -hole + .25);
    r = near(r, vec2(max(beam, BACK - p.z), M_WOOD));
    // Walls: the mihrab, the windows
    float n = niche(p);
    float q = max(WALL - p.z, -n);
    float wx = min(abs(abs(p.x) - 6.0), abs(abs(p.x) - 11.0));
    q = max(q, -max(arched(vec2(wx, p.y - 2.6), .85, 2.2), p.z - WALL - .35));
    float zb = p.z - bz.y;
    float s = max(SIDE - abs(p.x), -max(arched(vec2(abs(zb), p.y - 2.2), .95, 2.5), abs(p.x) - SIDE - .35));
    r = near(r, vec2(max(min(q, max(s, BACK - .4 - p.z)), p.y - 9.5), M_WALL));
    // The frame of the mihrab and its two small columns
    float fr = max(max(abs(p.z - WALL) - .13, abs(p.x) - 2.15), p.y - 5.35);
    fr = max(fr, -(length(vec2(p.x, max(p.y - 3.1, 0.0))) - 1.42));
    r = near(r, vec2(fr, M_MIHRAB));
    vec3 mc = vec3(abs(p.x) - 1.56, p.y - 1.55, p.z - WALL + .2);
    r = near(r, vec2(cyl(mc, .085, 1.5), M_GOLD));
    // The courtyard: its walls and two minarets
    if (p.z < BACK + 4.0) {
        float cw = max(SIDE + 4.0 - abs(p.x), p.y - 7.4);
        cw = min(cw, max(p.z + 62.0 < 0.0 ? 0.0 : p.z + 62.0, p.y - 7.4));
        vec3 m = vec3(abs(p.x) - SIDE - 1.5, p.y, p.z + 60.0);
        float shaft = cyl(m - vec3(0, 11.0, 0), 1.35, 11.0);
        shaft = min(shaft, cyl(m - vec3(0, 14.8, 0), 1.95, .22));
        shaft = min(shaft, cyl(m - vec3(0, 22.0, 0), 1.75, .2));
        shaft = min(shaft, cyl(m - vec3(0, 24.4, 0), .8, 2.4));
        shaft = min(shaft, length((m - vec3(0, 27.0, 0)) * vec3(1, .62, 1)) * .8 - .75);
        r = near(r, vec2(min(cw, shaft), M_OUT));
    }
    r = near(r, lamp(p, bx, bz));
    return r;
}

vec3 normalAt(vec3 p) {
    vec2 e = vec2(.0025, -.0025);
    return normalize(e.xyy * map(p + e.xyy).x + e.yyx * map(p + e.yyx).x + e.yxy * map(p + e.yxy).x + e.xxx * map(p + e.xxx).x);
}

// ---- Ornament ----

// k: how many pattern units there are in a metre.
float line(float d, float w, float k) { float a = foot * k + 1e-4; return 1.0 - smoothstep(w - a, w + a, abs(d)); }
float fillIn(float d, float k) { float a = foot * k + 1e-4; return 1.0 - smoothstep(-a, a, d); }
// Eight-pointed star in a unit cell: negative inside.
float star8(vec2 p, float r) { p = abs(p); return min(max(p.x, p.y) - r, (p.x + p.y) * .7071 - r); }

// Star and cross tiling: x = distance to its lines, y = which tile.
vec2 girih(vec2 p) {
    vec2 q = fract(p) - .5, h = fract(p + .5) - .5;
    float a = star8(q, .345), b = star8(h, .155);
    float l = min(abs(a), abs(b));
    vec2 k = abs(q);
    l = min(l, a > 0.0 && b > 0.0 ? abs(abs(k.x - k.y)) * .7071 : 1.0);
    return vec2(l, a < 0.0 ? 1.0 : b < 0.0 ? 2.0 : 0.0);
}

vec3 tiles(vec2 p, float k) {
    vec2 g = girih(p);
    vec3 c = g.y > 1.5 ? vec3(.62, .42, .12) : g.y > .5 ? vec3(.02, .16, .30) : vec3(.03, .30, .28);
    vec2 q = fract(p) - .5;
    float in_ = star8(q, .2);
    if (g.y > .5 && g.y < 1.5) c = mix(c, vec3(.70, .66, .54), fillIn(in_, k) * .85);
    c = mix(c, vec3(.04, .22, .36), fillIn(length(q) - .1, k) * step(.5, g.y) * step(g.y, 1.5));
    return mix(c, vec3(.80, .66, .36), line(g.x, .018, k));
}

// Coloured glass, set in a lattice of stars. p runs over the window, a cell to a unit.
vec3 glass(vec2 p, float pick, float w) {
    vec2 c = floor(p), q = fract(p) - .5;
    float a = star8(q, .36), h = hash(c + pick * 7.0);
    vec3 ruby = vec3(1.0, .10, .09), amber = vec3(1.0, .55, .10), blue = vec3(.10, .28, 1.0), green = vec3(.10, .80, .36);
    vec3 star = h < .3 ? ruby : h < .56 ? blue : h < .8 ? amber : green;
    float ring = star8(q, .2);
    vec3 g = a < 0.0 ? (ring < 0.0 ? vec3(1.0, .86, .55) : star) : mix(blue, green, step(.5, hash(c + floor(p + .5) * 3.0))) * .8;
    float lead = min(min(abs(a), abs(ring)), a > 0.0 ? min(abs(q.x), abs(q.y)) : 1.0);
    float open = smoothstep(.018 - w * .3, .034 + w * .3, lead);
    // Seen from far, the pattern melts into its average.
    vec3 mean = pick < .5 ? vec3(.62, .42, .30) : vec3(.44, .42, .48);
    return mix(g * open, mean * .72, smoothstep(.2, .8, w));
}

// The light that comes in at p from direction l: which window it passed, and its colour.
vec3 through(vec3 p, vec3 l, float soft) {
    float tx = l.x == 0.0 ? 1e6 : (sign(l.x) * SIDE - p.x) / l.x;
    float tz = l.z == 0.0 ? 1e6 : ((l.z > 0.0 ? WALL : BACK) - p.z) / l.z;
    float ty = l.y <= 0.0 ? 1e6 : (ROOF - p.y) / l.y;
    float t = min(tx, min(tz, ty));
    vec3 h = p + l * t;
    if (t == ty) {                          // the ring of small windows under the dome
        vec2 d = h.xz - DOME.xz;
        if (length(d) > DOME_R) return vec3(0.0);
        float y = DOME.y - ROOF, k = 0.0;
        float bq = dot(d, l.xz), aq = dot(l.xz, l.xz), cq = dot(d, d) - DOME_R * DOME_R;
        float s = (-bq + sqrt(max(bq * bq - aq * cq, 0.0))) / max(aq, 1e-5);
        float yy = s * l.y; vec2 e = d + l.xz * s;
        float a = atan(e.y, e.x) * 12.0 / (2.0 * PI);
        return yy < y - .12 && yy > .2 && abs(fract(a) - .5) < .27 ? vec3(1.0, .93, .78) : vec3(0.0);
    }
    if (t == tz) {
        if (l.z < 0.0) {                    // the open arcade
            vec3 bx = bayX(h.x);
            return vec3(smoothstep(.03, -.03, opening(h.x - bx.y, h.y, bx.z)));
        }
        float cx = abs(abs(h.x) - 6.0) < 2.5 ? 6.0 : 11.0;
        vec2 q = vec2(abs(h.x) - cx, h.y - 2.6);
        return arched(q, .85, 2.2) < 0.0 ? glass(q * 2.35 + .5, 1.0, soft) : vec3(0.0);
    }
    vec3 bz = bayZ(h.z);
    vec2 q = vec2(h.z - bz.y, h.y - 2.2);
    return h.z > BACK && arched(vec2(abs(q.x), q.y), .95, 2.5) < 0.0 ? glass(q * 2.1 + .5, 0.0, soft) : vec3(0.0);
}

vec3 sky(vec3 d) {
    vec3 c = mix(uSkyLow, uSkyTop, pow(clamp(d.y, 0.0, 1.0), .55));
    float s = max(dot(d, uSun), 0.0);
    c += uSunColor * (pow(s, 900.0) * 6.0 + pow(s, 24.0) * .05);
    if (uStars > 0.0) {
        vec3 a = abs(d);
        vec2 u = a.y > a.x && a.y > a.z ? d.xz / a.y : a.x > a.z ? d.yz / a.x + 3.0 : d.xy / a.z + 7.0;
        vec2 g = floor(u * 90.0), f = fract(u * 90.0) - .5;
        float h = hash(g);
        c += uStars * step(.955, h) * smoothstep(.10 + .16 * fract(h * 97.0), .0, length(f - (vec2(hash(g + 3.0), hash(g + 9.0)) - .5) * .5)) * (.15 + 1.9 * pow(fract(h * 97.0), 2.0)) * vec3(.85, .92, 1.0);
        float band = exp(-pow(dot(d, normalize(vec3(.62, .35, .70))) * 3.6, 2.0));
        c += uStars * band * fbm(u * 5.0) * vec3(.055, .06, .085);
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

// ---- Light ----

float march(vec3 ro, vec3 rd, float far, out float mat) {
    float t = .02; mat = 0.0;
    for (int i = 0; i < 170; i++) {
        vec2 h = map(ro + rd * t);
        if (h.x < .0007 * t + .0004) { mat = h.y; return t; }
        t += h.x * .82;
        if (t > far) break;
    }
    return far;
}
float shadow(vec3 p, vec3 l, float far) {
    float t = .05, r = 1.0;
    for (int i = 0; i < 60; i++) {
        vec2 h = map(p + l * t);
        // Coloured glass and the roof opening are handled by through().
        if (h.x < .001) return 0.0;
        r = min(r, 26.0 * h.x / t);
        t += clamp(h.x * .9, .015, 1.2);
        if (t > far) break;
    }
    return clamp(r, 0.0, 1.0);
}
float occlusion(vec3 p, vec3 n) {
    float o = 0.0, w = 1.0;
    for (int i = 1; i <= 6; i++) { float h = .035 * float(i * i) + .01; o += (h - map(p + n * h).x) * w; w *= .62; }
    return clamp(1.0 - 1.15 * o, 0.0, 1.0);
}
// How far to the wall the light comes from, so that the wall itself casts no shadow.
float toWall(vec3 p, vec3 l) {
    float t = l.y > 0.0 ? (ROOF - p.y) / l.y : 1e3;
    t = min(t, l.x == 0.0 ? 1e3 : (sign(l.x) * SIDE - p.x) / l.x);
    return min(t, l.z == 0.0 ? 1e3 : ((l.z > 0.0 ? WALL : BACK) - p.z) / l.z);
}
bool inside(vec3 p) { return p.z > BACK && p.y < 13.0; }

vec3 direct(vec3 p, vec3 n) {
    float k = dot(n, uSun);
    if (k <= 0.0 || uSunColor.r + uSunColor.b < .002) return vec3(0.0);
    if (!inside(p)) return uSunColor * k * shadow(p + n * .02, uSun, 60.0);
    vec3 g = through(p, uSun, foot * 4.0 + .05);
    if (g.r + g.g + g.b < .01) return vec3(0.0);
    return uSunColor * k * g * shadow(p + n * .02, uSun, max(toWall(p, uSun) - .45, .1));
}

const vec3 FLAME = vec3(1.0, .62, .28);
vec3 lamplight(vec3 p, vec3 n, vec3 v, float gloss, out vec3 shine) {
    vec3 s = vec3(0.0); shine = vec3(0.0);
    vec3 bx = bayX(p.x), bz = bayZ(p.z);
    for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
        vec3 cx = bayX(clamp(bx.y + float(i) * (bx.z + 2.6), -15.9, 15.9)), cz = bayZ(clamp(bz.y + float(j) * (bz.z + 2.6), BACK, 5.0));
        bool nave = abs(cx.y) < .1;
        vec3 l = vec3(cx.y, nave ? 4.9 : 4.35, cz.y) - p;
        float d2 = dot(l, l); l /= sqrt(d2);
        float e = (nave ? 5.2 : 2.3) / (d2 + .35) * exp(-d2 * .022);
        s += FLAME * e * clamp(dot(n, l) * .75 + .25, 0.0, 1.0);
        if (gloss > 0.0) shine += FLAME * e * pow(max(dot(reflect(v, n), l), 0.0), 60.0) * gloss;
    }
    s *= uLamps; shine *= uLamps;
    return s;
}
vec3 daylight(vec3 p, vec3 n) {
    if (!inside(p)) return mix(uSkyLow, uSkyTop, .6) * (.55 + .45 * n.y) * .9 + uAmbient * .5;
    // Bright near the courtyard and the windows, dim in the middle; the sunlit floor lights the arches from below.
    float court = 1.0 / (1.0 + pow(max(p.z - BACK, 0.0) * .16, 2.0));
    float sides = 1.0 / (1.0 + pow((SIDE - abs(p.x)) * .22, 2.0)), front = 1.0 / (1.0 + pow((WALL - p.z) * .22, 2.0));
    float dome = exp(-dot(p.xz - DOME.xz, p.xz - DOME.xz) * .06);
    float e = .42 + court * (1.0 - .6 * n.z) * 1.6 + sides * (.7 + .5 * sign(p.x) * n.x) + front * (.5 + .4 * n.z) + dome * (.5 + .5 * abs(n.y)) * .7;
    return uAmbient * e * (1.0 + .28 * vec3(1.0, .55, .2) * max(-n.y, 0.0)) * (.72 + .28 * n.y * .5 + .14);
}

struct Surface { vec3 color; float rough; float mirror; vec3 glow; };

Surface material(vec3 p, vec3 n, float m) {
    Surface s = Surface(vec3(.6), .8, 0.0, vec3(0.0));
    vec3 bx = bayX(p.x), bz = bayZ(p.z);
    vec3 cream = vec3(.72, .63, .49);
    if (m == M_FLOOR) {
        float v = fbm(p.xz * vec2(1.1, 1.4) + 2.2 * fbm(p.xz * .7));
        vec3 marble = mix(vec3(.70, .67, .60), vec3(.44, .41, .36), smoothstep(.42, .75, v));
        marble = mix(marble, vec3(.86, .83, .76), smoothstep(.02, .0, abs(v - .47)) * .6);
        s.color = marble; s.rough = .1; s.mirror = .5;
        if (p.z < BACK - .3) {
            // A basin of still water in the courtyard
            vec2 b = abs(p.xz - vec2(0.0, -38.0)) - vec2(2.6, 4.6);
            float w = length(max(b, 0.0)) + min(max(b.x, b.y), 0.0);
            if (w < 0.0) { s.color = vec3(.012, .035, .045) * (1.0 + tiles(p.xz * 1.5, 1.5) * 1.5); s.mirror = 1.0; s.rough = .02; return s; }
            if (w < .5) { s.color = mix(tiles(p.xz * 2.0, 2.0), vec3(.72, .54, .24), max(line(w - .03, .025, 1.0), line(w - .47, .025, 1.0))); s.mirror = .2; return s; }
            s.mirror = .28; vec2 g = abs(fract(p.xz / 1.5) - .5); s.color *= mix(.75, 1.0, smoothstep(.49, .485, max(g.x, g.y))); return s; }
        // Carpets between the columns, in prayer rows
        vec2 e = vec2(bx.z - .75 - abs(p.x - bx.y), bz.z - .55 - abs(p.z - bz.y));
        if (bz.y > 0.0) e.y = min(5.2 - p.z, p.z - .55);
        if (abs(p.x) < 1.15 && p.z < -7.0) e.x = -1.0;  // the marble path up the nave
        if (abs(p.x) < 3.5 && p.z < -7.0) e.x = min(e.x, abs(p.x) - 1.15);
        float in_ = min(e.x, e.y);
        if (in_ > 0.0) {
            vec3 red = vec3(.30, .022, .03);
            vec2 q = vec2(p.x - bx.y, p.z);
            vec2 g = girih(q * 1.6);
            vec3 c = mix(red, vec3(.42, .06, .045), step(1.5, g.y));
            c = mix(c, vec3(.52, .33, .12), line(g.x, .022, 1.6) * .7);
            // A prayer arch for each person
            vec2 u = vec2(mod(q.x + .35, .7) - .35, mod(p.z, 1.25));
            float arch = max(abs(u.x) - .27 * sqrt(clamp((1.12 - u.y) / .42, 0.0, 1.0)), .12 - u.y);
            c = mix(c, red * .62, fillIn(arch, 1.0) * .85);
            c = mix(c, vec3(.62, .43, .17), line(arch, .012, 1.0));
            c = mix(c, vec3(.05, .09, .16), step(in_, .30));
            c = mix(c, vec3(.62, .43, .17), max(line(in_ - .30, .015, 1.0), line(in_ - .10, .012, 1.0)));
            vec2 bd = girih(p.xz * 5.0);
            if (in_ < .28 && in_ > .12) c = mix(c, vec3(.55, .36, .14), line(bd.x, .05, 5.0));
            s.color = c * (.86 + .28 * noise(p.xz * 90.0)); s.rough = 1.0; s.mirror = 0.0;
        }
    } else if (m == M_ARCH) {
        bool alongX = abs(p.z - bz.x) < .36 && abs(p.x - bx.x) > .36;
        float u = alongX ? p.x - bx.y : p.z - bz.y, hb = alongX ? bx.z : bz.z, cy = hb > 3.2 ? 4.45 : 4.75;
        float o = opening(u, p.y, hb), a = atan(u, p.y - cy);
        float k = floor(a * 21.0 / PI + .5);
        vec3 red = vec3(.42, .13, .075) * (.8 + .4 * hash(vec2(k, 3.0)));
        vec3 c = cream * (.93 + .14 * fbm(p.xy * 3.0 + p.z * 3.0));
        if (o < .62) {
            c = mod(k, 2.0) < .5 ? red : cream;
            c *= .72 + .28 * smoothstep(.0, .05, abs(fract(a * 21.0 / PI + .5) - .5) < .46 ? 1.0 : 0.0);
        } else {
            vec2 g = girih(vec2(u, p.y) * 1.7);
            float field = smoothstep(.70, .74, o) * smoothstep(8.2, 8.1, p.y);
            c = mix(c, vec3(.045, .17, .20), field * step(.5, g.y) * .75);
            c = mix(c, vec3(.66, .47, .18), field * line(g.x, .03, 1.7));
            c = mix(c, vec3(.60, .42, .15), line(o - .68, .025, 1.0));
        }
        s.color = c;
    } else if (m == M_COLUMN) {
        float v = fbm(vec2(atan(p.z - bz.x, p.x - bx.x) * 1.3, p.y * 1.6) + bx.x * 3.0 + bz.x);
        s.color = mix(vec3(.62, .57, .48), vec3(.33, .27, .22), smoothstep(.45, .8, v)); s.rough = .16; s.mirror = .13;
    } else if (m == M_STONE) { s.color = cream * .95; s.rough = .5;
    } else if (m == M_GOLD) { s.color = vec3(.74, .49, .17); s.rough = .25; s.mirror = .38;
    } else if (m == M_ROOF) {
        vec2 g = girih(p.xz);
        s.color = mix(vec3(.16, .075, .035), vec3(.03, .12, .14), step(.5, g.y));
        s.color = mix(s.color, vec3(.62, .43, .15), line(g.x, .03, 1.0));
    } else if (m == M_WOOD) { s.color = vec3(.20, .10, .045) * (.8 + .4 * noise(p.xz * vec2(9.0, 40.0)));
    } else if (m == M_WALL || m == M_MIHRAB) {
        bool front = p.z > WALL - .3;
        vec2 u = front ? p.xy : vec2(p.z, p.y);
        vec3 c = cream * (.92 + .16 * fbm(u * 2.0));
        vec2 w; float wd;
        if (front) { float cx = abs(abs(p.x) - 6.0) < 2.5 ? 6.0 : 11.0; w = vec2(abs(p.x) - cx, p.y - 2.6); wd = arched(vec2(abs(w.x), w.y), .85, 2.2); }
        else { w = vec2(p.z - bz.y, p.y - 2.2); wd = arched(vec2(abs(w.x), w.y), .95, 2.5); }
        bool pane = front ? p.z > WALL + .3 && niche(p) > .2 : abs(p.x) > SIDE + .3;
        if (pane) {
            vec3 g = glass(front ? w * 2.35 + .5 : w * 2.1 + .5, front ? 1.0 : 0.0, foot * 4.4);
            float toward = max(front ? uSun.z : uSun.x * sign(p.x), 0.0);
            s.color = vec3(.02); s.rough = .3;
            s.glow = g * (mix(uSkyLow, uSkyTop, .4) * 1.5 + uSunColor * toward * .22);
            return s;
        }
        if (u.y < 2.05) { c = tiles(u * 1.9, 1.9); s.rough = .25; s.mirror = .08; }
        c = mix(c, vec3(.62, .44, .17), max(line(u.y - 2.12, .05, 1.0), line(u.y - .14, .05, 1.0)));
        if (u.y > 2.12) {
            c = mix(c, vec3(.60, .42, .16), line(wd - .16, .035, 1.0));
            vec2 g = girih(u * 1.25);
            float frieze = step(6.7, u.y) * step(u.y, 7.7);
            c = mix(c, mix(vec3(.04, .14, .26), vec3(.03, .27, .25), step(1.5, g.y)), frieze);
            c = mix(c, vec3(.70, .50, .20), frieze * line(g.x, .035, 1.25));
            c = mix(c, vec3(.62, .44, .17), max(line(u.y - 6.7, .04, 1.0), line(u.y - 7.7, .04, 1.0)));
        }
        if (front && m == M_WALL && niche(p) < .06 && p.z > WALL - .02) {   // inside the mihrab
            float a = atan(p.x, p.z - WALL + .001) / PI * 6.0;
            float up = p.y > 3.1 ? 3.1 + 1.35 * atan(p.y - 3.1, length(vec2(p.x, p.z - WALL))) : p.y;
            c = tiles(vec2(a * .8, up * 1.15 + .5), 1.15);
            if (p.y > 3.1) { float ray = abs(fract(atan(p.x, p.y - 3.1) * 11.0 / PI) - .5); c = mix(vec3(.03, .20, .30), vec3(.76, .55, .22), smoothstep(.2, .3, ray)); }
            c = mix(c, vec3(.78, .57, .22), line(p.y - 3.1, .05, 1.0));
            s.rough = .2; s.mirror = .12;
        } else if (m == M_MIHRAB) {
            float o = length(vec2(p.x, max(p.y - 3.1, 0.0))) - 1.42;
            vec2 g = girih(p.xy * 2.6);
            c = mix(vec3(.02, .12, .24), vec3(.02, .24, .24), step(1.5, g.y));
            c = mix(c, vec3(.80, .59, .24), line(g.x, .05, 2.6));
            float edge = min(2.15 - abs(p.x), 5.35 - p.y);
            float band = min(o, edge);
            c = mix(c, vec3(.78, .57, .22), step(band, .10) );
            c = mix(c, vec3(.70, .64, .52), step(.10, band) * step(band, .16));
            s.rough = .22; s.mirror = .14;
        }
        s.color = c;
    } else if (m == M_DOME) {
        vec3 d = p - DOME; float a = atan(d.z, d.x), up = d.y > 0.0 ? asin(clamp(d.y / DOME_R, 0.0, 1.0)) / (PI * .5) : 0.0;
        float r = 1.0 - up;
        if (d.y < 0.0) {
            float k = abs(fract(a * 12.0 / (2.0 * PI)) - .5);
            s.color = cream; s.color = mix(s.color, vec3(.66, .47, .18), max(line(d.y + .06, .03, 1.0), line(k - .32, .02, 1.0)));
            if (k < .27 && d.y > -.8 && d.y < -.12) { s.color = vec3(.02); s.glow = mix(uSkyLow, uSkyTop, .3) * 1.3 + uSunColor * .05; }
        } else {
            vec2 q = vec2(a / (2.0 * PI) * 16.0, -log(max(r, .02)) * 2.5);
            vec2 g = girih(q);
            s.color = mix(vec3(.02, .10, .22), vec3(.02, .24, .25), step(1.5, g.y));
            if (g.y > .5 && g.y < 1.5) s.color = mix(s.color, vec3(.72, .53, .22), fillIn(star8(fract(q) - .5, .17), 1.4) * .8);
            s.color = mix(s.color, vec3(.82, .60, .24), line(g.x, .04, 1.4));
            float rose = r - .16 - .035 * cos(a * 16.0);
            s.color = mix(s.color, vec3(.80, .59, .24), fillIn(rose, 1.0));
            s.color = mix(s.color, vec3(.03, .16, .28), fillIn(r - .10 - .02 * cos(a * 8.0), 1.0));
        }
        s.rough = .3; s.mirror = .08;
    } else if (m == M_LAMP) {
        s.color = vec3(.5, .4, .3); s.rough = .1; s.mirror = .1;
        s.glow = FLAME * vec3(1.0, 1.02, 1.05) * (abs(p.x) < 3.5 ? 5.0 : 2.7) * uLamps;
    } else if (m == M_OUT) {
        s.color = cream * (.80 + .2 * fbm(p.xy * .6 + p.z * .4));
        bool back = p.z < -61.8 && abs(p.x) < SIDE + 3.0;
        bool tower = !back && abs(p.x) < SIDE + 3.6 && p.z < -57.0;
        if (tower) {
            float a = atan(p.x - sign(p.x) * (SIDE + 1.5), p.z + 60.0) / PI * 8.0;
            vec2 g = girih(vec2(a, p.y * 1.2));
            float band = step(.72, abs(fract(p.y / 5.2) - .5) * 2.0);
            s.color = mix(s.color, mix(vec3(.03, .15, .28), vec3(.03, .28, .26), step(1.5, g.y)), band);
            s.color = mix(s.color, vec3(.72, .53, .22), band * line(g.x, .05, 1.2));
        } else {
            float u = back ? p.x : p.z, cell = mod(u + 2.5, 5.0) - 2.5;
            float o = opening(cell, p.y, 2.5), k = floor(atan(cell, p.y - 4.75) * 21.0 / PI + .5);
            if (o < 0.0) { vec2 g = girih(vec2(u, p.y)); s.color = mix(vec3(.05, .16, .24), vec3(.04, .24, .24), step(1.5, g.y)); s.color = mix(s.color, vec3(.70, .52, .22), line(g.x, .035, 1.0)); if (p.y < 1.0) s.color = cream * .7; }
            else if (o < .55 && p.y > 4.0) s.color = mod(k, 2.0) < .5 ? vec3(.40, .13, .08) : cream;
            else if (p.y < 4.0) s.color = cream * .9;
            s.color = mix(s.color, vec3(.60, .42, .16), max(line(o - .6, .03, 1.0) * step(4.0, p.y), line(p.y - 7.15, .06, 1.0)));
        }
    }
    return s;
}

vec3 lit(vec3 p, vec3 n, vec3 rd, Surface s) {
    float ao = occlusion(p, n);
    vec3 shine;
    vec3 lamps = lamplight(p, n, rd, 1.0 - s.rough, shine);
    vec3 day = daylight(p, n);
    vec3 sun = direct(p, n);
    vec3 e = sun + (day + lamps) * mix(ao * ao, 1.0, .05);
    vec3 h = normalize(uSun - rd);
    vec3 spec = sun * pow(max(dot(n, h), 0.0), mix(180.0, 4.0, s.rough)) * (1.0 - s.rough) * 1.5 + shine * ao;
    return s.color * e + spec + s.glow;
}

// Sunbeams: the dust in the hall, lit through the windows.
vec3 beams(vec3 ro, vec3 rd, float t, float dither) {
    vec3 sum = vec3(0.0);
    const int N = 40;
    float far = min(t, 34.0), dt = far / float(N);
    for (int i = 0; i < N; i++) {
        vec3 p = ro + rd * dt * (float(i) + dither);
        if (!inside(p)) break;
        vec3 g = through(p, uSun, .5);
        if (g.r + g.g + g.b > .01) sum += g * (map(p + uSun * .9).x > .0 && map(p + uSun * 2.2).x > 0.0 ? 1.0 : 0.0) * exp(-dt * float(i) * .035);
    }
    float phase = .35 + 1.5 * pow(max(dot(rd, uSun), 0.0), 5.0);
    if (!inside(ro)) return sum;
    vec3 haze = uAmbient * .016 + FLAME * uLamps * .006;
    return sum * dt * uSunColor * .034 * phase + haze * (1.0 - exp(-t * .06)) * 6.0;
}

// The colour seen from ro towards rd. n: the surface normal, keep: how much of a mirror it is
// (the app adds the reflection of the floating ayah itself), t: how far it is.
vec3 look(vec3 ro, vec3 rd, float dither, out vec3 n, out float keep, out float t) {
    vec3 sum = vec3(0.0), weight = vec3(1.0), o = ro, d = rd;
    float gone = 0.0;
    n = -rd; keep = 0.0; t = 90.0;
    for (int bounce = 0; bounce < 2; bounce++) {
        float m, far = march(o, d, bounce == 0 ? 90.0 : 60.0, m);
        gone += far;
        if (bounce == 0) t = far;
        if (m == 0.0) { sum += weight * sky(d); break; }
        vec3 p = o + d * far, q = normalAt(p);
        float facing = max(dot(-d, q), 0.0);
        foot = gone * uPixel / sqrt(max(facing, .04));
        Surface s = material(p, q, m);
        vec3 c = lit(p, q, d, s);
        float f = 0.0;
        if (bounce == 0 && s.mirror > .02) f = m == M_GOLD ? s.mirror : s.mirror * (.18 + .82 * pow(1.0 - facing, 3.0));
        sum += weight * c * (1.0 - f);
        if (bounce == 0) { n = q; keep = f; }
        if (f <= 0.0) break;
        weight = m == M_GOLD ? vec3(1.6, 1.18, .61) * f : vec3(f);
        o = p + q * .012; d = reflect(d, q);
    }
    return sum + beams(ro, rd, t, dither);
}
