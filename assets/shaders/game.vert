uniform mat4 cam, model;
attribute vec3 pos, normal;
attribute vec2 texcoord;
varying vec2 uv;
varying float lighting;
uniform float lit;

void main() {
    gl_Position = cam * model * vec4(pos, 1.0);
    uv = vec2(texcoord.x, 1.0 - texcoord.y);
    vec3 n = normalize(mat3(model) * normal);
    float light = 0.68 + 0.34 * max(dot(n, normalize(vec3(0.7, 1.0, -0.5))), 0.0);
    lighting = mix(1.0, light, lit);
}
