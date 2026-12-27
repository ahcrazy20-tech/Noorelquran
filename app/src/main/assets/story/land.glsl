// The dry land. What each KIND draws, and how it reads uP:
// 0 dunes            x wind-blown sand
// 1 mountains        x a light on the slope of the mountain (20:10), y low clouds in the valleys
// 2 a barren valley  x the walls of the House rising (2:127), y water that came out
// 3 a town of mud    x ruin, y lamps
// 4 the river of Egypt with its monuments   x height of the water
// 5 palms and water  x the water, y how green
// 6 the barrier between two mountains (18:96)   x its height, y glow of the iron
// 7 the ark at rest on a mountain (11:44)       y low clouds
// 8 fields           x green (1) to burnt (0), y ripeness
// 9 houses cut in the rock (7:74)   x how it has cracked
float ridge(vec2 p, int n) {
    float a = .5, s = 0.0, w = 1.0;
    for (int i = 0; i < 6; i++) { if (i >= n) break; float r = 1.0 - abs(noise(p) * 2.0 - 1.0); r *= r; s += r * a * w; w = clamp(r * 1.7, 0.0, 1.0); a *= .5; p = TURN * p * 2.07 + 3.1; }
    return s;
}
float duneAt(vec2 p) {
    // Crests across the view: a long back towards the wind, a steep face away from it.
    float h = 0.0, a = 15.0, f = .0105; vec2 q = p + vec2(14.0, 34.0);
    for (int i = 0; i < 3; i++) {
        vec2 w = q * f; float k = fract(w.y + .9 * noise(w * 1.3 + 4.0) + .35 * w.x), s = k < .70 ? k / .70 : (1.0 - k) / .30;
        s = s * s * (3.0 - 2.0 * s); h += a * s * (.25 + noise(w * .8 + 11.0)); a *= .36; f *= 2.3; q = TURN * q;
    }
    return h * smoothstep(-10.0, 90.0, p.y + 12.0 * noise(p * .05)) + 1.6 * noise(p * .05);
}
float ground(vec2 p, int n) {
    if (KIND == 0) return duneAt(p);
    if (KIND == 1) { float far = smoothstep(6.0, 210.0, length(p)); return 128.0 * ridge(p * .0062 + vec2(2.3, .4), n) * far + 105.0 * exp(-dot(p - vec2(20, 270), p - vec2(20, 270)) / 5200.0) * (.55 + ridge(p * .013, n)) - 8.0; }
    if (KIND == 7) return 70.0 * ridge(p * .0070 + vec2(5.2, 1.1), n) * smoothstep(10.0, 150.0, length(p - vec2(0, 150))) - 6.0 + 30.0 * exp(-dot(p - vec2(0, 150), p - vec2(0, 150)) / 2600.0);
    if (KIND == 2) return 62.0 * ridge(p * .0088 + 1.7, n) * smoothstep(34.0, 170.0, length(p - vec2(0, 42)) + 6.0 * noise(p * .05)) + .35 * noise(p * .5);
    if (KIND == 3) return 2.4 * noise(p * .03) + 46.0 * ridge(p * .006 + 3.0, n) * smoothstep(150.0, 330.0, p.y);
    if (KIND == 4) return 3.0 * smoothstep(-10.0, 34.0, p.y - 78.0 - 16.0 * noise(vec2(p.x * .02, 2.0))) + 4.0 * noise(p * .03) * smoothstep(80.0, 200.0, p.y) - 1.4;
    if (KIND == 5) return 1.6 * noise(p * .06) + .10 * noise(p * .6) - 1.55 * exp(-dot(p - vec2(-1, 17), (p - vec2(-1, 17)) * vec2(.8, 1.1)) / 90.0) * 1.8 + 34.0 * ridge(p * .007 + 6.0, n) * smoothstep(120.0, 300.0, p.y);
    if (KIND == 6) { float g = abs(p.x) - 17.0 - 5.0 * noise(vec2(p.y * .06, 1.0)); return 1.2 * noise(p * .09) + 105.0 * smoothstep(0.0, 74.0, g) * (.45 + ridge(p * .012 + 2.0, n)); }
    if (KIND == 9) return 1.0 * noise(p * .12) + 1.6 * smoothstep(30.0, 50.0, p.y);
    return 3.2 * noise(p * .022) + 34.0 * ridge(p * .006 + 8.0, n) * smoothstep(140.0, 330.0, p.y);
}

// ---- what stands on the ground; m names the stuff it is made of
float palm(vec3 p, float h, float seed) {
    float bend = .55 * sin(seed * 6.0) * sq(p.y / h) + .12 * sin(uTime * .7 + seed * 5.0) * sq(p.y / h);
    p.x -= bend * 1.4;
    float ring = .035 * sin(p.y * 13.0);
    float trunk = max(length(p.xz) - mix(.30, .17, clamp(p.y / h, 0.0, 1.0)) - ring, max(p.y - h, -p.y));
    vec3 q = p - vec3(0, h, 0); float r = length(q.xz);
    if (r > 4.4 || abs(q.y) > 3.6) return min(trunk, max(length(q) - 3.2, .5));
    float d = trunk;
    for (int k = 0; k < 2; k++) {
        float n = 9.0 - float(k) * 2.0, a = atan(q.z, q.x) + seed * 3.0 + float(k) * .4, c = (fract(a / (2.0 * PI) * n + .5) - .5) * 2.0 * PI / n;
        float side = abs(r * sin(c)), len = 3.4 - .7 * float(k);
        float arc = (.95 + .85 * float(k)) * r * (1.0 - r / (2.0 + .5 * float(k))) * .62 + .10 * sin(uTime * 1.3 + floor(a * n) + seed);
        float leaf = .42 * sin(clamp(r / len, 0.0, 1.0) * PI) + .02;
        float cut = .5 + .5 * smoothstep(.10, .45, abs(fract(r * 5.5 - side * 3.0) - .5));
        d = min(d, max(max(abs(q.y - arc + side * .55) - .035, side - leaf * cut), r - len) * .55);
    }
    return min(d, length((q + vec3(.0, .35, .0)) * vec3(1.0, 1.2, 1.0)) - .34);
}
vec2 palmsAt(vec2 g) { return (hash2(g + 2.0) - .5) * 5.0; }
float palms(vec3 p, float cell, float keep) {
    vec2 g = floor(p.xz / cell); vec2 c = (g + .5) * cell + palmsAt(g);
    if (hash(g + 5.0) > keep || length(c - vec2(0, 14)) < 10.5 || abs(c.x) < 2.6) return cell * .35;
    float h = 6.2 + 3.4 * hash(g);
    return min(palm(vec3(p.x - c.x, p.y - ground(c, 2), p.z - c.y), h, hash(g + 7.0)), cell * .45);
}
float town(vec3 p, float ruin, out float m) {
    const float C = 13.0; vec2 g = floor(p.xz / C), q = (fract(p.xz / C) - .5) * C; m = 2.0;
    float h = hash(g), street = step(.16, hash(g + 4.0));
    if (p.z < 26.0 || street < .5) return 4.0;
    float tall = (3.2 + 6.4 * h * h) * mix(1.0, .22 + .5 * hash(g + 9.0), ruin), base = ground((g + .5) * C, 2);
    vec3 o = vec3(q.x - (hash(g + 1.0) - .5) * 2.0, p.y - base, q.y - (hash(g + 2.0) - .5) * 2.0);
    float bite = ruin * 2.6 * fbm(o.xz * .5 + g);
    float d = box(o - vec3(0, tall * .5 - bite * .5, 0), vec3(4.3, tall * .5, 4.0));
    d = max(d, -box(o - vec3(0, tall + .1 - bite, 0), vec3(3.9, .6, 3.6)));
    vec3 u = o - vec3(1.6 - 3.0 * h, tall + 1.2, .8); if (h > .4 && ruin < .4) d = min(d, box(u, vec3(1.8, 1.3, 1.7)));
    return d;
}
float house(vec3 p) {
    // Only courses of stone going up; the finished building is not shown.
    float h = 9.0 * uP.x; if (h < .05) return 60.0;
    vec3 q = p - vec3(0, 0, 44); q.xz = mat2(.82, .57, -.57, .82) * q.xz;
    float ragged = .45 * hash(vec2(floor(atan(q.z, q.x) * 9.0), 2.0)) * (1.0 - uP.x);
    float d = max(box(q - vec3(0, h * .5, 0), vec3(5.4, h * .5 - ragged, 6.2)), -box(q - vec3(0, h * .5 + .4, 0), vec3(4.4, h * .5 + 1.0, 5.2)));
    return max(d, .02 - box(q - vec3(5.0, h * .5 + 1.5, -2.6), vec3(1.4, h * .5 + .5, .9)));
}
float tomb(vec3 p) {
    // Pyramids far behind the river.
    float d = 200.0;
    for (int i = 0; i < 3; i++) {
        vec3 c = i == 0 ? vec3(-46, 0, 330) : i == 1 ? vec3(62, 0, 430) : vec3(150, 0, 520); float s = i == 0 ? 78.0 : i == 1 ? 86.0 : 60.0;
        vec3 q = abs(p - c); d = min(d, (max(q.x, q.z) + (p.y) * 1.02 - s) * .68);
    }
    return d;
}
float barrier(vec3 p) {
    float h = 62.0 * uP.x; if (h < .3) return 60.0;
    vec2 g = vec2(floor(p.x / 3.4 + .5 * mod(floor(p.y / 2.2), 2.0)), floor(p.y / 2.2));
    float top = h - 3.0 * hash(vec2(g.x, 4.0)) * step(uP.x, .97);
    return max(max(abs(p.z - 118.0) - 6.0 - .22 * hash(g), p.y - top), abs(p.x) - 80.0) * .9;
}
float cliff(vec3 p) {
    // A red cliff, layered by wind, with tall doorways cut into it.
    if (p.z < 34.0) return 40.0 - p.z;
    float lay = .7 * noise(vec2(p.y * .9 + 2.0 * noise(p.xz * .05), 2.0)) + 5.0 * fbm(vec2(p.x * .07, p.y * .05)) + 1.1 * fbm(p.xy * .5);
    float face = 47.0 + 9.0 * noise(vec2(p.x * .045, 4.0)) + lay + .10 * p.y, top = 40.0 + 34.0 * noise(vec2(p.x * .030, 7.0)) + 5.0 * noise(p.xz * .2);
    float d = max(face - p.z, p.y - top) * .62;
    float C = 19.0, g = floor(p.x / C + .5), x = abs(p.x - g * C), h = 13.0 + 8.0 * hash(vec2(g, 3.0)), front = 47.0 + 9.0 * noise(vec2(g * C * .045, 4.0)) + 3.2;
    float recess = max(max(x - 5.4, p.y - h), p.z - front - 3.4), gate = max(max(x - 1.9, p.y - h * .5), p.z - front - 14.0);
    float cols = abs(x - 3.3) - .55; recess = max(recess, -max(cols, p.y - h * .82));
    float wide = max(max(x - 2.3, abs(p.y - h * .48 - .4) - .35), p.z - front - 4.2); // the lintel
    return max(d, -min(min(recess, gate), wide));
}
float things(vec3 p, out float m) {
    m = 1.0;
    if (KIND == 2) { m = 4.0; return house(p); }
    if (KIND == 3) return town(p, uP.x, m);
    if (KIND == 4) { m = 3.0; float a = tomb(p), b = p.z > 82.0 && p.z < 170.0 && p.y < 16.0 ? palms(p, 12.0, .55) : 6.0; if (b < a) m = 5.0; return min(a, b); }
    if (KIND == 5) { m = 5.0; return p.z < 75.0 && p.y < 16.0 ? palms(p, 9.0, .30 + .45 * uP.y) : 7.0; }
    if (KIND == 6) { m = 6.0; return barrier(p); }
    if (KIND == 8) { m = 5.0; return uP.x > .25 && p.y < 17.0 && p.z < 170.0 && abs(p.x) > 9.0 ? palms(p, 13.0, .62 * uP.x) : 9.0; }
    if (KIND == 9) { m = 9.0; return cliff(p); }
    if (KIND == 7) {
        m = 7.0; vec3 q = p - vec3(0, ground(vec2(0, 150), 3) + 3.2, 150); if (length(q) > 40.0) return length(q) - 34.0;
        q.xz = mat2(.60, .80, -.80, .60) * q.xz; q.yz = mat2(.996, .087, -.087, .996) * q.yz; return ark(q);
    }
    return 1e4;
}
float map(vec3 p, int n, out float m) {
    float g = p.y - ground(p.xz, n);
    float t = things(p, m); if (g < t) { m = 0.0; return g; } return t;
}
float shade(vec3 p, vec3 L) {
    float s = 1.0, t = .5, m;
    for (int i = 0; i < 22; i++) { float h = map(p + L * t, 3, m); s = min(s, 9.0 * h / t); t += clamp(h, .35, 14.0); if (s < .02 || t > 160.0) break; }
    return clamp(s, 0.0, 1.0);
}
float waterLevel() { return KIND == 4 ? -.55 + 1.2 * uP.x : KIND == 5 ? -1.6 + 1.55 * uP.x : KIND == 2 ? -2.0 + 2.27 * uP.y : -1e3; }
void main() {
    vec2 s = aim(); vec3 d = uLook * normalize(vec3(s, 1.0)), o = uEye;
    o.y += max(ground(o.xz, 2), waterLevel() + .6);
    float t = .4, m = 0.0, hit = 1.0, far = KIND == 1 || KIND == 7 || KIND == 4 ? 900.0 : 520.0, top = KIND == 1 ? 125.0 : 100.0;
    for (int i = 0; i < 130; i++) {
        vec3 p = o + d * t; float h = map(p, KIND == 0 ? 1 : 4, m);
        if (h < .0014 * t) break;
        if (i == 129 && h > .008 * t) hit = 0.0;
        t += h * (m > .5 ? .85 : KIND == 0 ? .62 : .55);
        if (t > far || (p.y > top && d.y > 0.0)) { hit = 0.0; break; }
    }
    vec3 L = lightDir(), lc = lightColor(), c = sky(d), up = skyBase(vec3(0, 1, 0)); up = mix(vec3(dot(up, vec3(.33))), up, .55);
    vec3 lamp = KIND == 1 ? vec3(34, ground(vec2(34, 214), 4) + 5.0, 212) : vec3(0);
    if (hit > .5) {
        vec3 p = o + d * t; float e = max(.02, t * .0016), q; vec2 k = vec2(e, 0); vec3 n, a;
        float glow = 0.0, shine = 0.0; vec3 light = vec3(0);
        if (m < .5) n = normalize(vec3(ground(p.xz - k.xy, 6) - ground(p.xz + k.xy, 6), 2.0 * e, ground(p.xz - k.yx, 6) - ground(p.xz + k.yx, 6)));
        else n = normalize(vec3(map(p + k.xyy, 4, q), map(p + k.yxy, 4, q), map(p + k.yyx, 4, q)) - map(p, 4, q));
        float rough = fbm(p.xz * .7 + p.y * .4);
        if (m < .5) {
            vec3 sand = mix(vec3(.70, .42, .19), vec3(.54, .30, .13), rough), rock = mix(vec3(.30, .20, .14), vec3(.16, .115, .09), rough);
            float layer = .82 + .30 * noise(vec2(p.y * 1.1 + 2.0 * noise(p.xz * .04), 3.0)); rock *= layer;
            if (KIND == 0) {
                a = sand; float near = smoothstep(75.0, 8.0, t);
                // Ripples across the wind.
                float r = p.z * 5.2 + 3.2 * noise(p.xz * .22) + 1.1 * noise(p.xz * 1.1);
                n = normalize(n + near * vec3(.07 * cos(r) * .4, 0, .20 * cos(r)));
            } else a = mix(rock, sand * .72, smoothstep(.72, .92, n.y));
            if (KIND == 1 || KIND == 7) a = mix(a, rock * 1.15, .6);
            if (KIND == 5) a = mix(a, vec3(.075, .13, .035) * (.6 + .8 * rough), uP.y * smoothstep(34.0, 10.0, length(p.xz - vec2(-1, 17))) * smoothstep(.3, .6, rough + .2) * .9);
            if (KIND == 4) a = mix(a, vec3(.07, .13, .035) * (.6 + .8 * rough), smoothstep(150.0, 90.0, p.z) * .9);
            if (KIND == 8 && p.z < 230.0) {
                float row = .62 + .38 * smoothstep(-.35, .45, sin(p.x * 2.4 + .5 * noise(p.xz * .2))), blade = noise(p.xz * vec2(9.0, 3.0));
                vec3 green = mix(vec3(.060, .135, .022), vec3(.15, .24, .045), blade), gold = mix(vec3(.42, .28, .08), vec3(.60, .43, .14), blade), burnt = mix(vec3(.020, .017, .015), vec3(.065, .052, .044), blade);
                a = mix(burnt, mix(green, gold, uP.y), uP.x) * row; float sway = noise(p.xz * .11 + vec2(uTime * .8, 0)); a *= .75 + .55 * sway * uP.x;
                glow = (1.0 - uP.x) * smoothstep(.70, .80, noise(p.xz * 1.7)) * smoothstep(.5, .9, noise(p.xz * .22 + uTime * .1)) * .5;
            }
            if (KIND != 0) { float near = smoothstep(60.0, 4.0, t), g1 = noise(p.xz * 5.0), g2 = noise(p.xz * 17.0); a *= 1.0 + near * (.55 * g1 + .55 * g2 - .55); n = normalize(n + near * .32 * vec3(noise(p.xz * 6.0 + 3.0) - .5, 0, noise(p.xz * 6.0 + 9.0) - .5)); }
        } else if (m < 2.5) {
            a = mix(vec3(.46, .31, .19), vec3(.33, .215, .13), rough) * (.86 + .22 * noise(vec2(p.x + p.z, p.y) * 3.0));
            vec2 g = floor(p.xz / 13.0), w = vec2(abs(fract((p.x + p.z) / 3.1) - .5) * 3.1, p.y - ground((g + .5) * 13.0, 2) - 2.1);
            float open = step(abs(n.y), .4) * smoothstep(.42, .36, max(w.x, abs(w.y) * .72)) * step(.35, hash(floor(vec2((p.x + p.z) / 3.1, 1.0)) + g));
            a *= 1.0 - .85 * open; light += open * uP.y * step(.4, hash(g + floor((p.x + p.z) / 3.1))) * vec3(2.4, 1.1, .32);
        } else if (m < 3.5) a = vec3(.52, .38, .23) * (.80 + .25 * step(.12, fract(p.y * .42)) * hash(floor(vec2((p.x + p.z) * .2, p.y * .42))));
        else if (m < 4.5) {
            float row = floor(p.y / .62); vec2 b = vec2(fract((p.x * .82 - p.z * .57 + p.x * .57) / 1.5 + row * .37), fract(p.y / .62));
            float joint = smoothstep(.0, .06, min(b.x, 1.0 - b.x)) * smoothstep(.0, .12, min(b.y, 1.0 - b.y));
            a = mix(vec3(.23, .18, .13), vec3(.44, .36, .27), .35 * hash(vec2(row, floor((p.x + p.z) / 1.5))) + .65 * rough) * (.45 + .55 * joint);
        } else if (m < 5.5) {
            float crown = smoothstep(4.6, 6.0, p.y - ground(p.xz, 1)); a = mix(vec3(.20, .135, .08), vec3(.075, .125, .030), crown);
            light += crown * a * lc * pow(max(dot(d, L), 0.0), 2.0) * .35;
        } else if (m < 6.5) {
            float r = floor(p.y / 2.2); vec2 b = vec2(fract(p.x / 3.4 + .5 * mod(r, 2.0)), fract(p.y / 2.2)); float joint = smoothstep(.0, .05, min(b.x, 1.0 - b.x)) * smoothstep(.0, .07, min(b.y, 1.0 - b.y));
            float id = hash(vec2(floor(p.x / 3.4 + .5 * mod(r, 2.0)), r)); a = mix(vec3(.075, .070, .068), vec3(.21, .125, .075), .5 * id + .4 * rough); shine = .5;
            // Blocks of iron, hot, with molten copper poured over them (18:96).
            float heat = uP.y * (.35 + .65 * id) * (.7 + .5 * fbm(vec2(p.x * .3, p.y * .3 + uTime * .3)));
            light += vec3(3.4, .80, .12) * (heat * heat * .55 + uP.y * (1.0 - joint) * .45); a *= .35 + .65 * joint;
        } else if (m > 8.0) {
            a = mix(vec3(.50, .245, .14), vec3(.30, .14, .085), fbm(vec2(p.x * .06, p.y * .8 + 2.0 * noise(p.xz * .08)))) * (.8 + .4 * rough);
            float crack = abs(noise(p.xy * vec2(.35, .22)) - .5) + abs(noise(p.xy * vec2(1.3, .9) + 5.0) - .5) * .25; a *= 1.0 - uP.x * .9 * smoothstep(.05, .015, crack);
        } else { vec3 u = p - vec3(0, ground(vec2(0, 150), 3) + 3.2, 150); u.xz = mat2(.60, .80, -.80, .60) * u.xz; u.yz = mat2(.996, .087, -.087, .996) * u.yz; float l; a = arkWood(u, l) * 1.25; light += l * night() * vec3(2.4, 1.1, .3); }
        float nl = max(dot(n, L), 0.0), sh = nl > .0 ? shade(p + n * e * 3.0, L) : 0.0;
        float amb = .5 + .5 * n.y, ao = clamp(map(p + n * 1.2, 3, q) / 1.2, .25, 1.0);
        c = a * (lc * nl * sh + (up * 1.15 + skyBase(vec3(n.x, .12, n.z)) * .30) * amb * ao + lc * .05 * max(dot(n, normalize(vec3(-L.x, .2, -L.z))), 0.0) * ao) + light;
        c += lc * sh * shine * pow(max(dot(reflect(d, n), L), 0.0), 18.0) * .4;
        if (glow > 0.0) c += glow * vec3(2.6, .55, .08) * (.6 + .4 * sin(uTime * 3.0 + p.x));
        if (KIND == 1 && uP.x > 0.0) { vec3 v = lamp - p; float r = dot(v, v); c += uP.x * a * vec3(1.0, .56, .20) * 2600.0 / (r + 60.0) * (.25 + .75 * max(dot(n, normalize(v)), 0.0)); }
        c = air(c, d, t, KIND == 1 || KIND == 4 || KIND == 7 ? .0016 : .0034);
    }
    float level = waterLevel();
    if (level > -100.0 && d.y < -.001) {
        float w = (level - o.y) / d.y;
        if (w > 0.0 && (hit < .5 || w < t)) {
            vec3 p = o + d * w; float f = .03 + .75 * pow(1.0 + d.y, 5.0), z = 1.0 / (1.0 + w * .02);
            vec3 n = normalize(vec3((noise(p.xz * 1.3 + uTime * .5) - .5) * .10 * z, 1.0, (noise(p.xz * vec2(1.1, 2.1) - uTime * .6 + 9.0) - .5) * .20 * z)), r = reflect(d, n);
            // What stands behind the water, seen again in it.
            float u = 1.0, mm; bool on = false; for (int i = 0; i < 30; i++) { float h = map(p + r * u, 2, mm); if (h < .01 * u) { on = true; break; } u += max(h * .8, .15); if (u > 420.0) break; }
            vec3 seen = on ? air((mm > 4.5 && mm < 5.5 ? vec3(.05, .075, .03) : vec3(.34, .24, .15)) * (up * 1.8 + lc * .28), r, u + w, .0022) : sky(r);
            float depth = hit > .5 ? clamp((t - w) * .30, 0.0, 1.0) : 1.0;
            vec3 body = mix(c, vec3(.012, .055, .058) * (dayness() + .25 + dusk() * .4), depth);
            vec3 wet = mix(body, seen, f) + lc * pow(max(dot(r, L), 0.0), 260.0) * 4.0;
            c = mix(c, air(wet, d, w, .0022), smoothstep(.0, .25, KIND == 4 ? 1.0 : KIND == 2 ? uP.y : uP.x));
            t = w;
        }
    }
    if (KIND == 1 && uP.x > 0.0) {
        // Only light, from far away; what it was is not for a picture.
        vec3 v = lamp - o; float along = dot(v, d), off = length(v - d * along), seen = hit > .5 && t < along - 14.0 ? .12 : 1.0;
        c += uP.x * seen * vec3(1.0, .60, .24) * (exp(-off * .55) * 3.2 + exp(-off * .075) * .55 + 3.0 / (off * off + 40.0)) * (.93 + .07 * sin(uTime * 2.1));
    }
    if (uP.y > 0.0 && (KIND == 1 || KIND == 7)) {
        // Clouds resting in the valleys.
        float y = KIND == 1 ? 24.0 : 12.0, w = (y - o.y) / d.y, a = 0.0; vec3 sum = vec3(0);
        for (int i = 0; i < 9; i++) { float h = y - 2.4 * float(i), z = (h - o.y) / d.y; if (z < 0.0 || (hit > .5 && z > t)) continue; vec3 p = o + d * z; float b = smoothstep(.34, .74, fbm(p.xz * .011 + vec2(uTime * .012, float(i) * .12))) * smoothstep(1100.0, 300.0, z) * .34 * uP.y * smoothstep(20.0, 90.0, z) * (hit > .5 ? smoothstep(0.0, 34.0, t - z) : 1.0); vec3 cc = air(up * 1.4 + lc * (.36 - .025 * float(i)), d, z, .0016); sum += (1.0 - a) * b * cc; a += (1.0 - a) * b; }
        c = c * (1.0 - a) + sum;
    }
    if (KIND == 0 || KIND == 3) {
        float w = KIND == 0 ? uP.x : uP.x * .55;
        if (w > .01) {
            // Sand carried along the ground, higher as the wind grows.
            float sum = 0.0; for (int i = 0; i < 7; i++) { float z = 5.0 * pow(1.62, float(i)); if (z > t) break; vec3 p = o + d * z; float b = p.y - ground(p.xz, 2); vec2 u = vec2(p.x * .10 - uTime * (2.6 + w * 3.4), p.y * .45 + p.z * .13) / (1.0 + float(i) * .25); sum += exp(-max(b, 0.0) / (.6 + 26.0 * w * w)) * smoothstep(.30, .80, fbm(u)) ; }
            vec3 dust = vec3(.60, .40, .23) * (up * 1.3 + lc * .32 + skyBase(vec3(d.x, .1, d.z)) * .8);
            c = mix(c, dust, clamp(sum * w * .42, 0.0, .92)); c = mix(c, dust, clamp(w * w * .75 * (1.0 - exp(-t * .022)), 0.0, 1.0));
        }
    }
    c += rainAt(gl_FragCoord.xy / uScreen.y) * smoothstep(.55, 1.0, uAir.y) * (.03 + .25 * uAir.w) * vec3(.8, .9, 1.0);
    oColor = vec4(lens(c, s), 1.0);
}
