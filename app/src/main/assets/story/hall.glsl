// Halls of kings. KIND 0 the palace in Egypt, 1 the palace whose floor is clear glass over water (27:44).
// uP: x lamps, y daylight that falls between the columns, z emptiness and dust.
const float HIGH = 13.0;
vec2 cellOf(vec3 p) { return vec2(p.x < 0.0 ? -6.5 : 6.5, (floor(p.z / 8.0) + .5) * 8.0); }
float map(vec3 p, out float m) {
    m = 0.0; float d = min(HIGH - p.y, 13.0 - abs(p.x)); d = min(d, 104.0 - p.z);
    vec2 c = cellOf(p); vec2 q = p.xz - c; float r = length(q), a = atan(q.y, q.x);
    float base = 1.35, shaft = KIND == 0 ? 1.18 - .025 * p.y - .045 * abs(sin(a * 8.0)) : .72;
    float cap = smoothstep(9.2, 11.6, p.y); shaft += cap * cap * (KIND == 0 ? .95 + .10 * sin(a * 8.0) : .85);
    float col = min((r - shaft) * .7, max(r - base * (KIND == 0 ? 1.25 : .85), p.y - .7)); col = min(col, max(max(abs(q.x), abs(q.y)) - 1.75, 11.7 - p.y));
    if (col < d) { d = col; m = 1.0; }
    float beam = max(abs(abs(p.x) - 6.5) - 1.4, 12.1 - p.y); if (beam < d) { d = beam; m = 2.0; }
    if (KIND == 1) { float z = mod(p.z, 8.0) - 4.0; float arch = max(max(6.9 - length(vec2(abs(p.x), max(p.y - 6.6, 0.0) * 1.12)), abs(z) - .5), 7.0 - p.y); if (arch < d) { d = arch; m = 2.0; } }
    // Slits high up in the side walls.
    float w = max(max(abs(mod(p.z, 8.0) - 0.0 - 4.0 * step(4.0, 0.0)) - 1.1, abs(p.y - 8.6) - 1.8), 12.0 - abs(p.x));
    return max(d, -w);
}
float sun(vec3 p, vec3 l) {
    // Daylight that enters through the slits of the right wall.
    float t = (13.0 - p.x) / l.x; vec3 q = p + l * t; float z = abs(mod(q.z + 4.0, 8.0) - 4.0);
    return smoothstep(1.15, .85, z) * smoothstep(1.9, 1.6, abs(q.y - 8.6));
}
vec3 lit(vec3 p, vec3 n, vec3 d, float m, vec3 l) {
    float rough = fbm3(p * 1.1); vec3 a = mix(vec3(.56, .41, .25), vec3(.40, .28, .165), rough);
    if (KIND == 0) {
        float band = floor(p.y / 1.9), f = fract(p.y / 1.9);
        if (m > .5) { vec3 dye = mod(band, 3.0) < 1.0 ? vec3(.035, .13, .22) : mod(band, 3.0) < 2.0 ? vec3(.36, .10, .045) : vec3(.08, .20, .11); a = mix(a, dye, smoothstep(.80, .84, f) * .75); a *= .75 + .25 * smoothstep(.0, .03, abs(f - .82)); }
    } else {
        a = m > .5 ? mix(vec3(.62, .58, .50), vec3(.46, .42, .36), rough) : mix(vec3(.42, .33, .23), vec3(.30, .23, .16), rough);
        if (m > 1.5 || abs(p.y - 9.0) < .25) a = mix(a, vec3(.70, .46, .14), .7);
    }
    vec3 c = a * lightColor() * uP.y * sun(p + n * .03, l) * max(dot(n, l), 0.0) * 2.0;
    c += a * (skyBase(vec3(0, 1, 0)) * .30 + lightColor() * .045) * uP.y * (.6 + .4 * n.y);
    // Lamps between the columns, nearer ones only.
    float z0 = floor(p.z / 8.0 + .5) * 8.0;
    for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j += 2) { vec3 v = vec3(float(j) * 6.5, 4.6, z0 + 8.0 * float(i)) - p; float r = dot(v, v); c += a * uP.x * vec3(2.5, 1.15, .38) * (max(dot(n, normalize(v)), 0.0) + .06) * 3.6 / (r + 1.0); }
    return c;
}
vec3 look(vec3 o, vec3 d, vec3 l, int steps, out float t) {
    float m; t = .05; bool hit = false; for (int i = 0; i < 90; i++) { if (i >= steps) break; float h = map(o + d * t, m); if (h < .0015 * t + .001) { hit = true; break; } t += h * .92; if (t > 120.0) break; }
    vec3 p = o + d * t, c; vec2 k = vec2(.004 + .0015 * t, 0); float q;
    if (abs(p.x) > 13.2) c = sky(d) * (uP.y + .1) * 1.5;
    else { vec3 n = normalize(vec3(map(p + k.xyy, q), map(p + k.yxy, q), map(p + k.yyx, q)) - map(p, q)); c = lit(p, n, d, m, l); c *= clamp(map(p + n * .7, q) / .7, .3, 1.0); }
    // Flames of the lamps.
    if (uP.x > 0.0) for (int j = -1; j <= 1; j += 2) for (int i = 0; i < 7; i++) { vec3 v = vec3(float(j) * 6.5, 4.6, 8.0 * (floor(o.z / 8.0) + float(i) + 1.0)) - o; v.x -= float(j) * 1.5; float a = dot(v, d), off = length((v - d * a) * vec3(1.0, .55, 1.0)); if (a > 0.0 && a < t + 1.6) c += uP.x * vec3(2.8, 1.25, .36) * (exp(-off * off * 130.0) * 2.2 + exp(-off * 2.4) * .13) * (.9 + .1 * noise(vec2(uTime * 6.0, float(i * 3 + j)))); }
    return c;
}
void main() {
    vec2 s = aim(); vec3 d = uLook * normalize(vec3(s, 1.0)), o = uEye; o.z = uEye.z;
    vec3 l = normalize(vec3(.80, .42, .30)), c; float t, u = -o.y / d.y;
    c = look(o, d, l, 90, t);
    if (d.y < 0.0 && u < t) {
        vec3 p = o + d * u; float z = 1.0 / (1.0 + u * .06); vec3 n = vec3(0, 1, 0);
        if (KIND == 1) n = normalize(vec3((noise(p.xz * 1.6 + uTime * .4) - .5) * .05 * z, 1.0, (noise(p.xz * 1.6 - uTime * .45 + 5.0) - .5) * .05 * z));
        vec3 r = reflect(d, n); float t2, f = .05 + .95 * pow(1.0 - max(-d.y, 0.0), 5.0); vec3 seen = look(p + vec3(0, .02, 0), r, l, 46, t2);
        if (KIND == 0) {
            vec2 g = fract(p.xz / 2.6), w = min(g, 1.0 - g); float joint = smoothstep(.0, .02, min(w.x, w.y)), v = fbm(p.xz * 1.3 + 3.0 * fbm(p.xz * .5));
            float br = noise(p.xz * 3.0); vec3 a = mix(vec3(.30, .23, .15), vec3(.19, .14, .095), v) * (.65 + .35 * joint);
            vec3 x = lit(p, n, d, 0.0, l) * a * 2.6; c = mix(x, seen, clamp(f * .8 + .10 * br, 0.0, .8));
        } else {
            // Water moves under the glass.
            vec3 e = refract(d, n, .75); float k = 1.5 / max(-e.y, .1); vec2 b = p.xz + e.xz * k; float net = 0.0; vec2 q = b * .8;
            for (int i = 0; i < 3; i++) { q = TURN * q * 1.4 + uTime * .13; vec2 g = abs(fract(q + .35 * sin(q.yx * 1.9 + uTime * .5)) - .5); net += smoothstep(.16, .0, min(g.x, g.y)); }
            float peb = noise(b * 2.6); vec3 bed = mix(vec3(.010, .12, .15), vec3(.03, .25, .26), peb) * (uP.y * .55 + .35 * uP.x + .1) + net * net * vec3(.10, .34, .34) * (.30 * uP.y + .15 * uP.x);
            vec2 g = fract(p.xz / 3.25), w = min(g, 1.0 - g); float gold = smoothstep(.022, .010, min(w.x, w.y));
            c = mix(bed, seen, clamp(f + .10, 0.0, .85)); c = mix(c, vec3(.60, .40, .13) * (.25 + uP.y * .5 + uP.x * .5), gold * .8);
        }
        t = u;
    }
    float sum = 0.0, n0 = hash(gl_FragCoord.xy + fract(uTime)), far = min(t, 46.0);
    for (int i = 0; i < 20; i++) { vec3 p = o + d * far * (float(i) + n0) / 20.0; sum += sun(p, l) * step(abs(p.x), 13.0) * (.5 + noise3(p * .5 + uTime * .06)); }
    c += lightColor() * uP.y * sum * far / 20.0 * (.0045 + .012 * uP.z);
    c = mix(c, vec3(.16, .12, .085) * (uP.y * .7 + uP.x * .5), 1.0 - exp(-t * (.004 + .014 * uP.z)));
    oColor = vec4(lens(c * 1.35, s), 1.0);
}
