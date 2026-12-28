// Sand, bare rock and black lava, by slope and by place. The colours are ours; the heights are measured.
uniform sampler2D uRelief;   // the way the ground faces, and how much sun reaches it
uniform vec2 uSpan;
uniform float uTall, uHaze, uFine;
uniform vec3 uLava;          // x: how much, y and z: the edges of the two black tracts, in km east
in vec3 vPos;
in vec2 vUv;
void main() {
    vec3 to = vPos - uEye; float far = length(to); vec3 d = to / far;
    vec4 r = texture(uRelief, vUv);
    vec3 n = normalize(vec3((r.x * 2.0 - 1.0) * uTall, max(r.y, .05), (r.z * 2.0 - 1.0) * uTall));
    vec2 p = vPos.xz * uFine;
    float near = clamp(1.0 - far * uFine / 260.0, 0.0, 1.0), foot = far * uPixel * uFine;
    float big = fbm(p * .35), mid = fbm(p * 1.7 + 3.0);
    float rough = near * (1.0 - smoothstep(.2, .9, foot));
    if (rough > .01) { float e = .12; float a = fbm(p * 5.0), b = fbm(p * 5.0 + vec2(e, 0)), c = fbm(p * 5.0 + vec2(0, e)); n = normalize(n + vec3(a - b, 0.0, a - c) * 2.2 * rough); }
    float close = 1.0 - smoothstep(.03, .16, foot);
    if (close > .01) { float e = .03; float a = fbm(p * 24.0), b = fbm(p * 24.0 + vec2(e * 3.0, 0)), c = fbm(p * 24.0 + vec2(0, e * 3.0)); n = normalize(n + vec3(a - b, 0.0, a - c) * 2.4 * close); }
    float steep = 1.0 - normalize(vec3((r.x * 2.0 - 1.0) * uTall, max(r.y, .05), (r.z * 2.0 - 1.0) * uTall)).y;
    float rock = smoothstep(.004, .045, steep + (mid - .5) * .03);
    vec3 sand = mix(vec3(.40, .285, .175), vec3(.56, .42, .275), big);
    vec3 stone = mix(vec3(.155, .112, .085), vec3(.30, .215, .155), mid);
    vec3 c = mix(sand, stone, rock);
    // Dry stream beds are paler; thorn trees gather in them.
    c = mix(c, vec3(.62, .50, .35), (1.0 - rock) * smoothstep(.55, .75, fbm(p * vec2(.9, .25) + 11.0)) * .5);
    if (uLava.x > 0.0) {
        float w = (fbm(vPos.xz * .9) - .5) * 5.0;
        float black = max(smoothstep(uLava.z - .8, uLava.z + .8, vPos.x + w), smoothstep(uLava.y + .8, uLava.y - .8, vPos.x + w));
        c = mix(c, mix(vec3(.075, .066, .062), vec3(.17, .14, .12), mid), black * uLava.x * (1.0 - rock * .6));
        // The palm groves between them.
        float grove = smoothstep(.50, .62, fbm(vPos.xz * 1.3 + 4.0)) * (1.0 - black) * (1.0 - rock) * smoothstep(9.0, 4.0, length(vPos.xz));
        c = mix(c, mix(vec3(.035, .065, .02), vec3(.10, .14, .05), noise(vPos.xz * 60.0)), grove * .85);
    }
    float sun = max(dot(n, uSun), 0.0) * smoothstep(.15, .75, r.w);
    vec3 light = uSunColor * sun + uAmbient * (.55 + .45 * n.y) + uSunColor * .06 * max(-n.y * .2 + .5, 0.0);
    c *= light * mix(1.0, .8 + .4 * noise(p * 60.0), close * .6);
    if (vPos.y <= 0.0005) {
        vec3 m = normalize(vec3(noise(vPos.xz * 9.0 + uTime * .2) - .5, 14.0, noise(vPos.xz * 9.0 - uTime * .2 + 5.0) - .5));
        vec3 w = reflect(d, m); w.y = abs(w.y);
        float f = .03 + .97 * pow(1.0 - max(-d.y, 0.0), 5.0);
        float shore = smoothstep(.0, 1.0, r.w);
        c = mix(vec3(.015, .11, .14), vec3(.01, .05, .09), smoothstep(0.0, 40.0, far)) * (uAmbient * 2.0 + uSunColor * .25) * shore + sky(w) * f;
    }
    // Air between the eye and the land; thicker low down.
    float air = 1.0 - exp(-far * uHaze * (.35 + .65 * exp(-uEye.y * .25)));
    vec3 glow = mix(uSkyLow, uSunColor * .35, .35 * pow(max(dot(normalize(vec3(d.x, 0, d.z)), normalize(vec3(uSun.x, 0, uSun.z))), 0.0), 4.0));
    c = mix(c, glow, clamp(air, 0.0, 1.0));
    // The net ends in haze, never in an edge.
    vec2 edge = abs(vUv - .5) * 2.0;
    c = mix(c, uSkyLow, smoothstep(.86, 1.0, max(edge.x, edge.y)));
    oColor = vec4(finish(c, aim()), 1.0);
}
