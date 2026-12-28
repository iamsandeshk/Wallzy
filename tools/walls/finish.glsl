// --- finishes: 0 none, 1 grain (added later, when saving), 2 dot matrix, 3 half behind ribbed glass
vec4 plain(vec2 u) { return PASS == 0 ? vec4(bg(u), 1) : fg(u); }
float lum(vec3 c) { return dot(c, vec3(.3, .59, .11)); }
vec4 dots(vec2 u) {
  float n = F.x; vec2 g = u * n, i = floor(g) + .5, q = g - i; vec2 at = i / n;
  vec4 s = vec4(0), f = vec4(0);
  for (int k = 0; k < 5; k++) { vec2 o = at + (k == 0 ? vec2(0) : vec2(k < 3 ? 1 : -1, k % 2 == 0 ? 1 : -1) * .27 / n); vec4 c = fg(o); s += vec4(bg(o), 1); f += vec4(c.rgb * c.a, c.a); }
  s /= 5.; f /= 5.;
  bool front = PASS == 1; vec3 c = front ? f.rgb / max(f.a, .01) : s.rgb;
  float l = pow(sat(lum(c) * F.y), F.z), hot = smoothstep(.12, .35, c.r - max(c.g, c.b));
  float r = .47 * sqrt(max(l, hot * .7)), d = F.w > .5 ? box2(q, vec2(r), r * .15) : length(q) - r;
  float on = sat(.5 - d / n * RES.x) * step(.05, r);
  float base = sat(.5 - (length(q) - .09) / n * RES.x);
  vec3 ink = mix(INK, vec3(.93, .13, .14), hot), paper = PAPER;
  vec3 o = mix(paper + (INK - paper) * .09 * base, ink * (.55 + .45 * sat(l * 1.4 + hot)) + paper * .45 * (1. - sat(l * 1.4 + hot)), on);
  return vec4(o, front ? smoothstep(.35, .5, f.a) : 1.);
}
vec4 glass(vec2 u) {
  float w = F.x; vec2 ax = F.y > .5 ? vec2(0, 1) : vec2(1, 0); if (F.y > 1.5) ax = normalize(vec2(1, .55));
  vec2 across = vec2(-ax.y, ax.x); float x = dot(u, ax), side = (x - F.z) * (F.w > .5 ? -1. : 1.);
  if (side < 0.) return plain(u);
  // Ribs run along the pane for a side pane and across it for a lower one.
  float s = dot(u, F.y > .5 && F.y < 1.5 ? vec2(1, 0) : ax); vec2 dir = F.y > .5 && F.y < 1.5 ? vec2(1, 0) : ax;
  float i = floor(s / w) + .5, t = (s / w - i) * 2.;
  vec4 c = vec4(0); float n = 0.;
  for (int k = -3; k <= 3; k++) { float tt = t + float(k) * .07; vec2 q = u + dir * (i * w - s - tt * w * 1.9 + sin(i * 3.) * w * .25) + vec2(-dir.y, dir.x) * float(k) * .004;
    vec4 v = plain(q); c += vec4(v.rgb * v.a, v.a); n++; }
  c /= n; c.rgb /= max(c.a, .001);
  float edge = pow(abs(t), 7.), shine = pow(sat(1. - abs(t + .55) * 2.6), 2.);
  vec3 tint = mix(c.rgb, vec3(1), .05 + .13 * shine) * (1. - .34 * edge * step(0., t));
  float rim = exp(-side * RES.x / 2.2);
  if (PASS == 0) return vec4(mix(tint, vec3(1), rim * .55), 1);
  // A little of the glass belongs to the subject, so that a clock behind it is seen through the ribs.
  float veil = .1 + .2 * shine + .22 * edge + rim * .6; vec3 sheen = mix(vec3(1), vec3(0), step(shine + rim, edge));
  float a = c.a + veil * (1. - c.a);
  return vec4((tint * c.a + sheen * veil * (1. - c.a)) / max(a, .001), a);
}
void main() {
  vec4 s = vec4(0);
  for (int i = 0; i < AA; i++) for (int j = 0; j < AA; j++) {
    vec2 u = (gl_FragCoord.xy + OFF + (vec2(i, j) + .5) / float(AA) - RES / 2.) / RES.x;
    vec4 c = FX == 2 ? dots(u) : FX == 3 ? glass(u) : plain(u);
    s += vec4(sat(c.rgb) * c.a, c.a);
  }
  s /= float(AA * AA);
  float d = (h2(gl_FragCoord.xy) - .5) / 255.;
  result = vec4(s.rgb / max(s.a, .001) + d, s.a);
}
