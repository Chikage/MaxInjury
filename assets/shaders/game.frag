#ifdef GL_ES
precision mediump float;
#endif
uniform sampler2D image;
uniform float cutoff;
varying vec2 uv;
varying float lighting;

void main() {
    vec4 c = texture2D(image, uv);
    if (c.a < cutoff) discard;
    gl_FragColor = vec4(c.rgb * lighting, 1.0);
}
