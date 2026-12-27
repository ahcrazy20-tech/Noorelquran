// Fire at night. KIND 0 the great fire that became cool and safe (21:69), 1 the fire in the trench (85:5), 2 the forge (34:10).
// uP: x heat (1) to coolness and safety (0), y green that grows where it was, z sparks.
float flame(vec2 u, float seed) {
    // One tongue of fire: x across, y up, both in heights of the flame.
    float y = max(u.y, 0.0); vec2 q = vec2(u.x * 2.6 + seed * 7.0, y * 1.7 - uTime * 1.55);
    float warp = fbm(q + .8 * fbm(q * 1.7 + vec2(0, -uTime * .7))) - .45;
    float x = u.x + warp * (.10 + .75 * y), wide = .40 * pow(max(1.0 - y * .84, 0.0), .75) * (.7 + .5 * smoothstep(.0, .2, y));
    float body = smoothstep(wide, wide * .12 - .02, abs(x)), holes = fbm(vec2(u.x * 5.0 + seed, y * 3.4 - uTime * 2.6));
    return clamp(body * (1.25 - y * .75) - smoothstep(.32, .95, holes) * (.25 + y * .85), 0.0, 1.0) * smoothstep(-.03, .05, u.y);
}
vec3 burn(float f) { return vec3(3.4, 1.05, .20) * pow(f, 1.5) + vec3(2.4, 1.9, .9) * pow(f, 5.0) * 1.6 + vec3(.5, .04, .0) * f; }
float land(vec2 p) { return .9 * fbm(p * .10) + .12 * noise(p * 1.1) - .5; }
void main() {
    vec2 s = aim(); vec3 d = uLook * normalize(vec3(s, 1.0)), o = uEye; float heat = uP.x, cool = 1.0 - heat;
    vec3 c = sky(d); float t = 600.0;
    float flick = .88 + .12 * noise(vec2(uTime * 6.0, 2.0)); vec3 warm = vec3(3.0, 1.05, .26) * flick * heat, calm = vec3(1.25, 1.05, .70) * cool * (KIND == 0 ? 1.0 : .2);
    vec3 at = vec3(0, 3.0, KIND == 1 ? 24.0 : KIND == 2 ? 9.0 : 30.0);
    if (d.y < .06) {
        float r = 1.0; bool hit = false; for (int i = 0; i < 60; i++) { vec3 p = o + d * r; float h = p.y - land(p.xz); if (h < .003 * r) { hit = true; break; } r += h * .7 + .01; if (r > 400.0) break; }
        if (hit) {
            vec3 p = o + d * r; t = r; vec2 e = vec2(.03 + r * .002, 0); vec3 n = normalize(vec3(land(p.xz - e.xy) - land(p.xz + e.xy), 2.0 * e.x, land(p.xz - e.yx) - land(p.xz + e.yx)));
            float g1 = noise(p.xz * 5.0), g2 = noise(p.xz * 16.0); n = normalize(n + .5 * vec3(g1 - .5, 0, g2 - .5) * smoothstep(50.0, 5.0, r));
            float from = length(p.xz - at.xz); vec3 a = mix(vec3(.24, .17, .11), vec3(.13, .10, .075), fbm(p.xz * .8)) * (.7 + .6 * g2);
            a = mix(a, vec3(.020, .017, .016), smoothstep(16.0, 7.0, from) * heat);
            // Grass and small flowers spread out from the middle.
            float grown = smoothstep(uP.y * 46.0, uP.y * 46.0 - 9.0, from + 6.0 * g1) * step(.01, uP.y);
            vec3 grass = mix(vec3(.030, .085, .018), vec3(.10, .20, .040), noise(p.xz * vec2(13.0, 7.0))); a = mix(a, grass, grown);
            vec2 fl = fract(p.xz * 1.7) - .5 - (hash2(floor(p.xz * 1.7)) - .5) * .5; float bloom = step(.68, hash(floor(p.xz * 1.7) + 4.0)) * smoothstep(.11, .06, length(fl)) * grown * smoothstep(45.0, 10.0, r); a = mix(a, vec3(.85, .78, .62), bloom);
            vec3 v = at - p; float k = max(dot(n, normalize(v)), 0.0); float q = KIND == 1 ? abs(v.z) * abs(v.z) + 9.0 : dot(v, v);
            c = a * ((warm * (KIND == 2 ? 16.0 : 150.0) + calm * 120.0) * (k + .12) / (q + 16.0) + skyBase(vec3(0, 1, 0)) * 1.8 + lightColor() * max(dot(n, lightDir()), 0.0) + .004);
            c += heat * smoothstep(KIND == 2 ? 2.6 : 9.0, KIND == 2 ? 1.0 : 4.0, KIND == 1 ? abs(p.z - at.z) * 1.6 : from) * smoothstep(.45, .8, g1 * .6 + .5 * noise(p.xz * 2.0 + uTime * .2)) * vec3(2.2, .45, .05);
            c = air(c, d, r, .004);
        }
    }
    // Tongues of fire, from the back to the front.
    int many = KIND == 1 ? 22 : KIND == 2 ? 5 : 15;
    for (int i = 0; i < 22; i++) {
        if (i >= many) break;
        float h = hash(vec2(float(i), 3.0)), b = hash(vec2(float(i), 8.0)), k = float(i) / float(many);
        vec3 q; float tall;
        if (KIND == 1) { q = vec3((b - .5) * 58.0, 0, 27.0 - 6.0 * k); tall = 5.0 + 6.0 * h; }
        else if (KIND == 2) { q = vec3((b - .5) * 2.2, .2, 9.6 - 1.2 * k); tall = 2.4 + 2.2 * h; }
        else { q = vec3((b - .5) * 15.0 * (1.0 - .35 * k), 0, 33.0 - 10.0 * k); tall = (27.0 - 2.4 * abs(q.x)) * (.65 + .5 * h) * (1.0 - .35 * k); }
        q.y = land(q.xz) - .1; float z = (q.z - o.z) / d.z; if (z < 0.0 || z > t + 2.0) continue;
        vec3 p = o + d * z - q; float f = flame(p.xy / (tall * (.35 + .65 * heat)), h * 9.0);
        c = c * (1.0 - .55 * f * heat) + burn(f) * heat * .62;
    }
    vec3 v = at + vec3(0, 3.0, 0) - o; float along = dot(v, d), off = length(v - d * along);
    c += warm * exp(-off * (KIND == 2 ? .5 : .11)) * .16;
    // The heat goes, and a soft light stays.
    if (KIND == 0) c += calm * (exp(-off * .16) * .60 + exp(-off * .55) * .9) * smoothstep(0.0, .5, cool);
    for (int i = 0; i < 4; i++) {
        float z = 3.0 + 2.0 * float(i); vec2 u = s * z + vec2(.35 * sin(uTime * .8 + float(i)) + uTime * .10, -uTime * mix(.22, 1.0, heat) * (1.0 + .2 * float(i))) + float(i) * 11.0, g = floor(u); float h = hash(g);
        float m = length(fract(u) - .5 - (hash2(g) - .5) * .6), near = exp(-off * (KIND == 2 ? .30 : .13)) * smoothstep(-.6, .1, d.y + .3);
        c += step(.50, h) * (.6 + .4 * sin(uTime * 5.0 + h * 50.0)) * near * uP.z * (heat * vec3(3.2, 1.0, .18) + calm * 1.6) * (smoothstep(.045, .0, m) + .10 * exp(-m * 11.0));
    }
    oColor = vec4(lens(c, s), 1.0);
}
