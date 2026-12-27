// A pilgrim, from the back or the side and without a face: the white cloths of ihram, or a loose dress and a veil.
in vec2 vAt;                          // across, and up from the ground; a height of 1 is the whole person
flat in vec4 vWho;
flat in vec2 vSide;
in float vFar;
in vec2 vSpot;
uniform float uFlat;
uniform float uShade;                 // 1: the Kaaba shades the ground here
float oval(vec2 p, vec2 r) { return (length(p / r) - 1.0) * min(r.x, r.y); }
float limb(vec2 p, vec2 a, vec2 b, float r) { vec2 q = p - a, e = b - a; return length(q - e * clamp(dot(q, e) / dot(e, e), 0.0, 1.0)) - r; }
float join_(float a, float b, float k) { float h = max(k - abs(a - b), 0.0) / k; return min(a, b) - h * h * k * .25; }
void main() {
    float near = smoothstep(1.2, 1.7, vFar);
    if (uFlat > .5) {
        float a = exp(-dot(vAt, vAt) * 5.0) * smoothstep(1.0, .8, length(vAt));
        oColor = vec4(0.0, 0.0, 0.0, a * near * mix(.38, .30, uLamps));
        return;
    }
    vec2 p = vAt; float id = vWho.z, step_ = vWho.w, foot = max(uPixel * vFar / 1.7, .0015);
    bool woman = fract(id * 13.7) < .38; float s = vSide.x, wide = mix(1.0, .74, abs(s));
    p.x += sin(step_) * .006; p.y += abs(sin(step_)) * .006;
    float h = fract(id * 5.13), tone = fract(id * 3.77);
    vec3 skin = mix(vec3(.52, .33, .22), vec3(.16, .085, .055), tone), c = vec3(0.0);
    float d = 1e3, x = p.x / wide;
    vec3 n = vec3(clamp(x / .16, -1.0, 1.0), .15, 0.0);
    if (woman) {
        float w = mix(.150, .095, smoothstep(.0, .80, p.y)) + .012 * sin(p.y * 9.0 + id * 9.0);
        float dress = max(abs(x) - w, max(.018 - p.y, p.y - .84)) ;
        dress = join_(dress, limb(vec2(abs(x), p.y), vec2(.0, .80), vec2(.105, .77), .035), .05);
        float head = oval(vec2(x, p.y - .915), vec2(.066, .082)), veil = max(oval(vec2(x, p.y - .80), vec2(.125, .16)), -(p.y - .66));
        d = min(dress, min(head, veil));
        vec3 cloth = h < .45 ? vec3(.020, .020, .024) : h < .75 ? vec3(.80, .79, .76) : h < .88 ? vec3(.10, .13, .19) : vec3(.36, .30, .24);
        c = cloth * (1.0 - .32 * smoothstep(.25, .75, noise(vec2(x * 38.0 + id * 9.0, p.y * 3.0))));
        c *= min(head, veil) < 0.0 ? 1.12 : 1.0;
        float shoe = min(oval(p - vec2(.032, .010), vec2(.026, .012)), oval(p - vec2(-.032, .010), vec2(.026, .012)));
        if (shoe < 0.0 && dress > 0.0) c = vec3(.05); d = min(d, shoe);
    } else {
        float stride = sin(step_) * .055 * abs(s), lift = max(sin(step_), 0.0) * .02;
        float legs = min(limb(p, vec2(-.045 * wide, .30), vec2(-.045 * wide - stride, .03), .026), limb(p, vec2(.045 * wide, .30), vec2(.045 * wide + stride, .03 + lift), .026));
        float izar = max(abs(x) - mix(.122, .108, smoothstep(.12, .55, p.y)), max(.115 - p.y, p.y - .56));
        float body = max(abs(x) - mix(.100, .128, smoothstep(.5, .80, p.y)), max(.5 - p.y, p.y - .80));
        body = join_(body, limb(vec2(abs(x), p.y), vec2(.03, .805), vec2(.115, .775), .034), .05);
        float arms = limb(vec2(abs(x), p.y), vec2(.140, .765), vec2(.155, .47), .026);
        float neck = limb(p, vec2(0.0, .80), vec2(0.0, .86), .034), head = oval(p - vec2(0.0, .920), vec2(mix(.054, .064, abs(s)), .072));
        d = min(min(legs, izar), min(min(body, arms), min(neck, head)));
        vec3 white = vec3(.82, .81, .78);
        float fold = noise(vec2(x * 30.0 + p.y * 14.0 + id * 9.0, p.y * 4.0));
        c = skin;
        if (body < 0.0 || (arms < 0.0 && x * s >= 0.0 && p.y > .55) ) {
            // The upper cloth goes under the right arm and over the left shoulder.
            float right_ = vSide.y > 0.0 ? 1.0 : -1.0;
            bool bare = x * right_ > .035 && p.y > .70 - (x * right_ - .035) * 1.1;
            c = bare ? skin : white * (1.0 - .30 * smoothstep(.3, .75, fold));
        }
        if (izar < 0.0) c = white * (1.0 - .30 * smoothstep(.3, .75, fold)) * (1.0 - .35 * line(p.y - .555, .006, foot));
        if (head < 0.0) c = p.y > .915 - .02 * abs(s) || vSide.y > .3 ? (h < .4 ? skin * .8 : vec3(.03, .026, .024)) : skin;
        if (legs < 0.0 && izar > 0.0 && p.y < .045) c = vec3(.10, .08, .06);
    }
    float a = cover(d, foot * .8) * near;
    if (a < .01) discard;
    // Round enough: the light comes from one side.
    vec3 right = uLook[0], back = -normalize(vec3(uLook[2].x, 0.0, uLook[2].z));
    vec3 m = normalize(right * n.x + back * sqrt(max(1.0 - n.x * n.x, .05)) + vec3(0.0, .2, 0.0));
    vec3 up = mix(uSkyLow, uSkyTop, .5);
    vec3 e = uSunColor * max(dot(m, uSun), 0.0) * uShade + up * .62 + uAmbient * .5 + uSunColor * max(uSun.y, 0.0) * .11 + vec3(1.0, .97, .90) * uLamps * (.50 + .28 * m.y + .15 * max(m.x, 0.0));
    e *= .62 + .38 * smoothstep(.0, .35, p.y);
    vec2 q = gl_FragCoord.xy * 2.0 / uScreen.y * uZoom - vec2(uScreen.x / uScreen.y, 1.0) * uZoom;
    oColor = vec4(finish(c * e, q), a);
}
