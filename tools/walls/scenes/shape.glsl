// Sculptural forms for the grain, dot-matrix and glass sets. A.x: 0 sphere pair, 1 torus knot, 2 ripples, 3 petals, 4 stacked discs, 5 ribbon, 6 blob, 7 head, 8 columns, 9 heart, 10 hand-sized cubes, 11 shell. A.y turn, A.z tilt, A.w gloss. B: height, size, backdrop, glow
// C0 and C1 the form's two colours, C2 its glow, C3 to C5 the backdrop
vec2 map(vec3 p) {
  p.y -= B.x; p /= B.y; p.yz = rot(A.z) * p.yz; p.xz = rot(A.y) * p.xz; float d = 1e3; float l = length(p);
#if KIND == 0
  d = min(sph(p - vec3(-.02, -.02, 0), .42), min(sph(p - vec3(.3, .42, .22), .13), sph(p - vec3(-.36, -.5, .25), .19)));
#elif KIND == 1
  float a = atan(p.z, p.x), r = length(p.xz) - .42; vec2 q = vec2(r, p.y); q = rot(a * 1.5) * q; q.x = abs(q.x); d = (length(q - vec2(.17, 0)) - .105) * .6;
#elif KIND == 2
  float r = length(p.xz - vec2(.0, .1)); d = (p.y - .11 * sin(r * 13. - 1.) * exp(-r * 1.1)) * .45; d = max(d, r - 4.);
#elif KIND == 3
  for (int k = 0; k < 4; k++) { float f = float(k); vec3 q = p; q.y += .16 - f * .05; float n = 9. - f * 1.; q.xz = rot(f * .37) * q.xz; vec2 s = spin(q.xz, n); float R = .62 - f * .13, tilt = .25 + f * .3; vec3 b = vec3(s.x - R * .5, q.y, s.y); b.xy = rot(tilt) * b.xy; b.y -= .55 * b.x * b.x - .5 * b.z * b.z; d = smin(d, ell(b, vec3(R * .52, .022, .15 - f * .018)) * .7, .015); } d = smin(d, sph(p + vec3(0, .02, 0), .085), .03);
#elif KIND == 4
  for (int k = 0; k < 7; k++) { float f = float(k); vec3 q = p - vec3(.07 * sin(f * 1.3), -.72 + f * .235, .05 * cos(f * 2.1)); d = min(d, cyl(q, .44 - .1 * abs(sin(f * 1.9)), .085, .08)); }
#elif KIND == 5
  float y = p.y; vec2 q = rot(y * 3.4) * p.xz; d = box(vec3(q.x, 0, q.y), vec3(.36 + .06 * sin(y * 2.), .1, .035), .034); d = smax(d, abs(y) - 1.05, .05) * .55;
#elif KIND == 6
  d = l - .5; d += .1 * sin(p.x * 5.2 + S) * sin(p.y * 4.6 + 1.) * sin(p.z * 5. + 2.) + .045 * sin(p.x * 9. + p.y * 7. + S); d *= .6;
#elif KIND == 7
  { vec3 q = vec3(abs(p.x), p.yz); d = ell(p - vec3(0, .16, -.05), vec3(.31, .37, .37)); d = smin(d, ell(p - vec3(0, -.09, .07), vec3(.215, .31, .26)), .14); d = smin(d, cap(p, vec3(0, .12, .33), vec3(0, -.055, .43), .025, .045), .07); d = smin(d, ell(q - vec3(.115, .125, .295), vec3(.1, .035, .05)), .06); d = smax(d, -ell(q - vec3(.112, .05, .375), vec3(.075, .045, .06)), .06); d = smin(d, ell(q - vec3(.11, .045, .285), vec3(.055, .032, .045)), .015); d = smin(d, ell(p - vec3(0, -.15, .325), vec3(.085, .022, .04)), .035); d = smin(d, ell(p - vec3(0, -.195, .315), vec3(.07, .026, .04)), .03); d = smin(d, ell(p - vec3(0, -.32, .25), vec3(.08, .06, .07)), .08); d = smin(d, ell(q - vec3(.16, -.03, .23), vec3(.07, .07, .07)), .09); d = smin(d, ell(q - vec3(.31, .02, -.03), vec3(.035, .1, .06)), .03); d = smin(d, cap(p, vec3(0, -.2, -.08), vec3(0, -.75, -.12), .155, .17), .1); d = smin(d, ell(p - vec3(0, -.98, -.1), vec3(.62, .25, .26)), .2); d *= .85; }
#elif KIND == 8
  { vec2 g = p.xz * 6.; vec2 i = clamp(floor(g + .5), -3., 3.); for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) { vec2 c = clamp(i + vec2(a, b), -3., 3.); float h = .12 + .85 * h2(c + 40.) * exp(-dot(c, c) * .09) ; d = min(d, box(p - vec3(c.x / 6., -.75 + h, c.y / 6.), vec3(.076, h, .076), .02)); } d *= .5; }
#elif KIND == 9
  { vec3 q = vec3(abs(p.x), p.y * 1.02 - .02, p.z * 1.35); float h = length(vec3(q.x, q.y - q.x * .72 + .1 * q.x * q.x, q.z)) - .46; d = h * .6; d = smax(d, -10., .1); }
#elif KIND == 10
  { for (int k = 0; k < 9; k++) { float f = float(k); vec3 o = vec3(h1(f) - .5, (h1(f + 20.) - .5) * 1.5, (h1(f + 40.) - .5) * .7) * vec3(.95, 1, 1); vec3 q = p - o; q.xy = rot(f * 1.3) * q.xy; q.xz = rot(f * 2.1) * q.xz; float s = .1 + .11 * h1(f + 60.); d = min(d, box(q, vec3(s), s * .22)); } }
#else
  { vec3 q = p; float a = atan(q.y, q.x), r = length(q.xy); float b = .285; for (int k = -3; k <= 2; k++) { float th = a + 2. * PI * float(k); float R = .4 * exp(b * th * .55); float t = R * .33; d = min(d, length(vec2(r - R * .82, q.z)) - t + .012 * cos(th * 22.) * R); } d = max(d, l - .95) * .55; }
#endif
  d *= B.y; return vec2(d, 1); }
Mat look(float id, vec3 p, vec3 n) { float k = sat(.5 + n.y * .55 + (p.y - B.x) * .35 + n.x * .15); vec3 c = mix(C1, C0, smoothstep(.1, .9, k)); return Mat(c, 0., mix(.95, .12, A.w), C2 * B.w * pow(1. - sat(n.z), 2.)); }
Eye eye() { return Eye(vec3(0, KIND == 2 || KIND == 8 ? 1.9 : 0., 4.6), vec3(0, KIND == 2 ? -.35 : KIND == 8 ? -.1 : 0., 0), 2.45); }
vec3 bg(vec2 u) { vec3 a = pow(C3, vec3(1. / 2.2)); vec3 c = mix(C4, a, smoothstep(-.9, .8, u.y + .25 * sin(u.x * 2.5 + S)));
  if (B.z < .5) c = mix(c, C5, exp(-dot(u - vec2(-.1, .25), u - vec2(-.1, .25)) * 4.) * .8);
  else if (B.z < 1.5) c = mix(c, C5, smoothstep(.02, -.25, length(u - vec2(.08, .28)) - .42));            // a soft sun
  else if (B.z < 2.5) c = mix(c, C5, aa(length(u - vec2(.0, .2)) - .36) * sat(1. - (u.y - .1) * 1.1));        // a hard disc
  else { float d = abs(length(u - vec2(0, .1)) - .4 ); c += C5 * exp(-d * 9.) * .8; }
  return c; }
vec4 fg(vec2 u) { vec4 c = render(u); c.rgb = film(c.rgb * .8); if (KIND == 2 && c.a > 0.) { float k = smoothstep(5.2, 7.6, hitT); c.a *= 1. - k; } return c; }
