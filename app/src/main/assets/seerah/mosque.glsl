// The Prophet's Mosque as it was first built: walls of mud brick, trunks of palm for columns, palm
// branches for a roof (al-Bukhari 446). x east, y up, z south, in metres; the qibla is to the south.
// Sizes and places are approximate. No one is drawn in it.
const vec2 HALF = vec2(17.0, 15.0);   // inside the walls
const float WALL = .65, TOP = 3.3, ROOF = 2.85;
const float SHADE = 5.2, SUFFA = -10.4;  // where the two roofs begin
const vec2 STEP = vec2(3.4, 3.1);

float gapNoise(vec2 p) { return fbm(vec2(p.x * 1.1, p.y * 9.0)) * .6 + noise(vec2(p.x * 7.0, p.y * 2.0)) * .4; }
// How open the branches are at a place of the roof: 1 lets the sky through.
float gap(vec2 p, float foot) { return smoothstep(.66, .72, gapNoise(p)) * (1.0 - smoothstep(.03, .25, foot)); }
bool roofed(vec2 p) { return abs(p.x) < HALF.x + WALL && ((p.y > SHADE - .5 && p.y < HALF.y + WALL) || (p.y < SUFFA + .4 && p.y > -HALF.y - WALL)); }

// The trunks, found by walking from cell to cell.
float trunks(vec3 o, vec3 d, float most, int tries, out vec3 n) {
    vec2 q = vec2(o.x / STEP.x + .5, (o.z - 6.0) / STEP.y + .5), g = d.xz / STEP, i = floor(q), s = sign(g);
    vec2 dt = abs(1.0 / g), t = (i + max(s, 0.0) - q) / g;
    float walked = 0.0; vec3 m;
    for (int k = 0; k < tries; k++) {
        vec2 c = vec2(i.x * STEP.x, i.y * STEP.y + 6.0);
        bool row = (i.y >= 0.0 && i.y <= 2.0) || i.y == -6.0;
        if (row && abs(i.x) <= 4.0) {
            if (i.y == -6.0) c.y = SUFFA + .2;
            float r = .19 + .015 * sin(i.x * 5.0 + i.y);
            float h = hitPost(o, d, c, r, 0.0, ROOF, m);
            if (h > 0.0 && h < most) { n = m; return h; }
        }
        if (t.x < t.y) { walked = t.x; t.x += dt.x; i.x += s.x; } else { walked = t.y; t.y += dt.y; i.y += s.y; }
        if (walked > most) break;
    }
    return -1.0;
}

const int BOXES = 17;
void box(int i, out vec3 c, out vec3 b, out float kind) {
    float hy = TOP * .5, w = WALL * .5; kind = 1.0;
    // The four walls, open at a door in the east, the west and the north.
    if (i == 0) { c = vec3(0, hy, HALF.y + w); b = vec3(HALF.x + WALL, hy, w); }
    else if (i == 1) { c = vec3(-9.1, hy, -HALF.y - w); b = vec3(8.0 + w, hy, w); }
    else if (i == 2) { c = vec3(9.1, hy, -HALF.y - w); b = vec3(8.0 + w, hy, w); }
    else if (i == 3) { c = vec3(-HALF.x - w, hy, 7.0); b = vec3(w, hy, 8.0); }
    else if (i == 4) { c = vec3(-HALF.x - w, hy, -8.9); b = vec3(w, hy, 6.1); }
    else if (i == 5) { c = vec3(HALF.x + w, hy, 7.0); b = vec3(w, hy, 8.0); }
    else if (i == 6) { c = vec3(HALF.x + w, hy, -8.9); b = vec3(w, hy, 6.1); }
    // Lintels of the doors.
    else if (i == 7) { c = vec3(0, 2.75, -HALF.y - w); b = vec3(1.2, .55, w - .02); }
    else if (i == 8) { c = vec3(-HALF.x - w, 2.75, -1.9); b = vec3(w - .02, .55, 1.0); }
    else if (i == 9) { c = vec3(HALF.x + w, 2.75, -1.9); b = vec3(w - .02, .55, 1.0); }
    // The rooms beside the east wall.
    else if (i == 10) { c = vec3(20.4, 1.45, 9.5); b = vec3(2.6, 1.45, 2.6); }
    else if (i == 11) { c = vec3(20.4, 1.40, 3.9); b = vec3(2.6, 1.40, 2.6); }
    // The minbar: three steps of tamarisk wood.
    else if (i == 12) { c = vec3(-5.0, .19, 13.05); b = vec3(.48, .19, .95); kind = 2.0; }
    else if (i == 13) { c = vec3(-5.0, .57, 13.37); b = vec3(.48, .19, .63); kind = 2.0; }
    else if (i == 14) { c = vec3(-5.0, .95, 13.70); b = vec3(.48, .19, .30); kind = 2.0; }
    // The stones on both sides of the north door.
    else if (i == 15) { c = vec3(-1.25, 1.1, -HALF.y - w); b = vec3(.22, 1.1, w + .05); kind = 3.0; }
    else { c = vec3(1.25, 1.1, -HALF.y - w); b = vec3(.22, 1.1, w + .05); kind = 3.0; }
}
const vec3 TRUNK = vec3(-3.55, 1.95, 12.7);  // the trunk that he leaned on before the minbar was made

float sunAt(vec3 p, float foot) {
    float s = 1.0; vec3 c, b, n; float k;
    for (int i = 0; i < BOXES; i++) { box(i, c, b, k); s = min(s, pastBox(p, uSun, c, b, .02)); if (s <= 0.0) return 0.0; }
    float t = (ROOF - p.y) / uSun.y;
    if (t > 0.0) { vec2 q = p.xz + uSun.xz * t; if (roofed(q)) s *= gap(q, foot) * .8; }
    if (s > 0.0) { if (trunks(p, uSun, 7.0, 5, n) > 0.0 || hitPost(p, uSun, TRUNK.xz, .2, 0.0, TRUNK.y, n) > 0.0) s = 0.0; }
    return s;
}

// A palm far off, drawn on a plane that faces the eye.
float palm(vec3 o, vec3 d, vec2 c, float tall, out vec3 col) {
    vec2 f = normalize(c - o.xz); float t = dot(c - o.xz, f) / dot(d.xz, f);
    if (t < 0.0) return -1.0;
    vec3 p = o + d * t; float x = dot(p.xz - c, vec2(-f.y, f.x)), y = p.y;
    float sway = .10 * sin(uTime * .6 + c.x) * y / tall; x -= sway;
    float bend = .25 * sin(c.x * 3.0) * pow(y / tall, 2.0);
    if (y > 0.0 && y < tall && abs(x - bend) < .17 + .04 * step(.5, fract(y * 3.0))) { col = vec3(.21, .16, .11) * (.7 + .5 * fract(y * 3.0)); return t; }
    vec2 q = vec2(x - .25 * sin(c.x * 3.0), y - tall);
    float a = atan(q.x, q.y), r = length(q);
    for (int i = 0; i < 13; i++) {
        float w = (float(i) - 6.0) * .37 + .1 * sin(float(i) * 9.0 + c.y);
        // Each branch rises, then falls under its own weight.
        float along = clamp(q.x * sin(w) + q.y * cos(w) + .16 * r * r * .35, 0.0, 2.9);
        vec2 z = vec2(sin(w), cos(w)) * along - vec2(0.0, .14 * along * along);
        vec2 e = q - z; float wide = .30 * sin(clamp(along / 2.9, 0.0, 1.0) * 3.0) + .03;
        float leaf = abs(e.x * cos(w) - e.y * sin(w)) + abs(dot(e, vec2(sin(w), cos(w)))) * .4;
        if (leaf < wide * (.55 + .45 * step(.35, fract(along * 9.0 + leaf * 4.0)))) { col = mix(vec3(.07, .12, .04), vec3(.20, .27, .09), along / 2.9); return t; }
    }
    return -1.0;
}

vec3 brick(vec2 p, float foot, out float bump) {
    vec2 g = p / vec2(.42, .20); g.x += .5 * mod(floor(g.y), 2.0); vec2 f = abs(fract(g) - .5) * vec2(.42, .20), id = floor(g);
    float seam = smoothstep(.0, .022 + foot, min(.21 - f.x, .10 - f.y)); seam = mix(seam, .8, smoothstep(.03, .15, foot));
    float mud = fbm(p * 2.3), straw = noise(p * vec2(60.0, 140.0));
    bump = seam;
    // Smeared with mud, which has fallen off in places.
    float bare = smoothstep(.42, .62, fbm(p * .8 + 5.0));
    vec3 c = mix(vec3(.50, .37, .25), vec3(.63, .49, .34), mud) * (.92 + .16 * straw * (1.0 - smoothstep(.004, .03, foot)));
    return c * mix(1.0, (.62 + .38 * seam) * (.86 + .28 * hash(id)), bare);
}

void main() {
    vec2 s = aim(); vec3 d = normalize(uLook * vec3(s, 1.0)), o = uEye;
    d = mix(d, vec3(1e-5), vec3(lessThan(abs(d), vec3(1e-5))));
    float t = 1e5; vec3 n = vec3(0, 1, 0), m, c, b; float k, kind = 0.0;
    if (d.y < 0.0) t = -o.y / d.y; else kind = -1.0;
    for (int i = 0; i < BOXES; i++) { box(i, c, b, k); float h = hitBox(o, d, c, b, m); if (h > 0.0 && h < t) { t = h; n = m; kind = k; } }
    float h = trunks(o, d, t, 16, m); if (h > 0.0 && h < t) { t = h; n = m; kind = 4.0; }
    h = hitPost(o, d, TRUNK.xz, .2, 0.0, TRUNK.y, m); if (h > 0.0 && h < t) { t = h; n = m; kind = 4.0; }
    // The roofs, from below and from above.
    h = (ROOF - o.y) / d.y;
    if (h > 0.0 && h < t) { vec3 p = o + d * h; float foot = h * uPixel / max(abs(d.y), .05); if (roofed(p.xz) && gap(p.xz, foot) < .5) { t = h; n = vec3(0, -sign(d.y), 0); kind = 5.0; } }
    // The ragged edge of the branches.
    for (int i = 0; i < 2; i++) {
        float z = i == 0 ? SHADE - .5 : SUFFA + .4; h = (z - o.z) / d.z;
        if (h > 0.0 && h < t) { vec3 p = o + d * h; float hang = .10 + .28 * noise(vec2(p.x * 9.0, 1.0)) * noise(vec2(p.x * 1.3, 4.0)); if (abs(p.x) < HALF.x && p.y < ROOF + .22 + .1 * noise(vec2(p.x * 5.0, 2.0)) && p.y > ROOF - hang) { t = h; n = vec3(0, 0, -sign(d.z)); kind = 6.0; } }
    }
    vec3 col, leaf = vec3(0);
    if (t > 60.0 || kind < 0.0) {
        for (int i = 0; i < 9; i++) {
            float a = float(i) * .73 + .3; vec2 at = vec2(sin(a), cos(a)) * (27.0 + 9.0 * hash(vec2(i, 2.0)));
            h = palm(o, d, at, 6.0 + 3.0 * hash(vec2(i, 7.0)), leaf); if (h > 0.0 && h < t) { t = h; kind = 7.0; break; }
        }
    }
    if (kind < 0.0) col = sky(d);
    else {
        vec3 p = o + d * t; float foot = t * uPixel, bump = 1.0; vec3 a;
        if (kind == 0.0) {
            float g = fbm(p.xz * 1.3), f = noise(p.xz * 26.0) * (1.0 - smoothstep(.01, .06, foot * 2.0));
            a = mix(vec3(.50, .39, .27), vec3(.64, .52, .37), g) * (.88 + .2 * f);
        } else if (kind == 1.0) a = brick(abs(n.x) > .5 ? p.zy : abs(n.z) > .5 ? p.xy : p.xz, foot, bump);
        else if (kind == 2.0) { vec2 q = abs(n.x) > .5 ? p.zy : p.xy + p.zz; a = mix(vec3(.30, .19, .11), vec3(.44, .29, .17), fbm(q * vec2(2.0, 22.0))); }
        else if (kind == 3.0) a = mix(vec3(.34, .31, .29), vec3(.52, .48, .44), fbm(p.zy * 3.0 + p.x));
        else if (kind == 4.0) {
            // The stumps of the cut branches go round the trunk.
            float w = atan(n.x, n.z) / PI * 5.0, y = p.y * 7.5 + w * .5; vec2 f = vec2(fract(w + .5 * floor(y)), fract(y));
            float scale = smoothstep(.0, .25, f.y) * (1.0 - .35 * abs(f.x - .5)); scale = mix(scale, .7, smoothstep(.02, .12, foot));
            a = mix(vec3(.17, .12, .08), vec3(.40, .30, .20), scale) * (.85 + .3 * noise(vec2(w * 3.0, p.y * 40.0)));
            n = normalize(n + vec3(0, .5 * (scale - .5), 0));
        } else if (kind == 5.0) {
            float stem = smoothstep(.10, .0, cell(p.z + .05 * sin(p.x), .62)); float fine = noise(vec2(p.x * 5.0, p.z * 40.0)) * (1.0 - smoothstep(.01, .05, foot));
            a = mix(vec3(.25, .21, .11), vec3(.46, .39, .21), gapNoise(p.xz) + .3 * fine - .2);
            a = mix(a, vec3(.24, .17, .10), smoothstep(.16, .12, cell(p.x, 3.4)) * step(n.y, 0.0)); a *= 1.0 - .4 * stem;
        } else if (kind == 6.0) a = mix(vec3(.22, .19, .09), vec3(.44, .38, .19), noise(vec2(p.x * 40.0, p.y * 4.0)));
        else a = leaf;
        float sun = 0.0;
        if (kind == 7.0) sun = .5; else if (dot(n, uSun) > 0.0) sun = dot(n, uSun) * sunAt(p + n * .004, foot);
        bool under = roofed(p.xz) && p.y < ROOF + .01 && abs(p.x) < HALF.x + .01 && abs(p.z) < HALF.y + .01;
        // Under the branches the light comes from the open court, and weakens on the way in.
        float open = 1.0;
        if (under) { float in_ = p.z > 0.0 ? p.z - SHADE : SUFFA - p.z; open = .30 + .60 / (1.0 + max(in_, 0.0) * .22); }
        float low = clamp(p.y / 1.2, 0.0, 1.0); if (kind == 1.0 || kind == 4.0) open *= .72 + .28 * low;
        if (kind == 0.0) { vec2 e = HALF - abs(p.xz); float near = min(e.x, e.y); if (near > 0.0) open *= .6 + .4 * smoothstep(0.0, 1.2, near); }
        vec3 back = uSunColor * vec3(.70, .50, .32) * .20 * (kind == 5.0 ? 1.0 : .5 - .5 * n.y);
        col = a * (uSunColor * sun + uAmbient * (.6 + .4 * n.y) * open + back * open);
        col = mix(col, uSkyLow, 1.0 - exp(-max(t - 25.0, 0.0) * .006));
        // Dust in the beams that come through the roof.
        if (under || roofed(o.xz)) {
            float dust = 0.0;
            for (int i = 0; i < 6; i++) { vec3 q = o + d * min(t, 14.0) * (float(i) + hash(gl_FragCoord.xy + float(i))) / 6.0; if (roofed(q.xz) && q.y < ROOF) { vec2 r = q.xz + uSun.xz * (ROOF - q.y) / uSun.y; if (roofed(r)) dust += gap(r, .0); } }
            col += uSunColor * dust * .006;
        }
    }
    oColor = vec4(finish(col, s), 1.0);
}
