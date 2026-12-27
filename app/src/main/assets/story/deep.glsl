// Under the water. uP: x how deep and dark, y light that comes down, z the bed (1) or open water (0), w speed.
float floorAt(vec2 p) { return -7.0 + 3.6 * fbm(p * .07) + .5 * fbm(p * .5); }
float caustic(vec2 p) { float a = 0.0; mat2 m = mat2(1); for (int i = 0; i < 3; i++) { p = TURN * p * 1.35 + uTime * .11; vec2 g = abs(fract(p + .35 * sin(p.yx * 1.9 + uTime * .5)) - .5); a += smoothstep(.17, .0, min(g.x, g.y)); } return a / 3.0; }
void main() {
    vec2 s = aim(); s += .006 * vec2(sin(s.y * 9.0 + uTime), cos(s.x * 8.0 + uTime * .8));
    vec3 d = uLook * normalize(vec3(s, 1.0)), o = uEye + vec3(.3 * sin(uTime * .2), .2 * sin(uTime * .3), uTime * uP.w * .6);
    float dark = uP.x, lightIn = uP.y;
    vec3 top = mix(vec3(.05, .34, .42), vec3(.004, .018, .036), dark), low = mix(vec3(.004, .05, .085), vec3(.0008, .0025, .007), dark);
    vec3 water = mix(low, top, pow(clamp(d.y * .5 + .5, 0.0, 1.0), 1.7));
    vec3 c = water; float t = 120.0;
    if (uP.z > .5 && d.y < .25) {
        float r = 1.0; bool hit = false;
        for (int i = 0; i < 70; i++) { vec3 p = o + d * r; float h = p.y - floorAt(p.xz); if (h < .004 * r) { hit = true; break; } r += h * .55; if (r > 90.0) break; }
        if (hit) {
            vec3 p = o + d * r; vec2 e = vec2(.06, 0); t = r;
            vec3 n = normalize(vec3(floorAt(p.xz - e.xy) - floorAt(p.xz + e.xy), 2.0 * e.x, floorAt(p.xz - e.yx) - floorAt(p.xz + e.yx)));
            vec3 g = mix(vec3(.24, .22, .17), vec3(.07, .09, .08), smoothstep(.35, .7, fbm(p.xz * .4)));
            c = g * (max(n.y, 0.0) * (top * 2.2 + lightIn * vec3(.25, .6, .65) * (.25 + 1.6 * caustic(p.xz * .22))) + low);
            c = mix(c, water, 1.0 - exp(-r * mix(.028, .075, dark)));
        }
    }
    // Shafts from the surface, all from one place far above.
    vec3 q = normalize(vec3(.12, 1.0, .55)); vec3 a = normalize(cross(q, vec3(0, 0, 1))), b = cross(a, q);
    vec2 w = vec2(dot(d, a), dot(d, b)); float ang = atan(w.x, w.y), away = length(w);
    float ray = fbm(vec2(ang * 7.0, uTime * .09)) * fbm(vec2(ang * 15.0 + 4.0, -uTime * .06));
    float sees = smoothstep(-.55, .95, dot(d, q));
    c += lightIn * vec3(.20, .62, .68) * (pow(ray * 2.3, 2.0) * sees * .42 + pow(max(dot(d, q), 0.0), 14.0) * .9) ;
    // Specks drifting by.
    for (int i = 0; i < 3; i++) {
        float z = 1.6 + float(i) * 1.7; vec2 u = s * z * 5.0 + vec2(uTime * .05, -uTime * (.10 + .04 * float(i))) + float(i) * 9.0;
        vec2 g = floor(u), f = fract(u) - .5; float h = hash(g);
        c += step(.62, h) * smoothstep(.055, .0, length(f - (hash2(g) - .5) * .7)) * (.02 + .30 * lightIn * sees + .03 * (1.0 - dark)) * vec3(.5, .9, .95);
    }
    oColor = vec4(lens(c * 1.35, s), 1.0);
}
