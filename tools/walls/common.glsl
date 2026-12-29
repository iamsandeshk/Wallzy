#version 300 es
precision highp float;
precision highp int;
out vec4 result;
// Every scene fills in bg() and fg(). Positions run from -0.5 to 0.5 across and about +-1.083 up the screen.
uniform vec2 RES, OFF;
uniform int PASS, AA, FX;
uniform float S;              // seed
uniform vec4 A, B;            // numbers for the scene
uniform vec4 F;               // numbers for the finish
uniform vec3 C0, C1, C2, C3, C4, C5;
uniform vec3 PAPER, INK;      // dot matrix
#define PI 3.14159265
#define sat(x) clamp(x, 0., 1.)
mat2 rot(float a) { float c = cos(a), s = sin(a); return mat2(c, -s, s, c); }
float h1(float n) { return fract(sin(n * 127.1 + S * 3.7) * 43758.5453); }
float h2(vec2 p) { vec3 q = fract(vec3(p.xyx) * .1031 + S * .137); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float h3(vec3 p) { p = fract(p * .1031 + S * .071); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
float n2(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f);
  return mix(mix(h2(i), h2(i + vec2(1, 0)), f.x), mix(h2(i + vec2(0, 1)), h2(i + 1.), f.x), f.y); }
float n3(vec3 p) { vec3 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f); vec2 e = vec2(0, 1);
  return mix(mix(mix(h3(i), h3(i + e.yxx), f.x), mix(h3(i + e.xyx), h3(i + e.yyx), f.x), f.y),
             mix(mix(h3(i + e.xxy), h3(i + e.yxy), f.x), mix(h3(i + e.xyy), h3(i + 1.), f.x), f.y), f.z); }
float fbm(vec2 p) { float a = .5, s = 0.; for (int i = 0; i < 6; i++) { s += a * n2(p); p = rot(.6) * p * 2.03 + 7.1; a *= .5; } return s; }
float fbm3(vec3 p) { float a = .5, s = 0.; for (int i = 0; i < 5; i++) { s += a * n3(p); p = p * 2.03 + 5.3; a *= .5; } return s; }
float smin(float a, float b, float k) { float h = max(k - abs(a - b), 0.) / k; return min(a, b) - h * h * k * .25; }
float smax(float a, float b, float k) { return -smin(-a, -b, k); }
float aa(float d) { return sat(.5 - d * RES.x); }                       // coverage of a 2D distance
vec3 stars(vec2 u, float density) {
  vec3 c = vec3(0);
  for (int l = 0; l < 3; l++) {
    float k = 34. + float(l) * 38.; vec2 g = u * k, i = floor(g); float r = h2(i + float(l) * 91.);
    if (r < density) { vec2 q = fract(g) - .5 - (vec2(h2(i + 5.), h2(i + 9.)) - .5) * .7;
      float m = pow(h2(i + 17.), 5.) + .12; c += mix(vec3(.75, .85, 1), vec3(1, .86, .7), h2(i + 3.)) * m * (exp(-dot(q, q) * 260.) + .12 * m * exp(-dot(q, q) * 22.)); }
  }
  return c;
}
// --- distances
float sph(vec3 p, float r) { return length(p) - r; }
float ell(vec3 p, vec3 r) { float a = length(p / r), b = length(p / (r * r)); return a * (a - 1.) / b; }
float box(vec3 p, vec3 b, float r) { vec3 q = abs(p) - b + r; return length(max(q, 0.)) + min(max(q.x, max(q.y, q.z)), 0.) - r; }
float cyl(vec3 p, float r, float h, float e) { vec2 d = vec2(length(p.xz) - r, abs(p.y) - h) + e; return min(max(d.x, d.y), 0.) + length(max(d, 0.)) - e; }
float tor(vec3 p, float R, float r) { return length(vec2(length(p.xz) - R, p.y)) - r; }
float cap(vec3 p, vec3 a, vec3 b, float r, float s) { vec3 q = p - a, d = b - a; float h = sat(dot(q, d) / dot(d, d)); return length(q - d * h) - mix(r, s, h); }
float seg(vec2 p, vec2 a, vec2 b) { vec2 q = p - a, d = b - a; return length(q - d * sat(dot(q, d) / dot(d, d))); }
float box2(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.)) + min(max(q.x, q.y), 0.) - r; }
float tri(vec2 p, vec2 a, vec2 b, vec2 c) {
  vec2 e0 = b - a, e1 = c - b, e2 = a - c, v0 = p - a, v1 = p - b, v2 = p - c;
  vec2 q0 = v0 - e0 * sat(dot(v0, e0) / dot(e0, e0)), q1 = v1 - e1 * sat(dot(v1, e1) / dot(e1, e1)), q2 = v2 - e2 * sat(dot(v2, e2) / dot(e2, e2));
  float s = sign(e0.x * e2.y - e0.y * e2.x);
  vec2 d = min(min(vec2(dot(q0, q0), s * (v0.x * e0.y - v0.y * e0.x)), vec2(dot(q1, q1), s * (v1.x * e1.y - v1.y * e1.x))), vec2(dot(q2, q2), s * (v2.x * e2.y - v2.y * e2.x)));
  return -sqrt(d.x) * sign(d.y); }
vec2 spin(vec2 p, float n) { float a = 2. * PI / n, t = mod(atan(p.y, p.x) + a / 2., a) - a / 2.; return length(p) * vec2(cos(t), sin(t)); }
vec2 mn(vec2 a, vec2 b) { return a.x < b.x ? a : b; }
