// Above the clouds. uP: x the eleven stars (12:4), y a bright planet (6:76), z height of the cloud sea (0 none), w speed.
void main() {
    vec2 s = aim(); vec3 d = uLook * normalize(vec3(s, 1.0));
    vec3 c = sky(d), L = lightDir(), lc = lightColor();
    // In the dream the moon is there with the sun.
    c += uP.x * (1.0 - night()) * moonIn(d);
    if (uP.x > .001) for (int i = 0; i < 11; i++) {
        // Eleven, in an arc over the sun and the moon.
        float a = (float(i) - 5.0) / 5.0;
        vec3 q = normalize(vec3(a * .52, .60 + .16 * (1.0 - a * a) + .035 * sin(float(i) * 2.4), 1.0));
        float m = acos(clamp(dot(d, q), -1.0, 1.0)), on = smoothstep(float(i) / 12.0, float(i) / 12.0 + .12, uP.x);
        vec2 e = vec2(dot(d - q, vec3(1, 0, 0)), dot(d - q, vec3(0, 1, 0)));
        float ray = exp(-abs(e.x) * 420.0 - abs(e.y) * 38.0) + exp(-abs(e.y) * 420.0 - abs(e.x) * 38.0);
        c += on * vec3(1.0, .93, .78) * (exp(-m * m * 60000.0) * 5.0 + exp(-m * 70.0) * .32 + ray * .7) * (.85 + .15 * sin(uTime * 1.7 + float(i)));
    }
    if (uP.y > .001) {
        vec3 q = normalize(vec3(-.10, .60, 1.0)); float m = acos(clamp(dot(d, q), -1.0, 1.0));
        vec2 e = (d - q).xy; float ray = exp(-abs(e.x) * 260.0 - abs(e.y) * 16.0) + exp(-abs(e.y) * 260.0 - abs(e.x) * 16.0);
        c += uP.y * vec3(.95, .97, 1.0) * (exp(-m * m * 26000.0) * 7.0 + exp(-m * 34.0) * .40 + ray * .8);
    }
    if (uP.z > .001 && d.y < .10) {
        // A sea of clouds: a thick layer, marched, lit from the side.
        float t = 6.0, dens = 0.0; vec3 sum = vec3(0); vec3 o = vec3(uEye.x, 0.0, uEye.z + uTime * uP.w * 3.0);
        for (int i = 0; i < 44; i++) {
            vec3 p = o + d * t; float top = -7.0 + 13.0 * sq(fbm(p.xz * .028)) * 1.6;
            float h = p.y + 9.0 - 1.0 * uP.z, k = smoothstep(0.0, 5.0, top - h + 3.0 * (noise3(p * .28 + uTime * .03) - .5));
            if (k > .01) {
                float lit = smoothstep(-3.0, 6.0, h - (-7.0 + 13.0 * sq(fbm((p.xz + L.xz * 9.0) * .028)) * 1.6) + 2.0);
                vec3 cc = skyBase(vec3(0, 1, 0)) * (.45 + .8 * lit) + lc * (.02 + .50 * lit) * (1.0 + 1.4 * pow(max(dot(d, L), 0.0), 6.0));
                cc = air(cc, d, t, .0035);
                float a = k * .42; sum += (1.0 - dens) * a * cc; dens += (1.0 - dens) * a;
            }
            t *= 1.105; if (dens > .985 || t > 480.0) break;
        }
        c = mix(c, sum / max(dens, .001), dens * smoothstep(.10, .02, d.y));
    }
    oColor = vec4(lens(c, s), 1.0);
}
