// A small ray marcher. A scene gives map() -> (distance, material), look() -> material and eye() -> camera.
struct Mat { vec3 c; float metal, rough; vec3 glow; };
struct Eye { vec3 from, at; float zoom; };
vec2 map(vec3 p);
Mat look(float id, vec3 p, vec3 n);
Eye eye();
uniform vec3 KEY, RIM, AMB;       // light colours
uniform vec4 LIGHT;               // key direction, reflection strength
// In a loop, so that map() is compiled once rather than four times.
vec3 nrm(vec3 p) { vec3 n = vec3(0); for (int i = min(AA, 0); i < 4; i++) { vec3 e = .5773 * (2. * vec3((((i + 3) >> 1) & 1), ((i >> 1) & 1), (i & 1)) - 1.); n += e * map(p + e * .0008).x; } return normalize(n); }
float shade(vec3 p, vec3 l) { float r = 1., t = .015; for (int i = 0; i < 28; i++) { float d = map(p + l * t).x; r = min(r, 12. * d / t); t += clamp(d, .012, .2); if (r < .01 || t > 4.) break; } return sat(r); }
float occ(vec3 p, vec3 n) { float o = 0., s = 1.; for (int i = 1; i < 6; i++) { float h = .025 * float(i * i) * .6; o += (h - map(p + n * h).x) * s; s *= .72; } return sat(1. - 2.2 * o); }
// A studio with two long soft boxes and a dim floor, which is what metal needs to look like metal.
vec3 studio(vec3 d, float rough) {
  float w = .05 + rough * .5;
  vec3 k = normalize(LIGHT.xyz);
  float a = smoothstep(w, -w, abs(d.x * .8 - k.x * .55 - d.y * .2) - .13) * smoothstep(-.5, .5, d.z + .4);
  float b = smoothstep(w, -w, abs(d.x + k.x * .85) - .07) * smoothstep(-.6, .2, .6 - abs(d.y));
  float t = smoothstep(.55 - w, .8 + w, d.y);
  return AMB * (.35 + .65 * sat(d.y * .5 + .5)) + KEY * (a * 1.1 + t * .7) + RIM * b * 1.5;
}
vec3 lit(vec3 p, vec3 n, vec3 rd, Mat m) {
  vec3 l = normalize(LIGHT.xyz), h = normalize(l - rd), r = reflect(rd, n), back = normalize(vec3(-l.x * 1.3, .35, -.75));
  float o = occ(p, n), nl = sat(dot(n, l)), sh = nl > 0. ? shade(p + n * .004, l) : 0., fr = pow(1. - sat(dot(n, -rd)), 5.);
  vec3 f0 = mix(vec3(.04), m.c, m.metal);
  float gloss = exp2(11. - 10. * m.rough);
  vec3 dif = m.c * (1. - m.metal) * (KEY * nl * sh * 1.5 + AMB * (.6 + .4 * n.y) * o + RIM * sat(dot(n, back)) * .9);
  vec3 spec = (f0 + (1. - f0) * fr * (1. - m.rough * .6)) * studio(r, m.rough) * mix(.35, 1., o) * LIGHT.w;
  spec += f0 * KEY * pow(sat(dot(n, h)), gloss) * gloss * .035 * sh;
  float edge = pow(1. - sat(dot(n, -rd)), 3.) * smoothstep(-.2, .5, dot(n, back));
  return dif + spec + RIM * edge * 1.3 * mix(.4, 1., o) + m.glow;
}
float hitT, hitId;
vec4 render(vec2 u) {
  Eye e = eye(); vec3 f = normalize(e.at - e.from), x = normalize(cross(f, vec3(0, 1, 0))), y = cross(x, f), rd = normalize(f * e.zoom + x * u.x + y * u.y);
  float t = 0., near = 1e3; vec2 h; bool hit = false;
  for (int i = 0; i < 220; i++) { h = map(e.from + rd * t); near = min(near, h.x / max(t, .1)); if (h.x < .0004 * t) { hit = true; break; } t += h.x * .8; if (t > 30.) break; }
  if (!hit) return vec4(0, 0, 0, 0);
  hitT = t; hitId = h.y; vec3 p = e.from + rd * t, n = nrm(p);
  return vec4(lit(p, n, rd, look(h.y, p, n)), 1);
}
vec3 film(vec3 c) { c = max(c, 0.) * 1.45; return pow(sat((c * (2.51 * c + .03)) / (c * (2.43 * c + .59) + .14)), vec3(1. / 2.2)); }
