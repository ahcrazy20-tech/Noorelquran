// The sea. KIND 0 open sea or river, 1 with the ark, 2 the sea that parted for Musa.
// uP: x height of the waves, y how far the sea has parted, z ripeness of the dry path (torch light of dawn), w speed.
float swell(vec2 p, int n) {
    float f = .16, a = uP.x, c = 4.0 - min(uP.x, 1.6), h = 0.0; vec2 u = p * vec2(.75, 1.0);
    for (int i = 0; i < 5; i++) {
        if (i >= n) break;
        vec2 q = (u + uTime * uP.w * .55) * f, r = (u - uTime * uP.w * .55) * f;
        vec2 w = q + noise(q) * 2.0 - 1.0, v = r + noise(r) * 2.0 - 1.0;
        w = 1.0 - abs(sin(w)); v = 1.0 - abs(sin(v));
        h += a * (pow(1.0 - pow(w.x * w.y, .65), c) + pow(1.0 - pow(v.x * v.y, .65), c));
        u = mat2(1.6, 1.2, -1.2, 1.6) * u; f *= 1.05; a *= .24; c = mix(c, 1.0, .2);
    }
    return h;
}
const float BED = -11.0;
float path(float z) { return 3.2 * sin(z * .017) * smoothstep(0.0, 60.0, z); }
float gap() { return 13.0 * uP.y; }
float opened(float z) { return gap() * smoothstep(-.02, .32, uP.y * 1.35 - z / 900.0); }
float bed(vec2 p) { return BED + 1.1 * fbm(p * .16) + .16 * fbm(p * 1.3) - .5; }
vec3 arkAt(vec3 p) {
    vec3 o = vec3(3.0, 0.0, 104.0);
    float a = swell(o.xz + vec2(0, 14), 2), b = swell(o.xz - vec2(0, 14), 2), s = swell(o.xz + vec2(7, 0), 2) - swell(o.xz - vec2(7, 0), 2);
    vec3 q = p - o - vec3(0, (a + b) * .5 + 1.0, 0);
    float pitch = clamp((a - b) / 28.0, -.22, .22), roll = clamp(s / 14.0, -.16, .16) + .03 * sin(uTime * .5);
    float y = .92; q.xz = mat2(cos(y), sin(y), -sin(y), cos(y)) * q.xz;
    q.yz = mat2(cos(pitch), sin(pitch), -sin(pitch), cos(pitch)) * q.yz;
    q.xy = mat2(cos(roll), sin(roll), -sin(roll), cos(roll)) * q.xy;
    return q;
}
float water(vec3 p, int n) {
    float d = p.y - swell(p.xz, n);
    if (KIND == 2 && uP.y > .001) {
        float x = abs(p.x - path(p.z)), g = opened(p.z);
        // The water stands on both sides like great mountains (26:63).
        float rise = 7.5 * uP.y * exp(-max(x - g, 0.0) * .085) * step(.01, g);
        float rough = .9 * fbm(vec2(p.z * .16, p.y * .10 - uTime * .32)) + .22 * noise(vec2(p.z * 1.3, p.y * .55 - uTime * 1.8));
        d = max(d - rise, (g + rough * 1.5 + .09 * (p.y - BED) - x) * .8);
    }
    return d;
}
float map(vec3 p, int n) {
    float d = water(p, n);
    if (KIND == 2) d = min(d, p.y - bed(p.xz));
    return d;
}
void main() {
    vec2 s = aim(); vec3 d = uLook * normalize(vec3(s, 1.0)), o = uEye;
    if (KIND == 2) o.x += path(o.z); else o.y += swell(o.xz, 2) * .8;
    float t = .3, hit = 0.0, far = 900.0; bool boat = false;
    for (int i = 0; i < 110; i++) {
        vec3 p = o + d * t; float h = map(p, 3);
        if (KIND == 1 && t < 170.0) { float a = ark(arkAt(p)); boat = a < h; h = min(h, a); }
        if (h < .0016 * t) { hit = 1.0; break; }
        t += h * (KIND == 2 ? .72 : .78);
        if (t > far || (p.y > 24.0 && d.y > 0.0)) break;
    }
    vec3 c, L = lightDir(), lc = lightColor();
    if (hit < .5) c = sky(d);
    else {
        vec3 p = o + d * t; float e = max(.012, t * .0016);
        if (boat) {
            vec2 k = vec2(.05, 0); vec3 q = arkAt(p);
            vec3 n = normalize(vec3(ark(arkAt(p + k.xyy)), ark(arkAt(p + k.yxy)), ark(arkAt(p + k.yyx))) - ark(q));
            float lamp; vec3 w = arkWood(q, lamp);
            float wet = smoothstep(2.0, -2.0, q.y);
            c = w * (lc * max(dot(n, L), 0.0) + skyBase(n) * 1.1 + .02) * (1.0 - .5 * wet);
            c += lc * pow(max(dot(reflect(d, n), L), 0.0), 24.0) * .05;
            c += lamp * vec3(2.6, 1.25, .38) * (.85 + .15 * noise(vec2(uTime * 4.0, floor(q.z))));
        } else {
            bool ground = KIND == 2 && p.y - bed(p.xz) < water(p, 3);
            vec2 k = vec2(e, 0);
            if (ground) {
                vec3 n = normalize(vec3(bed(p.xz - k.xy) - bed(p.xz + k.xy), 2.0 * e, bed(p.xz - k.yx) - bed(p.xz + k.yx)));
                float g = opened(p.z), x = abs(p.x - path(p.z));
                // A dry path (20:77), damp only at the feet of the walls.
                vec3 sand = mix(vec3(.30, .225, .145), vec3(.19, .14, .09), fbm(p.xz * .9));
                float pebble = smoothstep(.72, .80, noise(p.xz * 3.1)); sand = mix(sand, vec3(.13, .12, .11), pebble * .6);
                float damp = smoothstep(g * .62, g, x); sand *= 1.0 - .55 * damp;
                float open = clamp(dot(vec2(L.y, .2), vec2(1.1, .6)), .15, 1.0);
                c = sand * (lc * max(dot(n, L), 0.0) * open + skyBase(vec3(0, 1, 0)) * 2.4 + .03);
                c += damp * skyBase(normalize(vec3(d.x, .4, d.z))) * .14;
            } else {
                int m = t < 60.0 ? 5 : 4;
                float h = water(p, m);
                vec3 n = normalize(vec3(water(p + k.xyy, m), water(p + k.yxy, m), water(p + k.yyx, m)) - h);
                float f = .02 + .98 * pow(clamp(1.0 - max(dot(n, -d), 0.0), 0.0, 1.0), 5.0); f = min(f, .62);
                vec3 r = reflect(d, n); r.y = abs(r.y);
                float wall = KIND == 2 ? smoothstep(.75, .35, n.y) : 0.0;
                vec3 deep = mix(vec3(.004, .020, .032), vec3(.010, .075, .095), dayness() + .35 * dusk()) * (1.0 - .6 * uAir.y);
                vec3 thin = vec3(.020, .20, .20) * (dot(lc, vec3(.30)) + .05);
                float crest = clamp((p.y - swell(p.xz, 1) * .2) / (uP.x * 2.4 + .3), 0.0, 1.0);
                c = deep * (.7 + 1.3 * skyBase(vec3(0, 1, 0)).b * 3.0) + thin * crest * crest * .16 * (1.0 - wall);
                c = mix(c, sky(r), f);
                c += lc * pow(max(dot(r, L), 0.0), 220.0) * 5.0 * (1.0 - uAir.y) + lc * pow(max(dot(r, L), 0.0), 28.0) * .10;
                float foam = smoothstep(.62, .95, fbm(p.xz * .55 + uTime * .25) + .34 * crest * smoothstep(.7, 2.2, uP.x)) * smoothstep(.75, 2.0, uP.x);
                if (wall > 0.0) {
                    // Light comes through the standing water, and it runs down in threads.
                    float run = fbm(vec2(p.z * .8, p.y * .16 + uTime * .9)), fine = noise(vec2(p.z * 5.0, p.y * .5 + uTime * 3.0));
                    float up = clamp((p.y - BED) / 19.0, 0.0, 1.0);
                    vec3 through = mix(vec3(.002, .022, .034), vec3(.030, .26, .28), up * up) * (dot(lc, vec3(.36)) + .10);
                    c = mix(c, through * (.55 + run) + sky(r) * f * .5 + smoothstep(.56, .86, run * .75 + fine * .3) * (.05 + .30 * up) * (lc * .28 + skyBase(vec3(0, 1, 0)) * 1.3), wall);
                    foam = max(foam, smoothstep(6.0, 8.5, p.y - 2.0 * run) * .7 + smoothstep(BED + 2.4, BED + .5, p.y) * .75 * fine);
                }
                c = mix(c, (lc * .32 + skyBase(vec3(0, 1, 0)) * 1.4 + .015), clamp(foam, 0.0, 1.0) * .75);
            }
        }
        c = air(c, d, t, .0032);
        // Spray hangs between the walls.
        if (KIND == 2) c += uP.y * lc * .035 * (1.0 - exp(-t * .012)) * (.5 + .5 * pow(max(dot(d, L), 0.0), 3.0));
    }
    c += rainAt(gl_FragCoord.xy / uScreen.y) * smoothstep(.55, 1.0, uAir.y) * (.03 + .25 * uAir.w) * vec3(.8, .9, 1.0);
    oColor = vec4(lens(c, s), 1.0);
}
