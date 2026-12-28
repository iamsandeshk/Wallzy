// A whole figure. A: pose (0 stand, 1 fists on hips, 2 flying up, 3 landing, 4 drifting), kind (0 hero, 1 astronaut), cape, facing. B: ground, size, height, backdrop
// C0 suit, C1 trim and cape, C2 glow, C3 sky top, C4 sky bottom, C5 light in the sky
vec3 shoulder, hip, el[2], ha[2], kn[2], fo[2], headAt;
void pose() {
  shoulder = vec3(.2, .52, 0); hip = vec3(.09, 0, 0); headAt = vec3(0, .78, .01);
  el[0] = vec3(.29, .27, -.03); el[1] = vec3(-.29, .27, -.03); ha[0] = vec3(.31, .02, .05); ha[1] = vec3(-.31, .02, .05);
  kn[0] = vec3(.14, -.44, .02); kn[1] = vec3(-.14, -.44, .02); fo[0] = vec3(.18, -.9, 0); fo[1] = vec3(-.18, -.9, 0);
  if (A.x > .5 && A.x < 1.5) { el[0] = vec3(.42, .28, -.05); el[1] = vec3(-.42, .28, -.05); ha[0] = vec3(.2, .08, .05); ha[1] = vec3(-.2, .08, .05); }
  if (A.x > 1.5 && A.x < 2.5) { el[0] = vec3(.25, .82, .02); ha[0] = vec3(.2, 1.12, .06); el[1] = vec3(-.3, .28, -.04); ha[1] = vec3(-.22, .06, .08);
    kn[0] = vec3(.1, -.42, .1); fo[0] = vec3(.1, -.82, -.12); kn[1] = vec3(-.09, -.46, 0); fo[1] = vec3(-.08, -.95, -.04); headAt = vec3(.0, .78, .03); }
  if (A.x > 2.5 && A.x < 3.5) { headAt = vec3(0, .7, .1); el[0] = vec3(.33, .25, .12); ha[0] = vec3(.17, -.16, .3); el[1] = vec3(-.46, .5, -.18); ha[1] = vec3(-.72, .66, -.24);
    kn[0] = vec3(.3, -.06, .3); fo[0] = vec3(.28, -.46, .22); kn[1] = vec3(-.2, -.42, .14); fo[1] = vec3(-.26, -.44, -.28); }
  if (A.x > 3.5) { el[0] = vec3(.42, .4, .12); ha[0] = vec3(.58, .62, .2); el[1] = vec3(-.4, .3, .1); ha[1] = vec3(-.52, .1, .26); kn[0] = vec3(.17, -.38, .2); fo[0] = vec3(.2, -.72, -.04); kn[1] = vec3(-.15, -.4, .08); fo[1] = vec3(-.24, -.76, -.14); }
}
vec2 map(vec3 p) {
  vec2 r; float fat = A.y;
  vec3 g = p;
  p.y -= B.z; p /= B.y; float ang = A.w; p.xz = rot(ang) * p.xz; if (A.x > 3.5) p.xy = rot(.35) * p.xy;
  vec3 q = vec3(abs(p.x), p.yz);
  float t = ell(q - vec3(.0, .42, 0), vec3(.2 + fat * .05, .19, .125 + fat * .05)); t = smin(t, ell(q - vec3(.09, .46, .06), vec3(.11, .085, .075)), .05);
  t = smin(t, cap(p, vec3(0, .32, 0), vec3(0, .03, 0), .125 + fat * .05, .115 + fat * .06), .1); t = smin(t, ell(p - vec3(0, -.03, 0), vec3(.155 + fat * .03, .1, .115 + fat * .03)), .07);
  t = smin(t, cap(q, vec3(.04, .62, -.02), vec3(.17, .54, -.01), .05, .07), .05);
  float limb = 1e3, glove = 1e3, boot = 1e3;
  for (int i = 0; i < 2; i++) { float s = i == 0 ? 1. : -1.; vec3 sh = shoulder * vec3(s, 1, 1), hi = hip * vec3(s, 1, 1);
    float k = 1. + fat * .45;
    float a = sph(p - sh, .083 * k); a = smin(a, cap(p, sh, el[i], .068 * k, .05 * k), .04); a = smin(a, cap(p, el[i], ha[i], .055 * k, .037 * k), .03);
    limb = min(limb, a); vec3 d = normalize(ha[i] - el[i]);
    glove = min(glove, cap(p, mix(el[i], ha[i], .5), ha[i] , .062 * k, .05 * k)); glove = smin(glove, sph(p - ha[i] - d * .035, .055 * k), .03);
    float l = cap(p, hi, kn[i], .1 * k, .065 * k); l = smin(l, cap(p, kn[i], fo[i], .073 * k, .045 * k), .04); limb = min(limb, l);
    vec3 dl = normalize(fo[i] - kn[i]); boot = min(boot, cap(p, mix(kn[i], fo[i], .45), fo[i], .082 * k, .056 * k)); boot = smin(boot, cap(p, fo[i], fo[i] + normalize(vec3(s * .2, -.15, 1) + dl * .35) * .13, .052 * k, .04 * k), .04); }
  t = smin(t, limb, .035); r = vec2(t, 1);
  r = mn(r, vec2(glove, 2)); r = mn(r, vec2(boot, 2));
  r = mn(r, vec2(max(abs(p.y - .02) - .025, t - .012), 2));
  r = mn(r, vec2(cap(p, vec3(0, .6, 0), headAt - vec3(0, .05, 0), .055, .055), 1));
  vec3 h = p - headAt;
  if (fat < .5) {
    float head = ell(h, vec3(.085, .115, .1)); head = smin(head, ell(h - vec3(0, -.05, .02), vec3(.062, .07, .075)), .04);
    r = mn(r, vec2(head, 1)); r = mn(r, vec2(max(head - .004, abs(h.y - .012 - abs(h.x) * .2) - .014 - step(h.z, 0.)), h.z > 0. ? 3. : 1.));
    vec3 e = p - vec3(0, .46, .125); r = mn(r, vec2(max(abs(e.x) * .8 + abs(e.y) - .05, abs(e.z) - .05), 3));
  } else {
    r = mn(r, vec2(ell(h, vec3(.17, .175, .175)), 1)); r = mn(r, vec2(ell(h - vec3(0, .0, .045), vec3(.148, .13, .15)), 6));
    r = mn(r, vec2(tor((h + vec3(0, .15, 0)), .12, .03), 2)); r = mn(r, vec2(box(p - vec3(0, .36, -.23), vec3(.19, .27, .1), .05), 1));
    r = mn(r, vec2(box(p - vec3(0, .34, .185), vec3(.1, .07, .03), .015), 2)); r = mn(r, vec2(box(p - vec3(-.04, .35, .215), vec3(.03, .015, .01), .004), 3));
    r = mn(r, vec2(cap(q, vec3(.13, .25, .14), vec3(.17, .3, -.2), .022, .022), 5));
  }
  if (A.z > .5) {
    // A cape: a thin sheet hung from the shoulders, folding more the further it falls.
    float dn = sat((.6 - p.y) / 1.45), wind = A.z - 1.;
    vec3 c = p; c.x -= wind * dn * dn * .7; float half_ = .17 + .36 * dn + .05 * sin(p.y * 5.);
    float z = -.1 - .085 * sat(dn * 9.) - .06 * dn - .22 * dn * dn * (1. + wind) + (.012 + .06 * dn) * sin(c.x * (30. - 12. * dn) + p.y * 3. + S) + .05 * dn * sin(c.x * 9. + p.y * 6.);
    if (A.x > 1.5 && A.x < 3.5) z -= .15 * dn + .1 * sin(p.y * 6.) * dn;
    float sheet = max(abs(p.z - z) - .006, max(abs(c.x) - half_, max(p.y - .58, -(p.y + .78 + .05 * sin(c.x * 14.))))) * .45;
    r = mn(r, vec2(sheet, 4)); r = mn(r, vec2(cap(q, vec3(.02, .6, -.07), vec3(.17, .57, -.04), .03, .035), 4));
  }
  r.x *= B.y;
  if (B.x > .5) {
    float gr;
    if (B.x < 1.5) { float y = -.87 + .2 * abs(n2(g.xz * 2.6 + 4.) - .5) + .13 * abs(n2(g.xz * 6. + 1.) - .5) + .03 * n2(g.xz * 19.) - .62 * smoothstep(.3, 1.5, length(g.xz)); gr = (g.y - y) * .55; }  // a rocky summit
    else gr = min(box(g - vec3(0, -1.62, 0), vec3(.62, .75, .5), .02), box(g - vec3(0, -.9, 0), vec3(.66, .035, .54), .01));                           // a roof
    r = mn(r, vec2(gr, 7));
  }
  return r;
}
Mat look(float id, vec3 p, vec3 n) {
  float weave = .85 + .3 * n3(p * 160.);
  if (id < 1.5) return Mat(C0 * weave, A.y > .5 ? 0. : .35, A.y > .5 ? .7 : .42, vec3(0));
  if (id < 2.5) return Mat(C1 * weave, .3, .4, vec3(0));
  if (id < 3.5) return Mat(vec3(0), 0., .2, C2 * 3.);
  if (id < 4.5) return Mat(C1 * 1.1, 0., .7, vec3(0));
  if (id < 5.5) return Mat(vec3(.05), 0., .5, vec3(0));
  if (id < 6.5) return Mat(vec3(.9, .55, .2) * .6, 1., .04, C2 * .1);
  return Mat(vec3(.045, .05, .07) * (.3 + fbm3(p * 5.)) * .8, 0., .95, vec3(0));
}
Eye eye() { return Eye(vec3(0, -.25, 5.2), vec3(0, .0, 0), 2.35); }
float skyline(vec2 u, float k, float base, float amp) { float x = u.x * k, i = floor(x); float h = base + amp * h1(i + k); float w = fract(x); return u.y - h + step(.86, w) * .09; }
vec3 bg(vec2 u) {
  vec3 top = pow(C3, vec3(1. / 2.2)), c = mix(C4, top, sat(u.y * .55 + .5)); vec2 q = u - vec2(.06, .2);
  if (B.w < .5) { // city at dusk
    c += C5 * exp(-length(q) * 2.6) * .7; c += stars(u, .12) * sat(u.y);
    for (int l = 0; l < 4; l++) { float f = float(l), s = skyline(u + f * .13, 13. - f * 2.2, -.25 - f * .13, .42 - f * .03); vec3 b = mix(C4 * .9 + C5 * .15, top * .22, f / 3.4);
      vec2 g = fract(u * vec2(90. - f * 14., 60. - f * 9.)), i = floor(u * vec2(90. - f * 14., 60. - f * 9.)); float on = step(.8, h2(i + f * 9.)) * step(.35, g.x) * step(.4, g.y);
      c = mix(c, b + vec3(1, .78, .45) * on * (.25 + .12 * f), aa(s)); }
  } else if (B.w < 1.5) { // a moon through cloud
    float d = length(u - vec2(0, .28)); vec3 m = C5 * (.75 + .35 * fbm(u * 9.)); c += C5 * exp(-max(d - .4, 0.) * 5.) * .4; c = mix(c, m, aa(d - .4));
    float cl = smoothstep(.42, .8, fbm(u * vec2(2.2, 6.) + S)); c = mix(c, C4 * .8, cl * .75);
  } else if (B.w < 2.5) { // speed
    vec2 v = u - vec2(.05, .9); float a = atan(v.x, -v.y), l = n2(vec2(a * 60., S)) * n2(vec2(a * 23., 3.)); c += C5 * pow(l, 2.) * 1.3 * smoothstep(.0, .9, length(v)); c += C5 * exp(-length(v) * 1.8) * .9;
  } else if (B.w < 3.5) { // storm
    float f = fbm(u * vec2(1.8, 3.4) + S); c = c * (.4 + 1.1 * f) + C5 * pow(f, 5.) * 2.; float x = .12 + (fbm(vec2(u.y * 3.2, S)) - .5) * .5 + (n2(vec2(u.y * 22., 2.)) - .5) * .05; float d = abs(u.x - x);
    c += C5 * (exp(-d * 260.) * 1.6 + exp(-d * 16.) * .45) * smoothstep(-.5, .1, u.y);
  } else { // deep space with a planet's limb
    c += stars(u, .3); c += C5 * pow(fbm(u * 1.7 + S), 3.) * 1.6; float d = length(u - vec2(-.25, -1.5)) - .95; float at = exp(-abs(d) * 14.);
    vec3 land = mix(C5 * .5, vec3(.85, .92, 1.), smoothstep(.45, .7, fbm(u * vec2(4, 9) + 3.))) * sat(.35 - d * 2.2); c = mix(c, land * .8, aa(d)); c += C5 * at * .8;
  }
  return c * (1. - .35 * dot(u * vec2(.9, .55), u * vec2(.9, .55)));
}
vec4 fg(vec2 u) { pose(); vec4 c = render(u); c.rgb = film(c.rgb); if (c.a > 0. && hitId > 6.5) { float k = smoothstep(5.2, 8., hitT); c.rgb = mix(c.rgb, bg(u), k); c.a *= 1. - smoothstep(6.5, 9., hitT); } if (B.x > .5) c.rgb *= smoothstep(-1.3, -.5, u.y); return c; }
