void main() { vec2 s = aim(); vec3 d = normalize(uLook * vec3(s, 1.0)); oColor = vec4(finish(d.y > 0.0 ? sky(d) : uSkyLow, s), 1.0); }
