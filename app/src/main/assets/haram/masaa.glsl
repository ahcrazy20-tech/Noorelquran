// The mas'a: a long hall between the hill of Safa (z = 0) and the hill of Marwa (z = LONG).
// It is much shorter here than the real one. Seen from Safa, the Kaaba is to the left (+x).
uniform sampler2D uCloth;
const float LONG = 120.0, WIDE = 10.0, TALL = 8.6, STEP = 6.0;
const float GREEN_A = 34.0, GREEN_B = 58.0;     // the two green signs

const int SKY = 0, FLOOR = 1, WALL = 2, CEIL = 3, COLUMN = 4, ROCK = 5, RAIL = 6, END = 7;

// The hills: bare rock that rises towards both ends.
float hill(vec2 p) {
    float e = p.y < LONG * .5 ? -p.y : p.y - LONG;      // how far behind the foot of the hill
    float side = smoothstep(9.5, 5.5, abs(p.x));
    float h = smoothstep(-.5, 7.0, e) * 3.6 * (.35 + .65 * side) + max(e, 0.0) * .10;
    vec2 q = p * .55 + (p.y > 10.0 ? 40.0 : 0.0);
    float r = noise(q) * .9 + abs(noise(q * 2.3) - .5) * .9 + noise(q * 5.0) * .22;
    return (h * (.55 + .62 * r) + (r - .7) * .35) * smoothstep(-.6, 1.2, e) - .05 * step(e, -.6);
}
// One plain loop with one way out: nested loops with early returns came out torn on one driver.
float hitHill(vec3 o, vec3 d, float far) {
    // Only the hill the ray goes towards can be met, or the one it starts from.
    bool marwa = d.z > 0.0 ? o.z > 1.0 : o.z > LONG - 1.0;
    float z0 = marwa ? LONG - 1.0 : -11.0, z1 = marwa ? LONG + 11.0 : 1.0;
    float a = (z0 - o.z) / d.z, b = (z1 - o.z) / d.z, t = max(min(a, b), 0.0), e = min(max(a, b), far), found = -1.0;
    for (int i = 0; i < 64; i++) {
        if (found > 0.0 || t >= e) break;
        vec3 p = o + d * t; float h = p.y - hill(p.xz);
        if (h < .004 * t + .004 && p.y > .02) found = t;
        t += max(h * .42, .025);
        if (p.y > 6.5 && d.y > 0.0) t = e;
    }
    return found;
}

float trace(vec3 o, vec3 d, bool rock, out vec3 n, out int id) {
    float t = 1e5, h; vec3 m; n = vec3(0, 1, 0); id = SKY;
    if (d.y < 0.0) { t = -o.y / d.y; id = FLOOR; }
    h = (TALL - o.y) / d.y; if (h > 0.0 && h < t) { t = h; n = vec3(0, -1, 0); id = CEIL; }
    h = (sign(d.x) * WIDE - o.x) / d.x; if (h > 0.0 && h < t) { t = h; n = vec3(-sign(d.x), 0, 0); id = WALL; }
    h = ((d.z > 0.0 ? LONG + 10.5 : -10.5) - o.z) / d.z; if (h > 0.0 && h < t) { t = h; n = vec3(0, 0, -sign(d.z)); id = END; }
    // The rail between the two ways.
    h = hitBox(o, d, vec3(0, .5, LONG * .5), vec3(.16, .5, LONG * .5 - 6.0), m); if (h > 0.0 && h < t) { t = h; n = m; id = RAIL; }
    // Two rows of columns: step from one to the next along the ray.
    for (int s = -1; s <= 1; s += 2) {
        float x = float(s) * 8.6, a = (x - .5 - o.x) / d.x, b = (x + .5 - o.x) / d.x, t0 = max(min(a, b), 0.0), t1 = min(max(a, b), t);
        if (t0 >= t1) continue;
        float k0 = floor((o.z + d.z * t0) / STEP + .5), dir = sign(d.z);
        for (int i = 0; i < 9; i++) {
            float z = (k0 + dir * float(i)) * STEP;
            if ((z - o.z) * dir > (o.z + d.z * t1 - o.z) * dir + .6) break;
            if (z < 1.0 || z > LONG - 1.0) continue;
            h = hitPost(o, d, vec2(x, z), .42, 0.0, TALL, m);
            if (h > 0.0 && h < t) { t = h; n = m; id = COLUMN; break; }
        }
    }
    if (rock) { h = hitHill(o, d, t); if (h > 0.0 && h < t) { t = h; id = ROCK; vec3 p = o + d * h; vec2 e = vec2(.03, 0.0); n = normalize(vec3(hill(p.xz - e.xy) - hill(p.xz + e.xy), 2.0 * e.x, hill(p.xz - e.yx) - hill(p.xz + e.yx))); } }
    return t;
}

struct Look { vec3 color; float mirror; vec3 glow; };
float green(float z) { return smoothstep(GREEN_A - .2, GREEN_A + .2, z) * smoothstep(GREEN_B + .2, GREEN_B - .2, z); }

Look material(int id, vec3 p, vec3 n, float foot) {
    Look s = Look(vec3(.7), 0.0, vec3(0.0));
    float g = green(p.z);
    if (id == FLOOR) {
        vec2 q = vec2(cell(p.x, 1.2), cell(p.z, 1.2));
        s.color = marble(p.xz * .8 + hash(floor(p.xz / 1.2 + .5)) * 7.0, 0.0) * vec3(1.0, .97, .91) * (.86 + .12 * hash(floor(p.xz / 1.2 + .5)));
        s.color *= 1.0 - .4 * line(.6 - max(abs(q.x), abs(q.y)), .010, foot);
        float edge = min(abs(abs(p.x) - 7.6), abs(abs(p.x) - 1.0));
        s.color = mix(s.color, vec3(.20, .26, .22), line(edge, .12, foot));
        s.color = mix(s.color, vec3(.10, .45, .22), max(line(p.z - GREEN_A, .16, foot), line(p.z - GREEN_B, .16, foot)) * step(abs(p.x), 7.6));
        s.mirror = .8;
    } else if (id == CEIL) {
        vec2 q = vec2(cell(p.x, 2.0), cell(p.z, 2.0));
        s.color = vec3(.74, .70, .62);
        float st = star8(q, .52);
        s.color = mix(s.color, vec3(.52, .43, .28), max(line(st, .035, foot), line(1.0 - max(abs(q.x), abs(q.y)), .05, foot)));
        s.glow = vec3(1.0, .90, .74) * 1.5 * cover(star8(q, .30), foot);
        float strip = line(abs(p.x) - 4.4, .22, foot);
        s.glow = mix(s.glow, mix(vec3(1.0, .93, .80) * 1.8, vec3(.06, 1.25, .40) * 1.7, g), strip);
    } else if (id == WALL || id == END) {
        float u = id == WALL ? p.z : p.x, y = p.y, c = cell(u, STEP);
        s.color = vec3(.74, .70, .62) * (.95 + .08 * noise(vec2(u, y) * 1.3));
        float o = y > 4.4 ? length(vec2(c, y - 4.4)) - 2.2 : abs(c) - 2.2; o = max(o, .3 - y);
        if (o < 0.0) {
            vec2 k = vec2(cell(c, 1.1), cell(y - .3, 1.1));
            float lat = max(line(star8(k, .36), .035, foot), max(line(k.x, .02, foot), line(k.y, .02, foot)) * step(.36, max(abs(k.x), abs(k.y))));
            s.color = mix(vec3(.10, .13, .14), vec3(.50, .41, .26), lat);
            s.glow = mix(mix(uSkyLow, uSkyTop, .5) * .55 + vec3(.10, .085, .06), vec3(0.0), lat);
            if (id == END) { s.color = vec3(.62, .56, .46); s.glow = vec3(.0); }
        }
        s.color = mix(s.color, vec3(.52, .42, .26), max(line(o - .16, .05, foot), max(line(y - 7.4, .06, foot), line(y - 7.0, .03, foot))));
        s.glow += vec3(.05, 1.0, .34) * g * line(y - 7.2, .13, foot) * 2.0;
    } else if (id == COLUMN) {
        s.color = marble(vec2(atan(n.z, n.x) * 1.4, p.y * .7) + p.z, .0) * vec3(1.0, .97, .90);
        s.color = mix(s.color, vec3(.62, .48, .25), max(line(p.y - .5, .06, foot), max(line(p.y - 6.9, .10, foot), line(p.y - 7.6, .05, foot))));
        s.mirror = .10; s.glow = vec3(.04, 1.0, .32) * g * (line(p.y - 7.25, .16, foot) * 2.2);
    } else if (id == RAIL) { s.color = p.y > .9 ? vec3(.62, .48, .26) : marble(p.zy, .04); s.mirror = .08;
    } else if (id == ROCK) {
        float r = fbm(p.xz * 1.7 + p.y * 2.0);
        s.color = mix(vec3(.30, .22, .155), vec3(.50, .40, .30), r) * (.65 + .5 * noise(p.xz * 9.0));
    }
    return s;
}

vec3 shade(int id, vec3 p, vec3 n, vec3 rd, Look s) {
    float g = green(p.z), corner = 1.0;
    corner *= 1.0 - .35 * exp(-(WIDE - abs(p.x)) * 1.6) - .30 * exp(-min(p.y, 9.0) * 2.0) * step(.05, p.y);
    corner *= 1.0 - .35 * exp(-max(abs(abs(p.x) - 8.6) - .42, 0.0) * 1.5 - abs(cell(p.z, STEP)) * 1.2) * step(p.y, .1);
    vec3 warm = vec3(1.0, .93, .80), lamp = mix(warm, vec3(.30, 1.0, .52), g * .55);
    vec3 e = lamp * (.55 + .35 * n.y + .12 * abs(n.x)) * corner;
    if (n.y < -.5) e = lamp * .42;
    e += mix(uSkyLow, uSkyTop, .5) * .22 * smoothstep(3.0, 10.0, abs(p.x)) * corner;
    if (id == ROCK) e = warm * (.18 + .85 * max(dot(n, normalize(vec3(.3, .8, p.z < 50.0 ? .55 : -.55))), 0.0));
    return s.color * e + s.glow;
}

float seen;

vec3 look(vec3 o, vec3 d) {
    vec3 n; int id; float t = trace(o, d, true, n, id); seen = t;
    vec3 p = o + d * t; float face = max(-dot(d, n), 0.0), foot = t * uPixel / sqrt(max(face, .03));
    Look s = material(id, p, n, foot);
    vec3 c = shade(id, p, n, d, s);
    float f = s.mirror * (.10 + .90 * pow(1.0 - face, 4.0));
    if (f > .012) {
        vec3 m, r = reflect(d, n); int k; r.xz += (vec2(noise(p.xz * 7.0), noise(p.zx * 7.0 + 5.0)) - .5) * .012;
        float h = trace(p + n * .01, r, false, m, k); vec3 q = p + r * h;
        c = mix(c, shade(k, q, m, r, material(k, q, m, (t + h) * uPixel * 2.5)), f);
    }
    return mix(c, vec3(.42, .38, .32), 1.0 - exp(-t * .0035));
}

void main() {
    vec2 s = aim();
    vec3 d = normalize(uLook * vec3(s, 1.0));
    vec3 c = look(uEye, d);
    float z = min(seen, 400.0) * dot(d, uLook[2]);
    gl_FragDepth = clamp((5.0 - 1.0 / z) / (5.0 - .002), 0.0, 1.0);
    oColor = vec4(finish(c, s), 1.0);
}
