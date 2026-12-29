// A.x: 0 black hole, 1 planet, 2 nebula pillars, 3 watcher under a galaxy, 4 star rising behind a world, 5 asteroids, 6 rocket, 7 space station, 8 comet over dunes. A.yzw, B: see each
// C0 body, C1 second, C2 bright, C3 sky top, C4 sky bottom, C5 nebula
vec3 sky(vec2 u, float neb) {
  vec3 c = mix(C4, C3, sat(u.y * .5 + .5)); vec2 q = u * 1.5 + S; float w = fbm(q + 2. * vec2(fbm(q), fbm(q + 5.2)));
  c += C5 * pow(w, 3.) * 2.6 * neb; c += mix(C5, C2, .5) * pow(fbm(q * 1.8 + w * 2. + 9.), 5.) * 2.2 * neb; c *= 1. - .55 * smoothstep(.5, .8, fbm(q * 2.6 + 3.)) * neb;
  return c + stars(u, .26) + stars(u * .43 + 3., .1) * 1.3; }
vec3 ball(vec2 p) { return vec3(p, sqrt(max(1. - dot(p, p), 0.))); }
// Colour of a world. B.x: 0 gas, 1 cratered, 2 oceans, 3 lava, 4 ice
vec3 world(vec2 p, float kind, vec3 l, float turn) {
  vec3 n = ball(p); vec3 q = n; q.xy = rot(.38) * q.xy; q.xz = rot(turn) * q.xz; vec3 c; vec3 glow = vec3(0); float shiny = 0.;
  if (kind < .5) { float w = fbm3(q * vec3(2.2, 5., 2.2) + S); float b = sin(q.y * 17. + w * 5.); float f = fbm3(vec3(q.x * 3., q.y * 26., q.z * 3.) + w * 2.); c = mix(C0, C1, sat(.5 + .42 * b + (f - .5) * .9)); c = mix(c, C2, sat(f * 1.6 - .7) * .6);
    vec2 o = (vec2(atan(q.x, q.z), q.y) - vec2(.25, -.28)) * vec2(1., 2.); float e = length(o); c = mix(c, mix(C1, C2, .5 + .5 * sin(e * 50. + atan(o.y, o.x) * 2.)), smoothstep(.27, .2, e)); }
  else if (kind < 1.5) { float h = 0., m = 0.; for (int i = 0; i < 4; i++) { float k = 2.6 * pow(1.9, float(i)); vec3 g = q * k + S, id = floor(g); for (int a = 0; a < 8; a++) { vec3 o = vec3(a & 1, (a >> 1) & 1, a >> 2); vec3 ce = id + o * sign(fract(g) - .5); vec3 jj = ce + .5 + (vec3(h3(ce), h3(ce + 7.), h3(ce + 13.)) - .5) * .7; float r = .22 + .28 * h3(ce + 21.), d = length(g - jj) / r; if (d < 1.4) { vec3 dir = normalize(g - jj); float rim = exp(-pow((d - 1.) * 7., 2.)), bowl = smoothstep(1., .2, d); h += dot(dir, l) * (bowl * .5 - rim * .45 * sign(d - 1.)) / float(i + 1) ; m += (rim * .22 - bowl * .12) / float(i + 1); } } }
    c = mix(C0, C1, fbm3(q * 3. + 4.)) * (1. + m) + h * .38 * C2; c *= .75 + .5 * fbm3(q * 18.); }
  else if (kind < 2.5) { float e = fbm3(q * 2.1 + S * 1.7); float land = smoothstep(.5, .53, e); c = mix(C0 * (.6 + e), mix(C1, C2 * .8, smoothstep(.55, .7, e)), land); float cl = smoothstep(.5, .72, fbm3(q * vec3(2.6, 4.6, 2.6) + 11. + fbm3(q * 4.))); c = mix(c, vec3(1), cl * .85); shiny = (1. - land) * (1. - cl); }
  else if (kind < 3.5) { float e = abs(fbm3(q * 3.2 + S) - .5) * 2., f = abs(fbm3(q * 7. + 3.) - .5) * 2.; float cr = smoothstep(.13, .0, e) + .5 * smoothstep(.09, .0, f); c = C0 * (.4 + fbm3(q * 11.)); glow = (C1 * cr + C2 * pow(cr, 3.)) * 1.2; }
  else { float e = fbm3(q * 4. + S); float cr = smoothstep(.05, .0, abs(fbm3(q * 5. + 8.) - .5)); c = mix(C0, C1, e); c = mix(c, C2, cr * .7); shiny = .5; }
  float d = dot(n, l), lit = smoothstep(-.12, .9, d) * 1.25; float spec = pow(max(dot(reflect(-l, n), vec3(0, 0, 1)), 0.), 28.) * shiny; float rimA = pow(1. - n.z, 3.);
  return c * (lit + .018) + spec * .7 + rimA * mix(C2, C5, .4) * sat(d + .35) * .9 + glow * (1. - lit * .5); }
// One arm-in-arm spiral, tilted.
vec3 galaxy(vec2 u, vec2 at, float size, float tilt) { vec2 p = rot(-.5) * (u - at) / size; p.y /= tilt; float r = length(p), a = atan(p.y, p.x); float arm = pow(.5 + .5 * cos(2. * a - 5.5 * log(r + .05) + fbm(p * 5.) * 2.2), 2.2); float dust = fbm(p * 7. + 2.);
  float body = exp(-r * 2.9); vec3 c = mix(C2, C5, sat(r * 1.2)) * body * (arm * 1.9 * (.4 + dust) + .25); c += vec3(1, .9, .72) * exp(-r * 11.) * 1.5 + C2 * exp(-r * 4.5) * .5; vec2 g = p * 85.; float s = step(.955, h2(floor(g))) * exp(-dot(fract(g) - .5, fract(g) - .5) * 26.) * body * arm * 5.; return c + s; }
vec4 disk(vec2 p, float r0) { // accretion disc, colour and cover
  float r = length(p), a = atan(p.y, p.x); if (r < r0 || r > r0 * 4.6) return vec4(0); float t = (r - r0) / (r0 * 3.6); float f = fbm(vec2(r * 46., a * 1.6 + 6. / (r + .1)) + S) , f2 = n2(vec2(r * 190., a * 2. + 3.)); float d = pow(1. - t, 1.7) * smoothstep(0., .07, t) * (.35 + 1.1 * f + .3 * f2);
  float beam = 1. + .75 * cos(a - PI) ; vec3 c = mix(mix(C2, C0, sat(t * 2.4)), C1, sat(t * 1.8 - .5)); return vec4(c * d * beam * 1.9, sat(d * beam * 1.6)); }
vec3 bg(vec2 u) {
#if KIND == 0
  vec2 q = u - vec2(0, .12); float r = length(q); vec2 bent = u + q * (-.045 / (r * r + .02)); vec3 c = sky(bent, .7) * smoothstep(.12, .3, r); c += C0 * exp(-r * 4.) * .3; return c;
#elif KIND == 2
  vec3 c = sky(u, 1.2); vec2 q = u - vec2(.1, .35); float w = fbm(u * 2.3 + 3. * fbm(u * 1.4 + S)); c += mix(C5, C2, sat(w * 1.4 - .3)) * pow(w, 1.7) * .95 * exp(-length(q) * 1.1); c += C2 * exp(-length(q) * 5.) * .55; for (int i = 0; i < 7; i++) { vec2 o = vec2(h1(float(i)) - .5, h1(float(i) + 9.) * 1.8 - .7), d = u - o; float s = .3 + h1(float(i) + 4.); c += vec3(1) * s * (exp(-dot(d, d) * 26000.) * 2. + .35 * exp(-abs(d.x) * 420.) * exp(-abs(d.y) * 34.) + .35 * exp(-abs(d.y) * 420.) * exp(-abs(d.x) * 34.)); } return c;
#elif KIND == 3
  vec3 c = sky(u, .5) + galaxy(u, vec2(.0, .28), .8, .6) * .62; float h = u.y + .52; c += mix(C5, C2, .4) * exp(-max(h, 0.) * 5.) * .5; for (int i = 0; i < 2; i++) { float f = float(i); float m = u.y + .36 + f * .14 - .24 * fbm(vec2(u.x * (3. + f), S + f * 4.)); c = mix(c, mix(C4, C5, .35 - f * .18) * .8, aa(m)); } return c;
#elif KIND == 8
  vec3 c = sky(u, .55); vec2 d = rot(-.72) * (u - vec2(.13, .32)); float tail = exp(-abs(d.y) / (.012 + .16 * sat(-d.x))) * exp(d.x * 1.9) * step(d.x, 0.) * (.6 + .7 * n2(vec2(d.x * 4., d.y * 90. / (.12 - d.x)))); c += mix(C2, C1, sat(-d.x)) * tail * 1.1; c += (C2 + .4) * (exp(-length(d) * 60.) * 1.5 + exp(-length(d) * 11.) * .5); c += C5 * exp(-(u.y + .55) * 4.) * .3; return c;
#elif KIND == 4
  vec3 c = sky(u, .35); vec2 q = u - vec2(.0, -.02 + .0); float d = length(u - vec2(.12, .1)); c += (C2 * exp(-d * 5.) * 1.2 + vec3(1) * exp(-d * 26.) * 2.); vec2 e = u - vec2(.12, .1); c += C2 * (exp(-abs(e.y) * 130.) * exp(-abs(e.x) * 3.5)) * .9; float a = atan(e.y, e.x); c += C2 * pow(n2(vec2(a * 14., S)), 4.) * exp(-d * 3.2) * .9; return c;
#else
  vec3 c = sky(u, A.w > 0. ? A.w : .8); if (KIND == 1 && B.z > .5) { vec2 p = (u - vec2(.33, .62)) / .07; if (dot(p, p) < 1.) c = mix(c, world(p, 1., normalize(vec3(-.6, .45, .5)), 1.) , sat((1. - length(p)) * .07 * RES.x)); } return c;
#endif
}
#if KIND == 6 || KIND == 7
#undef RAY
#endif
vec4 fg(vec2 u) {
#if KIND == 0
  vec2 q = rot(A.y) * (u - vec2(0, .12)); float r = length(q), R = .17 * A.z; vec4 o = vec4(0);
  // Light from the far side of the disc bent over the top and under the bottom, the shadow, then the near side.
  float arc = abs(r - R * 1.28); vec4 halo = disk(q * vec2(1., q.y > 0. ? 1. : 1.12), R * 1.12); halo *= 1.5 * smoothstep(2.3, 1.05, r / R); 
  o = halo; float ring = exp(-pow((r - R * 1.05) * 190., 2.)); o.rgb += C2 * ring * 1.6; o.a = max(o.a, ring); float hole = aa(r - R); o.rgb *= 1. - hole; o.a = max(o.a, hole);
  vec2 f = q; f.y /= .13; vec4 near = disk(f, R * 1.3); if (q.y > 0. && r < R * 1.0) near *= 0.; if (q.y > 0.) near *= smoothstep(R * .95, R * 1.15, r); o.rgb = o.rgb * (1. - near.a) + near.rgb; o.a = max(o.a, near.a); return vec4(o.rgb / max(o.a, .001) * sat(o.a * 1.2), o.a);
#elif KIND == 1
  // A.y size, A.z ring (0 none), B.x kind of world, B.y turn
  float R = A.y; vec2 p = (u - vec2(B.w, -.1 - max(R - .4, 0.) * .5)) / R; vec3 l = normalize(vec3(-.62, .5, .42)); float d = length(p) - 1.; float m = aa(d * R); vec3 c = m > 0. ? world(p / max(1., length(p) + .0001), B.x, l, B.y) : vec3(0); float a = m;
  float air = exp(-max(d, 0.) * 17.) * sat(dot(normalize(p + 1e-4), l.xy) * .8 + .45) * .75; c = mix(mix(C2, C5, .4), c, m); a = max(a, air * (1. - m));
  if (A.z != 0.) { vec2 q = rot(A.z) * p; vec2 e = vec2(q.x, q.y / .24); float r = length(e), band = smoothstep(1.35, 1.38, r) * smoothstep(2.35, 2.32, r); float g = (.35 + .65 * n2(vec2(r * 34., S))) * (.6 + .4 * n2(vec2(r * 130., 2.))) * (1. - .93 * smoothstep(.03, .02, abs(r - 1.98))); band *= g; bool front = q.y < 0.; float sh = 1. - .85 * smoothstep(.12, -.05, length(p - dot(p, l.xy) * l.xy * 1.05) - .95) * step(dot(p, l.xy), 0.); vec3 rc = mix(C1, C2, n2(vec2(r * 21., 5.))) * 1.15 * sh; float cov = band * .95 * (front ? 1. : 1. - m); c = mix(c * (1. - .4 * (front ? 0. : 0.)), rc, a > .001 ? cov / max(cov + a * (1. - cov), .001) : 1.); a = cov + a * (1. - cov); }
  return vec4(c, a);
#elif KIND == 2
  float a = 0.; vec3 c = vec3(0); for (int i = 0; i < 3; i++) { float f = float(i); float x0 = f < .5 ? -.2 : f < 1.5 ? .22 : -.42; float top = f < .5 ? .36 : f < 1.5 ? .02 : -.2; float w = (.09 + .13 * sat((top - u.y) * .9)) * (1. + .5 * f * .3); float wob = (fbm(vec2(u.y * 2.6, f * 7. + S)) - .5) * .28; float edge = (fbm(u * 7. + f * 5.) - .5) * .16 + (fbm(u * 24.) - .5) * .05; float d = abs(u.x - x0 - wob) - w; d = smax(d, u.y - top, .13) + edge; float m = smoothstep(.006, -.006, d); vec3 b = mix(C4 * .35, C0, sat(fbm(u * vec2(6., 3.5) + f) * 1.5 - .4) * .8); b += mix(C1, C2, .4) * exp(d * 34.) * 1.1; b += C1 * .25 * exp(d * 8.) * smoothstep(-.8, .4, u.y); c = mix(c, b * (1. - .22 * f), m); a = max(a, m); }
  float base = u.y + .82 - .5 * fbm(vec2(u.x * 2.4, S + 3.)) + (fbm(u * 9.) - .5) * .1; float m = smoothstep(.02, -.03, base); c = mix(c, mix(C4 * .3, C0 * .7, fbm(u * 5.)) + C1 * .7 * exp(base * 16.), m); return vec4(c, max(a, m));
#elif KIND == 3
  float g = u.y + .2 + .22 * smoothstep(.0, .5, abs(u.x - .02)) + (fbm(u * 6. + S) - .5) * .1 + (fbm(vec2(u.x * 22., 1.)) - .5) * .03; vec3 c = mix(C4 * .25, C0 * .35, fbm(u * 9.) * sat(1. + g * 2.)); c += mix(C5, C2, .5) * exp(g * 60.) * .55; float a = aa(g);
  // Someone looking up, with a long coat.
  vec2 p = (u - vec2(.02, -.14)) / .36; float b = length((p - vec2(0, .94)) * vec2(1., .86)) - .085; b = smin(b, seg(p, vec2(0, .85), vec2(0, .76)) - .035, .03); b = smin(b, box2(p - vec2(0, .55), vec2(.13 - .05 * sat(.6 - p.y), .24), .09), .05); float coat = max(abs(p.x - .02) - (.11 + .1 * sat(.55 - p.y)), max(p.y - .55, .18 - p.y + .03 * sin(p.x * 26.))); b = min(b, coat); b = min(b, seg(p, vec2(-.06, .3), vec2(-.075, -.1)) - .043); b = min(b, seg(p, vec2(.06, .3), vec2(.08, -.1)) - .043); b = min(b, seg(p, vec2(.13, .7), vec2(.17, .38)) - .035); b = min(b, seg(p, vec2(-.13, .7), vec2(-.16, .38)) - .035); b *= .36; float m = aa(b); c = mix(c, vec3(.01) + mix(C2, vec3(1), .3) * smoothstep(-.004, .0, b) * .45 * step(0., p.y), m); return vec4(c, max(a, m));
#elif KIND == 4
  vec2 p = (u - vec2(-.28, -.72)) / .92; float d = length(p) - 1.; vec3 l = normalize(vec3(.45, .85, -.28)); float m = aa(d * .92); vec3 n = ball(p); float e = fbm3(n * 5. + S), cl = smoothstep(.48, .72, fbm3(n * vec3(7, 12, 7) + 4.)); vec3 c = mix(C0 * .5, C1, e) * .5; c = mix(c, vec3(.9), cl * .6); c *= sat(dot(n, l) * 1.4 + .25); vec2 g = p * 60.; c += vec3(1, .7, .35) * step(.93, h2(floor(g))) * step(.55, e) * exp(-dot(fract(g) - .5, fract(g) - .5) * 20.) * sat(.3 - dot(n, l) * 2.) * 1.4; float lim = sat(dot(normalize(p), normalize(vec2(.42, .9))) * 1.6 - .55); c += mix(C2, C5, .35) * pow(1. - n.z, 4.) * lim * 2.2; float air = exp(-max(d, 0.) * 30.) * lim; vec3 ac = mix(C5, C2, air * .9) + air * .4; return vec4(mix(ac, c, m), max(m, air * .95));
#elif KIND == 5
  vec4 o = vec4(0); for (int i = 0; i < 9; i++) { float f = float(i); vec2 at = i == 0 ? vec2(.04, -.02) : vec2(h1(f) * 1.1 - .55, h1(f + 30.) * 1.7 - 1.05); float R = i == 0 ? .34 : .03 + .12 * pow(h1(f + 60.), 2.); vec2 p = rot(f * 2.) * (u - at) / R; float lump = 1. + .34 * (fbm(normalize(p + 1e-4) * 1.5 + f * 3. + 20.) - .5); vec3 q = ball(p / max(lump, length(p) + .001)); vec3 g = q * 2.6 + f * 7.; float e = .1; float h = fbm3(g); vec3 gr = vec3(fbm3(g + vec3(e, 0, 0)), fbm3(g + vec3(0, e, 0)), fbm3(g + vec3(0, 0, e))) - h; float cr = 0.; for (int k = 0; k < 5; k++) { vec2 cc = vec2(h1(f * 9. + float(k)) - .5, h1(f * 11. + float(k) + 3.) - .5) * 1.4; float cd = length(p - cc) / (.13 + .16 * h1(float(k) + f)); vec2 dir = normalize(p - cc + 1e-4); gr.xy += dir * smoothstep(1.15, .85, cd) * smoothstep(.2, .9, cd) * .06; cr += smoothstep(1., .6, cd) * .25; } vec3 n = normalize(q - gr * 5.); vec3 l = normalize(vec3(rot(f * 2.) * vec2(-.6, .6), .45)); float d = sat(dot(n, l)); vec3 c = mix(C0, C1, h) * (1. - cr) * (d * 1.5 + .03) + mix(C2, C5, .5) * pow(1. - q.z, 3.) * sat(dot(n, vec3(-l.xy, .2)) + .3) * .5; float a = aa((length(p) - lump) * R); if (i > 6) c *= .3; o.rgb = mix(o.rgb, c, a * (i == 0 ? 1. : 1. - 0. * o.a)); o.a = max(o.a, a); } return o;
#else
  float g = 0.; vec3 c = vec3(0); for (int i = 0; i < 4; i++) { float f = float(i); float l = .1 - f * .24 + .13 * sin(u.x * (3.2 + f) + f * 2.2 + S) + .025 * sin(u.x * 9. + f); float d = u.y - l; float rip = .5 + .5 * sin(d * 150. + sin(u.x * 11. + f) * 4.); vec3 b = mix(C0, C1, exp(d * 9.)) * (1.05 - f * .22) * (.86 + .14 * rip); b += C2 * exp(d * 70.) * .28; float m = aa(d); c = mix(c, b, m); g = max(g, m); } return vec4(c, g);
#endif
}
