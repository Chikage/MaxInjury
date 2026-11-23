#ifdef GL_ES
precision mediump float;
#endif
uniform sampler2D image;
uniform float cutoff, injuryRed;
varying vec2 uv;
varying float lighting;

void main() {
    vec4 c = texture2D(image, uv);
    if (c.a < cutoff) discard;
    vec3 tint = vec3(1.0, 1.0 - injuryRed, 1.0 - injuryRed);
    gl_FragColor = vec4(c.rgb * lighting * tint, 1.0);
}
