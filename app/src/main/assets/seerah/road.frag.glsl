#version 300 es
precision highp float;
in float vAlong, vAcross, vFar;
uniform float uAt, uTime, uFade, uDash;
out vec4 oColor;
void main() {
    float edge = 1.0 - smoothstep(.25, 1.0, abs(vAcross));
    float gone = 1.0 - smoothstep(uAt - .002, uAt + .002, vAlong);
    float run = .75 + .25 * sin(vAlong * uDash - uTime * 3.0);
    float dots = smoothstep(.35, .5, abs(fract(vAlong * uDash * .5) - .5) * 2.0);
    vec3 c = mix(vec3(1.0, .93, .78), vec3(1.0, .80, .36) * (1.0 + .5 * run), gone);
    oColor = vec4(c, edge * mix(.55 * dots, .95, gone) * uFade);
}
