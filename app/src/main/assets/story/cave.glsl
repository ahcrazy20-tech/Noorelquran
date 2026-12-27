// Inside, looking at the way out. KIND 0 the cave (18:17), 1 the bottom of the well (12:10), 2 the prison (12:36), 3 a place of worship at night (3:37).
// uP: x where the beam falls (-1..1), y dust in it, z lamp, w stars or day seen through the opening are taken from the sky.
// The way out is along z; in the well z is up.
const float LONG = KIND == 1 ? 17.0 : KIND == 0 ? 15.0 : 8.0;
vec3 world(vec3 v) { return KIND == 1 ? vec3(v.x, v.z, -v.y) : v; }     // from here to the open air
vec3 inner(vec3 v) { return KIND == 1 ? vec3(v.x, -v.z, v.y) : v; }
float opening(vec2 p) {
    if (KIND == 0) { float a = atan(p.y, p.x); return length(p * vec2(.92, 1.0) - vec2(.2, .3)) - 2.5 - .55 * sin(a * 3.0 + 1.0) - .30 * sin(a * 7.0) - .16 * sin(a * 13.0 + 2.0); }
    if (KIND == 1) return length(p) - 1.75 - .05 * sin(atan(p.y, p.x) * 9.0);
    if (KIND == 2) { float w = max(abs(p.x - .5) - .85, abs(p.y - 2.0) - .62), bar = abs(fract((p.x - .5) / .42 + .5) - .5) * .42 - .045; return max(w, -bar); }
    vec2 q = p - vec2(0, 1.1); float arch = q.y > 0.0 ? length(q * vec2(1.0, .72)) - 1.15 : abs(q.x) - 1.15; return max(arch, -q.y - 1.7);
}
float room(vec3 p) {
    float d;
    if (KIND == 0) {
        float r = 4.3 + 1.2 * sin(p.z * .35) - 1.2 * smoothstep(9.0, 15.0, p.z);
        d = r - length(p.xy * vec2(.86, 1.0)); d = smin(d, p.y + 2.3, 1.6);
        d -= 1.9 * (fbm3(p * .55) - .42) + .55 * (abs(noise3(p * 1.5 + 4.0) - .5) - .2) + .10 * (noise3(p * 4.0) - .5) + .16 * noise(vec2(p.y * 2.4 + noise(p.xz), 1.0));
        d *= .62;
    } else if (KIND == 1) {
        float a = atan(p.y, p.x), row = floor(p.z / .52), st = fract(a / (2.0 * PI) * 15.0 + row * .37), ht = fract(p.z / .52);
        float joint = smoothstep(.0, .11, min(st, 1.0 - st)) * smoothstep(.0, .16, min(ht, 1.0 - ht));
        d = (1.95 - length(p.xy) - .13 * joint - .10 * noise3(p * 3.0) - .08 * hash(vec2(row, floor(a / (2.0 * PI) * 15.0 + row * .37)))) * .7;
    } else {
        vec3 b = KIND == 2 ? vec3(3.0, 3.1, LONG) : vec3(3.4, 4.2, LONG);
        vec3 q = b - abs(p - vec3(0, KIND == 2 ? .7 : 1.6, 0)); d = min(q.x, min(q.y, q.z + 1.0));
        if (KIND == 3) { float v = 3.4 - length(vec2(p.x, max(p.y - 2.2, 0.0))); d = min(d, v); float x = abs(p.x) - 2.7; d = min(d, length(vec2(x, abs(mod(p.z + 1.4, 2.8) - 1.4))) - .30); }
        d -= .05 * noise3(p * 3.4) + .03 * noise3(p * 9.0);
    }
    // The wall at the end, open in one place.
    float end = LONG - p.z - (KIND == 0 ? .8 * noise(p.xy * .9) : 0.0);
    if (KIND == 1) return d;
    return min(d, max(end, -opening(p.xy) * .6));
}
vec3 beam() { vec3 l = inner(lightDir()); if (KIND == 0) l = normalize(vec3(-.62 * uP.x, .40, 1.0)); else if (KIND == 1) l = normalize(vec3(.16 * uP.x + .05, -.06, 1.0)); else if (KIND == 2) l = normalize(vec3(-.42 * uP.x, .42, 1.0)); else l = normalize(vec3(-.25 * uP.x, .33, 1.0)); return l; }
float sees(vec3 p, vec3 l) { float t = (LONG - p.z) / l.z; vec2 q = p.xy + l.xy * t; return t < 0.0 ? 1.0 : smoothstep(.05 + .012 * t, -.05 - .012 * t, opening(q)); }
void main() {
    vec2 s = aim(); vec3 d = uLook * normalize(vec3(s, 1.0)), o = uEye;
    float t = .05, hit = 0.0;
    for (int i = 0; i < 100; i++) { vec3 p = o + d * t; float h = room(p); if (h < .0015 * t + .0008) { hit = 1.0; break; } t += h * .85; if (p.z > LONG + 1.2) break; }
    vec3 l = beam(), lc = lightColor() * (KIND == 1 ? 1.2 : 1.7), c, up = skyBase(vec3(0, .8, .6));
    vec3 lampAt = KIND == 3 ? vec3(0, 3.3, 5.2) : KIND == 2 ? vec3(-2.5, .8, 5.0) : vec3(0, 0, 3);
    vec3 fire = vec3(2.6, 1.25, .42) * uP.z * (.92 + .08 * noise(vec2(uTime * 5.0, 1.0)));
    if (hit < .5) { c = sky(normalize(world(d))) * (KIND == 1 ? 1.2 : .75); t = min(t, 40.0); }
    else {
        vec3 p = o + d * t; vec2 k = vec2(max(.006, t * .0015), 0);
        vec3 n = normalize(vec3(room(p + k.xyy), room(p + k.yxy), room(p + k.yyx)) - room(p));
        float rough = fbm3(p * 1.7); vec3 a = KIND == 0 ? mix(vec3(.30, .22, .155), vec3(.17, .125, .095), rough) : KIND == 1 ? mix(vec3(.20, .185, .16), vec3(.075, .08, .062), rough) : KIND == 2 ? mix(vec3(.30, .24, .18), vec3(.19, .15, .115), rough) : mix(vec3(.46, .38, .28), vec3(.31, .25, .185), rough);
        if (KIND >= 2) { float row = floor(p.y / .55), x = abs(n.x) > .5 ? p.z : p.x; vec2 b = vec2(fract(x / 1.25 + row * .5), fract(p.y / .55)); if (abs(n.y) < .6) a *= .62 + .38 * smoothstep(.0, .05, min(b.x, 1.0 - b.x)) * smoothstep(.0, .09, min(b.y, 1.0 - b.y)); }
        vec3 w = vec3(KIND == 2 ? .5 : 0.0, KIND == 2 ? 2.0 : .6, LONG) - p; float far = dot(w, w);
        float sky1 = max(dot(n, normalize(w)), 0.0) * (KIND == 0 ? 26.0 : KIND == 1 ? 9.0 : KIND == 2 ? 3.2 : 9.0) / (far + 4.0);
        float ao = clamp(room(p + n * .5) / .5, .2, 1.0);
        c = a * (lc * max(dot(n, l), 0.0) * sees(p + n * .02, l) * 1.6 + (up * 2.2 + lc * .22) * sky1 * ao + (up + lc * .10) * .035 * ao);
        vec3 v = lampAt - p; float r = dot(v, v); c += a * fire * max(dot(n, normalize(v)), 0.0) * 5.0 / (r + .4) * ao + a * fire * .05 * ao;
        // A bright place on the floor lights the rest.
        c += a * lc * .030 * uP.y * ao * max(.3, -n.z * .5 + .5);
        if (KIND == 1 && p.z < 1.2) c *= .5;
    }
    // Dust shows where the beam goes.
    float sum = 0.0, n0 = hash(gl_FragCoord.xy + fract(uTime) * 7.0), far = min(t, 26.0);
    for (int i = 0; i < 28; i++) { vec3 p = o + d * far * (float(i) + n0) / 28.0; if (p.z < LONG) sum += sees(p, l) * (.45 + 1.1 * noise3(p * .9 + vec3(uTime * .10, uTime * .05, 0))); }
    c += lc * uP.y * sum * far / 28.0 * .020 * (.5 + 1.6 * pow(max(dot(d, l), 0.0), 4.0));
    for (int i = 0; i < 2; i++) { float z = 2.2 + 2.2 * float(i); vec3 p = o + d * z; vec2 u = s * (7.0 + 5.0 * float(i)) + vec2(uTime * .06, -uTime * .035) + float(i) * 5.0, g = floor(u); float h = hash(g); if (z < t) c += step(.66, h) * smoothstep(.05, .0, length(fract(u) - .5 - (hash2(g) - .5) * .7)) * sees(p, l) * lc * uP.y * .22; }
    if (uP.z > .0) {
        vec3 v = lampAt - o; float along = dot(v, d), off = length(v - d * along);
        if (along < t) c += fire * (exp(-off * off * 260.0) * 4.0 + exp(-off * 3.2) * .30 + exp(-off * .9) * .06);
        if (KIND == 3) { float z = lampAt.z - o.z, x = z / d.z; vec3 p = o + d * x - lampAt; if (x > 0.0 && x < t) { c *= 1.0 - .8 * smoothstep(.014, .006, abs(p.x)) * step(.22, p.y); float glass = abs(length(p.xy * vec2(1.0, .8)) - .20); c += fire * .5 * smoothstep(.022, .0, glass); } }
    }
    oColor = vec4(lens(c * 1.25, s), 1.0);
}
