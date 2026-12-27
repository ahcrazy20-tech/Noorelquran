// The Kaaba and the space around it. x: out of the side with the door, -z: out of the side of the Hijr.
// The Black Stone is at the corner (+x, +z). Seen from above, tawaf runs against the clock.
uniform sampler2D uCloth;  // the embroidery: four bands, one for each side, and the curtain of the door
uniform float uGuide;      // the practice line at the Black Stone, 0..1

const vec3 HALF = vec3(5.02, 6.55, 5.93);
const float BASE = .25;
const vec3 HOUSE = vec3(0.0, 6.8, 0.0);
const vec2 STATION = vec2(16.0, 2.2);           // the station of Ibrahim
const float HIJR_R = 4.45, HIJR_W = 1.5, HIJR_H = 1.31, HIJR_GAP = 2.3, HIJR_C = -9.94;
const vec3 STONE = vec3(5.02, 1.35, 5.93);
const float RING = 54.0;
const vec2 MID = vec2(0.0, -4.0);

const int SKY = 0, FLOOR = 1, CLOTH = 2, SKIRT = 3, HIJR = 4, POST = 5, BLACK = 6, ARCADE = 7, TOWER = 8, SPOUT = 9, ROOFTOP = 10;

// The low wall of the Hijr seen from above: negative inside the marble.
float hijr(vec2 p) {
    p.y = -(p.y - HIJR_C);
    float r = p.y > 0.0 ? length(p) : abs(p.x);
    return max(abs(r - HIJR_R - HIJR_W * .5) - HIJR_W * .5, p.y > 0.0 ? -1.0 : -p.y - (-HALF.z - HIJR_GAP - HIJR_C));
}
float hitHijr(vec3 o, vec3 d, float far, out vec3 n) {
    n = vec3(0, 1, 0);
    vec3 b = vec3(HIJR_R + HIJR_W, HIJR_H * .5, 4.0), m;
    vec3 c = vec3(0.0, HIJR_H * .5, -12.1);
    vec3 im = 1.0 / d, k = abs(im) * b, q = im * (o - c), t1 = -q - k, t2 = -q + k;
    float a = max(max(max(t1.x, t1.y), t1.z), 0.0), z = min(min(min(t2.x, t2.y), t2.z), far);
    if (a > z) return -1.0;
    float t = a, flat_ = length(d.xz);
    for (int i = 0; i < 40; i++) {
        vec3 p = o + d * t;
        float h = hijr(p.xz);
        if (h < .004) {
            if (p.y > HIJR_H - .012) return t;
            vec2 e = vec2(.01, 0.0);
            n = normalize(vec3(hijr(p.xz + e.xy) - h, 0.0, hijr(p.xz + e.yx) - h)); return t;
        }
        t += h / max(flat_, .02);
        if (t > z) break;
    }
    return -1.0;
}

// The nearest thing along the ray.
float trace(vec3 o, vec3 d, bool all, out vec3 n, out int id) {
    float t = 1e5, h; vec3 m;
    id = SKY; n = vec3(0, 1, 0);
    if (d.y < 0.0) { t = -o.y / d.y; id = FLOOR; }
    h = hitBox(o, d, HOUSE, HALF, m); if (h > 0.0 && h < t) { t = h; n = m; id = m.y > .5 ? ROOFTOP : CLOTH; }
    h = hitBox(o, d, vec3(0, .22, 0), vec3(HALF.x + .42, .22, HALF.z + .42), m); if (h > 0.0 && h < t) { t = h; n = m; id = SKIRT; }
    h = hitHijr(o, d, t, m); if (h > 0.0 && h < t) { t = h; n = m; id = HIJR; }
    h = hitPost(o, d, STATION, .62, 0.0, 2.35, m); if (h > 0.0 && h < t) { t = h; n = m; id = POST; }
    {   // the small dome over the station
        vec3 p = o - vec3(STATION.x, 2.3, STATION.y); float b = dot(p, d), k = b * b - dot(p, p) + .50 * .50;
        h = -b - sqrt(max(k, 0.0)); if (k > 0.0 && h > 0.0 && h < t && p.y + d.y * h > 0.0) { t = h; n = normalize(p + d * h); id = POST; }
    }
    {   // the silver frame of the Black Stone
        vec3 r = vec3(.34, .42, .34), p = (o - STONE) / r, e = d / r; float a = dot(e, e), b = dot(p, e), k = b * b - a * (dot(p, p) - 1.0);
        h = (-b - sqrt(max(k, 0.0))) / a; if (k > 0.0 && h > 0.0 && h < t) { t = h; n = normalize((p + e * h) / r); id = BLACK; }
    }
    h = hitBox(o, d, vec3(0, 13.0, -HALF.z - .95), vec3(.16, .14, .95), m); if (h > 0.0 && h < t) { t = h; n = m; id = SPOUT; }
    // The building around: a ring seen from inside.
    vec2 q = o.xz - MID; float a = dot(d.xz, d.xz), b = dot(q, d.xz), c = dot(q, q) - RING * RING;
    h = (-b + sqrt(max(b * b - a * c, 0.0))) / a;
    if (h > 0.0 && h < t && o.y + d.y * h < 21.5) { t = h; n = vec3(-(q + d.xz * h) / RING, 0.0).xzy; id = ARCADE; }
    if (all && id == SKY) for (int i = 0; i < 9; i++) {
        float w = (float(i) + .5) * 2.0 * PI / 9.0 + (mod(float(i), 2.0) - .5) * .32;
        vec2 e = MID + vec2(cos(w), sin(w)) * (RING + 9.0);
        if (hitPost(o, d, e, 3.4, 0.0, 78.0, m) < 0.0) continue;
        h = hitPost(o, d, e, 2.2, 0.0, 34.0, m); if (h > 0.0 && h < t) { t = h; n = m; id = TOWER; }
        h = hitPost(o, d, e, 1.7, 34.0, 52.0, m); if (h > 0.0 && h < t) { t = h; n = m; id = TOWER; }
        h = hitPost(o, d, e, 1.1, 52.0, 62.0, m); if (h > 0.0 && h < t) { t = h; n = m; id = TOWER; }
        h = hitPost(o, d, e, 3.2, 33.0, 34.6, m); if (h > 0.0 && h < t) { t = h; n = m; id = TOWER; }
        h = hitPost(o, d, e, 2.6, 51.0, 52.4, m); if (h > 0.0 && h < t) { t = h; n = m; id = TOWER; }
        // The crown: a tall drop with a golden crescent's staff.
        vec3 g = vec3(1.0, .26, 1.0), p = (o - vec3(e.x, 62.0, e.y)) * g, q = d * g; float A = dot(q, q), B = dot(p, q), K = B * B - A * (dot(p, p) - 2.2);
        h = (-B - sqrt(max(K, 0.0))) / A; if (K > 0.0 && h > 0.0 && h < t) { t = h; n = normalize((p + q * h) * g); id = TOWER; }
        h = hitPost(o, d, e, .16, 66.0, 73.0, m); if (h > 0.0 && h < t) { t = h; n = m; id = TOWER; }
    }
    return t;
}

float sunlight(vec3 p, vec3 n) {
    float k = dot(n, uSun);
    if (k <= 0.0 || uSunColor.r + uSunColor.b < .002) return 0.0;
    vec3 o = p + n * .02;
    float s = pastBox(o, uSun, HOUSE, HALF, .02);
    if (s > 0.0 && uSun.y > .02) {
        s *= pastBox(o, uSun, vec3(STATION.x, 1.35, STATION.y), vec3(.5, 1.35, .5), .03);
        float t = max((HIJR_H - o.y) / uSun.y, 0.0); vec2 q = o.xz;
        // The Hijr is low: a few steps along its shadow are enough.
        if (o.y < HIJR_H) for (int i = 1; i <= 5; i++) s = min(s, clamp(.5 + 9.0 * hijr(q + uSun.xz * t * (float(i) - .5) * .2), 0.0, 1.0));
        // The building around keeps the low sun out.
        vec2 r = o.xz - MID; float a = dot(uSun.xz, uSun.xz), b = dot(r, uSun.xz);
        if (dot(r, r) < RING * RING * .99) { float h = (-b + sqrt(max(b * b - a * (dot(r, r) - RING * RING), 0.0))) / max(a, 1e-4); s *= smoothstep(20.0, 24.0, o.y + uSun.y * h); }
    }
    return s * k;
}
// How open a place is to the sky.
float open_(vec3 p, vec3 n) {
    vec3 q = max(abs(p - HOUSE) - HALF, 0.0);
    float near = length(q), facing = clamp(dot(n, normalize(HOUSE - p)) * .5 + .5, 0.0, 1.0);
    float o = 1.0 - .62 * exp(-near * .42) * (.25 + facing);
    if (p.y < HIJR_H) o *= 1.0 - .45 * exp(-max(hijr(p.xz), 0.0) * 2.6) * step(.001, hijr(p.xz));
    o *= 1.0 - .5 * exp(-max(length(p.xz - STATION) - .62, 0.0) * 2.2) * step(p.y, .5);
    return o;
}

struct Look { vec3 color; float mirror; float gloss; vec3 glow; };

bool mirrored = false;   // the ayat are never drawn in the reflection on the floor

vec3 thread(float k) { return mix(vec3(.50, .31, .09), vec3(1.0, .74, .32), k); }

Look cloth(vec3 p, vec3 n, float foot) {
    Look s = Look(vec3(.012, .012, .013), 0.0, .25, vec3(0.0));
    bool door = n.x > .5, hj = n.z < -.5, back = n.x < -.5;
    // u runs to the right for someone who faces the wall.
    float u = door ? -p.z : back ? p.z : hj ? -p.x : p.x, half_ = abs(n.x) > .5 ? HALF.z : HALF.x, y = p.y - BASE;
    // The weave: chevron bands, black on black.
    float zig = abs(fract(u * 1.24) - .5) * .8, band = fract((y + zig) * 1.7);
    float weave = smoothstep(.22, .26, band) * smoothstep(.80, .76, band);
    vec2 w = vec2(u * 16.0, (y + zig) * 1.7 * 6.0);
    weave *= .25 + 1.1 * smoothstep(.38, .62, noise(w));
    weave = mix(weave, .32, smoothstep(.02, .16, foot));
    s.color *= 1.0 + 1.0 * weave;
    s.gloss = .12 + .30 * weave;
    // The panels it is sewn from hang in shallow folds.
    s.color *= .80 + .40 * smoothstep(.0, .5, abs(fract(u / 1.01) - .5)) + .10 * (noise(vec2(u * 2.2, y * .25)) - .5);
    // The belt, about two thirds of the way up.
    float by = y - 8.55;
    if (by > -.12 && by < 1.12) {
        float row = door ? 0.0 : hj ? 1.0 : back ? 2.0 : 3.0;
        vec2 t = vec2(u / half_ * .5 + .5, (row + 1.0 - clamp(by, 0.0, 1.0)) / 8.0);
        float g = !mirrored && by > 0.0 && by < 1.0 ? textureLod(uCloth, t, log2(max(foot / (2.0 * half_) * 2048.0, 1.0))).r : 0.0;
        g = max(g, max(line(by + .04, .03, foot), line(by - 1.04, .03, foot)));
        s.color = mix(s.color, thread(.55 + .45 * noise(vec2(u * 60.0, y * 14.0))), g); s.gloss = mix(s.gloss, .9, g);
    }
    // Under the belt: a square and lamps on every side.
    float qy = y - 7.45, c = min(abs(abs(u) - half_ + 1.15), abs(u) + (door ? 9.0 : 0.0));
    float sq = star8(vec2(c, qy), .40), g = max(line(sq, .035, foot), max(line(sq + .13, .02, foot), cover(star8(vec2(c, qy), .13), foot)));
    if (door) {
        vec2 q = vec2(u + 2.98, y);                     // the middle of the door
        // The curtain hangs around the door; the door itself is gold.
        vec2 b = vec2(abs(q.x) - 1.72, abs(q.y - 5.15) - 3.05);
        float in_ = max(b.x, b.y);
        if (in_ < 0.0) {
            vec2 t = vec2(q.x / 3.44 + .5, 1.0 - (q.y - 2.1) / 6.1 * .5);
            g = mirrored ? 0.0 : textureLod(uCloth, t, log2(max(foot / 3.44 * 2048.0, 1.0))).r;
            g = max(g, max(line(in_ + .05, .035, foot), line(in_ + .42, .02, foot)));
            s.color = vec3(.014, .013, .012);
        }
        vec2 e = vec2(abs(q.x) - .95, abs(q.y - 3.55) - 1.55);
        float d = max(e.x, e.y);
        if (d < 0.0) {
            vec2 a = vec2(abs(abs(q.x) - .47), abs(fract((q.y - 2.0) / 1.03) - .5) * 1.03);
            float pan = max(a.x - .34, a.y - .40), relief = max(line(pan, .03, foot), line(star8(a, .2), .02, foot));
            s.color = vec3(.80, .54, .20) * (.62 + .5 * relief) * (.8 + .3 * noise(q * 6.0)); s.gloss = 1.0; s.mirror = .22;
            s.color *= 1.0 - .7 * line(q.x, .012, foot);
            g = 0.0;
        }
        else if (d < .16) { s.color = vec3(.86, .60, .24) * (.7 + .3 * smoothstep(.0, .08, abs(d - .08))); s.gloss = 1.0; g = 0.0; }
    }
    s.color = mix(s.color, thread(.5 + .5 * noise(vec2(u * 50.0, y * 50.0))), g); s.gloss = mix(s.gloss, .9, g);
    // The Yemeni corner is left bare to be touched.
    float yem = min(length(p.xz - vec2(-HALF.x, HALF.z)), 9.0);
    if (yem < .62 && y < 2.3) { s.color = mix(vec3(.30, .26, .22), vec3(.44, .39, .33), fbm(vec2(u, y) * 3.0)) * (1.0 - .5 * line(fract(y * 1.6) - .5, .02, foot * 1.6)); s.gloss = .3; }
    // And the cloth is cut away around the Black Stone.
    float bs = length(vec3(p.x - STONE.x, (p.y - STONE.y) * .8, p.z - STONE.z));
    if (bs < .60) { s.color = mix(vec3(.30, .26, .22), vec3(.42, .37, .32), noise(vec2(u, y) * 5.0)); s.gloss = .3; }
    return s;
}

// The galleries: three floors of arches in white stone.
Look arcade(vec3 p, vec3 rd, float foot) {
    Look s = Look(vec3(.70, .66, .58), 0.0, .1, vec3(0.0));
    vec2 q = p.xz - MID; float a = atan(q.y, q.x), u = a * RING, y = p.y;
    float w = 2.0 * PI * RING / 64.0;
    float f = y < 8.2 ? 0.0 : y < 14.8 ? 8.2 : 14.8, tall = f == 0.0 ? 8.2 : 6.6, v = y - f;
    float c = abs(fract(u / w + .5) - .5) * w, spring = tall * .52, r = w * .5 - .62;
    float o = v > spring ? length(vec2(c, v - spring)) - r : c - r;
    o = max(o, .0 - v);
    if (y > 20.2) { s.color *= .92; s.color = mix(s.color, vec3(.42, .38, .31), line(cell(u, 1.1) - .2, .10, foot) * step(20.6, y)); return s; }
    if (o < 0.0) {
        // Inside: a deep gallery, its columns and its lamps, slid along to seem further away.
        vec3 along = normalize(vec3(-q.y, 0.0, q.x)), in_ = normalize(vec3(q.x, 0.0, q.y));
        float deep = max(dot(rd, in_), .15), su = u + dot(rd, along) / deep * 7.0, sv = v + rd.y / deep * 7.0;
        float col = abs(fract(su / w) - .5) * w;
        vec3 far = vec3(.36, .33, .28) * (.55 + .45 * smoothstep(-1.0, 5.0, sv));
        far = mix(far, vec3(.56, .52, .45), cover(col - .45, foot * 1.3));
        float lamp = length(vec2(abs(fract(su / w + .5) - .5) * w, sv - spring - .6));
        s.color = far * .75; s.gloss = 0.0;
        s.glow = vec3(1.0, .80, .52) * uLamps * (.13 + .42 * exp(-lamp * 1.1) + 2.6 * cover(lamp - .22, foot * 1.3));
        s.color *= 1.0 - .55 * smoothstep(-1.1, 0.0, o);
        if (v < 1.05) { s.color = vec3(.55, .52, .46); s.glow *= .25; s.color *= .8 + .2 * step(.5, fract(u * 2.0)); }
        return s;
    }
    float k = floor(atan(c, v - spring) * 9.0 / PI);
    if (o < .5 && v > spring) s.color *= mod(k, 2.0) < .5 ? 1.0 : .82;
    s.color = mix(s.color, vec3(.45, .40, .32), max(line(o - .52, .05, foot), max(line(v - tall + .35, .09, foot), line(v - tall + .85, .05, foot))));
    vec2 st = vec2(cell(u, 1.0), v - tall + .60);
    s.color = mix(s.color, vec3(.50, .42, .28), cover(star8(st, .13), foot) * .7);
    return s;
}

Look material(int id, vec3 p, vec3 n, vec3 rd, float foot) {
    Look s = Look(vec3(.75), 0.0, .3, vec3(0.0));
    if (id == FLOOR) {
        // White slabs laid in rings around the House.
        vec2 q = p.xz; float r = length(q), ring = floor(r / 1.2), a = atan(q.y, q.x), n_ = max(floor(ring * 5.2), 8.0);
        float j = min(cell(r, 1.2), abs(fract(a / (2.0 * PI) * n_ + ring * .5) - .5) * 2.0 * PI * r / n_);
        s.color = marble(q * .8 + hash(vec2(ring, floor(a / (2.0 * PI) * n_ + ring * .5))) * 9.0, 0.0) * vec3(1.0, .985, .95) * .86;
        s.color *= .90 + .13 * hash(vec2(ring, floor(a / (2.0 * PI) * n_ + ring * .5)));
        s.color *= 1.0 - .45 * line(cell(r - .6, 1.2) , .012, foot) - .35 * line((.5 - abs(fract(a / (2.0 * PI) * n_ + ring * .5) - .5)) * 2.0 * PI * r / n_, .009, foot);
        float inner = hijr(q);
        if (abs(q.x) < HIJR_R && q.y < -HALF.z && q.y > HIJR_C - HIJR_R && inner > 0.0 && length(q - vec2(0.0, min(q.y, HIJR_C) == q.y ? HIJR_C : q.y)) < HIJR_R) {
            vec2 g = vec2(cell(q.x, 1.4), cell(q.y, 1.4)); s.color = mix(s.color, vec3(.24, .36, .28), cover(star8(g, .24), foot) * .8); s.color = mix(s.color, vec3(.48, .40, .28), line(star8(g, .42), .03, foot));
        }
        s.mirror = mix(.42, .8, uLamps); s.gloss = .9;
        if (uGuide > 0.0) {
            // A practice line from the corner of the Black Stone outwards.
            vec2 e = q - STONE.xz; float along = dot(e, vec2(.7071)), off = dot(e, vec2(.7071, -.7071));
            float g = line(off, .11, foot) * step(.4, along) * smoothstep(34.0, 20.0, along);
            s.color = mix(s.color, vec3(.05, .42, .20), g * uGuide * .85); s.glow = vec3(.05, .55, .22) * g * uGuide * (.25 + .35 * uLamps);
        }
    } else if (id == CLOTH) s = cloth(p, n, foot);
    else if (id == SKIRT) { s.color = marble(p.xz + p.y, .05) * vec3(.95, .93, .88); s.gloss = .6; s.mirror = .1; if (n.y < .5) s.color = mix(s.color, vec3(.70, .52, .22), line(cell(p.x + p.z, 1.1), .06, foot) * step(.2, p.y) * .8); }
    else if (id == HIJR) {
        s.color = marble(n.y > .5 ? p.xz * .9 : vec2(p.x + p.z, p.y) * .9, 0.0); s.gloss = .7; s.mirror = .14;
        if (n.y < .5 && !(p.z > HIJR_C + .5 && n.z > .7)) {
            float a = atan(p.x, -(p.z - HIJR_C)) * (HIJR_R + HIJR_W);
            s.color = mix(s.color, vec3(.40, .37, .31), max(line(p.y - .12, .03, foot), line(p.y - 1.18, .025, foot)));
            vec2 g = vec2(cell(a, .9), p.y - .65);
            s.color = mix(s.color, vec3(.46, .42, .35), line(max(abs(g.x) - .34, abs(g.y) - .38), .018, foot));
        } else if (n.y > .5) s.color = mix(s.color, vec3(.30, .42, .34), line(abs(hijr(p.xz)) - .22, .05, foot) * .7);
    } else if (id == POST) {
        vec2 q = p.xz - STATION; float a = atan(q.y, q.x) / PI * 4.0, k = abs(fract(a) - .5);
        s.color = vec3(.80, .55, .22); s.gloss = 1.0; s.mirror = .25;
        if (p.y > .75 && p.y < 2.0 && n.y < .5) {   // glass between gold bars; within, the stone in its light
            float bar = max(cover(.43 - k, foot * 1.8), max(line(p.y - .78, .04, foot), line(p.y - 1.96, .05, foot)));
            bar = max(bar, line(fract((k + p.y * 1.4) * 3.0) - .5, .05, foot * 4.0) * .5 * step(1.45, p.y));
            s.color = mix(vec3(.10, .075, .04), s.color, bar); s.mirror = mix(.30, .25, bar);
            s.glow = vec3(1.0, .66, .28) * (1.0 - bar) * (.18 + .5 * uLamps) * smoothstep(1.7, .8, p.y);
        } else if (p.y < .75) s.color = mix(vec3(.10, .16, .13), s.color, max(line(p.y - .7, .05, foot), cover(.46 - k, foot)));
    } else if (id == BLACK) {
        vec3 q = p - STONE; vec3 out_ = normalize(vec3(1, 0, 1));
        float d = length(q - out_ * dot(q, out_)) / .20;
        s.color = vec3(.62, .62, .64); s.gloss = 1.0; s.mirror = .35;
        if (dot(q, out_) > 0.0 && d < 1.0) { s.color = mix(vec3(.035, .022, .018), vec3(.10, .06, .045), noise(q.xy * 40.0)); s.gloss = .8; s.mirror = .05; }
    } else if (id == ARCADE) s = arcade(p, rd, foot);
    else if (id == TOWER) {
        float y = p.y; s.color = vec3(.74, .71, .64);
        vec2 q = p.xz - MID; float w = atan(q.y, q.x), g = min(cell(y, 6.0), 9.0);
        s.color *= 1.0 - .28 * line(g, .35, foot) - .25 * cover(abs(y - 33.8) - .5, foot) - .25 * cover(abs(y - 51.7) - .5, foot);
        float lamps = cover(abs(y - 32.0) - 1.2, foot) + cover(abs(y - 50.0) - 1.2, foot);
        s.glow = uLamps * (vec3(.42, .46, .42) * (.35 + .3 * smoothstep(20.0, 60.0, y)) + vec3(.35, .75, .45) * lamps * .5);
        if (y > 66.0) { s.color = vec3(.85, .6, .22); s.gloss = 1.0; }
    } else if (id == SPOUT) { s.color = vec3(.85, .58, .22); s.gloss = 1.0; s.mirror = .2; }
    else if (id == ROOFTOP) s.color = vec3(.62, .60, .56);
    return s;
}

vec3 shade(int id, vec3 p, vec3 n, vec3 rd, Look s) {
    float o = open_(p, n), sun = sunlight(p, n);
    vec3 up = mix(uSkyLow, uSkyTop, .55), e = uSunColor * sun;
    // The sunlit floor lights what stands on it.
    float bounce = max(-n.y, 0.0) * .5 + (1.0 - abs(n.y)) * .5;
    e += (up * (.55 + .45 * n.y) * .85 + uAmbient * .4 + uSunColor * max(uSun.y, 0.0) * .16 * bounce) * o;
    // At night the floodlights stand all around, high up.
    e += vec3(1.0, .97, .90) * uLamps * (.55 + .5 * max(n.y, 0.0) + .15 * bounce) * o * (id == ARCADE || id == TOWER ? .55 : 1.0);
    vec3 c = s.color * e;
    vec3 r = reflect(rd, n);
    c += uSunColor * step(.001, sun) * pow(max(dot(r, uSun), 0.0), mix(6.0, 220.0, s.gloss)) * s.gloss * (.10 + s.mirror) * (id == CLOTH && s.gloss < .6 ? .05 : 1.0) * mix(vec3(1.0), s.color * 1.6, step(.2, s.color.r - s.color.b));
    // Thread catches the light at a slant, also from the lamps.
    if (id == CLOTH) c += s.color * s.gloss * uLamps * (.5 + .9 * pow(clamp(1.0 - abs(dot(rd, n)), 0.0, 1.0), 2.0)) + vec3(.016) * s.gloss * (up + uLamps * .5) * pow(clamp(1.0 + dot(rd, n), 0.0, 1.0), 3.0);
    return c + s.glow;
}

float seen;   // how far the first thing is, for the people drawn on top

vec3 look(vec3 o, vec3 d) {
    vec3 n, c = vec3(0.0); int id;
    float t = trace(o, d, true, n, id); seen = t;
    if (id == SKY) return sky(d);
    vec3 p = o + d * t;
    float face = max(-dot(d, n), 0.0), foot = t * uPixel / sqrt(max(face, .03));
    Look s = material(id, p, n, d, foot);
    c = shade(id, p, n, d, s);
    float f = s.mirror * (id == FLOOR ? .10 + .90 * pow(1.0 - face, 4.0) : .5 + .5 * pow(1.0 - face, 3.0));
    if (f > .012) {
        vec3 m, r = reflect(d, n), q; int k;
        if (id == FLOOR) { r.xz += (vec2(noise(p.xz * 7.0), noise(p.zx * 7.0 + 5.0)) - .5) * .012; }
        float h = trace(p + n * .01, r, false, m, k);
        vec3 z = sky(r); mirrored = true;
        if (k != SKY) { q = p + r * h; z = shade(k, q, m, r, material(k, q, m, r, (t + h) * uPixel * 2.5)); }
        c = mix(c, z * (s.color.r - s.color.b > .2 ? s.color * 1.4 : vec3(1.0)), f);
    }
    // The air over the wide floor.
    return mix(c, mix(uSkyLow, vec3(dot(uSkyLow, vec3(.33))), .5) * .8 + uLamps * vec3(.05, .05, .055), 1.0 - exp(-t * .0022));
}

void main() {
    vec2 s = aim();
    vec3 d = normalize(uLook * vec3(s, 1.0));
    vec3 c = look(uEye, d);
    // Written for the pilgrims, who are drawn afterwards: the depth along the view.
    float z = min(seen, 400.0) * dot(d, uLook[2]);
    gl_FragDepth = clamp((1.0 / .2 - 1.0 / z) / (1.0 / .2 - 1.0 / 500.0), 0.0, 1.0);
    oColor = vec4(finish(c, s), 1.0);
}
