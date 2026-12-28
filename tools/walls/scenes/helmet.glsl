// A masked hero from the chest up. A: visor style, crest, jaw vents, turn. B: hood, wear, emblem, rain
// C0 armour, C1 second armour, C2 glow, C3 sky top, C4 sky bottom, C5 sky glow
float side(vec3 p) { return abs(p.x); }
float skull(vec3 p) {
  float d = ell(p - vec3(0, .06, -.03), vec3(.215, .265, .245));
  d = smin(d, ell(p - vec3(0, -.12, .05), vec3(.145, .165, .165)), .12);      // jaw
  return d;
}
vec2 map(vec3 p) {
  vec3 w = p; float turn = A.w * smoothstep(-.45, -.2, p.y); p.xz = rot(turn) * p.xz;
  vec3 q = vec3(abs(p.x), p.yz), b = vec3(abs(w.x), w.yz);
  float head = skull(p), front = p.z;
  vec2 r = vec2(1e3, 0);
  if (B.x < .5) {
    float shell = head;
    // Panel lines: brow, cheeks and centre ridge.
    float seam = min(abs(q.y - .02 - q.x * .35 - .0) , abs(q.x - .125 - (q.y + .1) * .25));
    shell += .007 * smoothstep(.008, .002, seam) * smoothstep(-.02, .05, front);
    shell = smin(shell, cap(p, vec3(0, .33, -.1), vec3(0, .08, .215), .012, .02), .03 * step(.5, A.y) + .001);
    float vis;
    if (A.x < .5) vis = box(vec3(q.x, q.y - .015 - q.x * .28, front - .2), vec3(.155, .019 , .2), .01);        // swept slits
    else if (A.x < 1.5) vis = box(vec3(q.x, q.y - .02, front - .2), vec3(.2, .034, .2), .02);                    // one bar
    else if (A.x < 2.5) vis = min(box(vec3(q.x, q.y - .02, front - .2), vec3(.17, .02, .2), .01), box(vec3(q.x, q.y + .1, front - .2), vec3(.016, .12, .2), .01)); // T
    else vis = length(vec2(q.x - .085, q.y - .02) * vec2(1, 1.35)) - .05 + .02 * smoothstep(.0, .05, q.y - .02 - (q.x - .085) * .9);     // round eyes
    if (A.x > 2.5) vis = max(vis, -front);
    float inner = head + .02;
    shell = smax(shell, -vis, .012);
    r = vec2(shell, 1. + step(.0, -(q.x - .125 - (q.y + .1) * .25)) * step(q.y, .02 + q.x * .35) * step(0., front));
    r = mn(r, vec2(max(inner, vis - .01), 3));
    if (A.y > 1.5) { float fin = box(vec3(q.x - .205 - (q.y - .1) * .12, q.y - .12, p.z + .05 + (q.y - .1) * .3), vec3(.012, .16, .06), .01); r = mn(r, vec2(fin, 2)); }
    if (A.y > 2.5) { float fin = box(vec3(p.x, p.y - .3 + p.z * .3, p.z + .1), vec3(.013, .09, .24), .012); r = mn(r, vec2(fin, 2)); }
    if (A.z > .5) for (int i = 0; i < 3; i++) { float v = box(vec3(q.x - .055, q.y + .175 + float(i) * .032, front - .2), vec3(.035, .006, .1), .004); r.x = smax(r.x, -v, .006); }
    r = mn(r, vec2(cyl((q - vec3(.215, 0, -.03)).yxz, .055, .022, .008), 2));
  } else {
    // A cloth hood, open at the front, with only the eyes to be seen.
    float fold = .006 * sin(atan(p.y, p.x) * 14. + p.z * 10.) * smoothstep(.3, -.2, p.z);
    float hood = ell(p - vec3(0, .07, -.03), vec3(.265 , .335, .31)) + fold;
    hood = smin(hood, cap(p, vec3(0, .26, -.1), vec3(0, .36, .12), .09, .03), .16);
    hood = smin(hood, ell(w - vec3(0, -.33, -.05), vec3(.33, .16, .26)), .14);
    float open = ell(p - vec3(0, -.015, .27), vec3(.165 , .235, .3));
    r = vec2(smax(hood, -open, .03), 4);
    r = mn(r, vec2(head + .035, 5));
    float eyes = ell(vec3(rot(-.32) * (q.xy - vec2(.068, .015)), p.z - .178), vec3(.043, .013, .03)); r = mn(r, vec2(eyes, 3));
  }
  // Neck, shoulders and chest
  float neck = cyl(w + vec3(0, .33, .03), .125, .12, .03) + .004 * sin(w.y * 150.);
  float chest = box(w - vec3(0, -.76, -.03), vec3(.36 - .22 * sat(-w.y - .72), .27, .1), .1); chest = smin(chest, ell(b - vec3(.17, -.64, .075), vec3(.2, .125, .085)), .09);
  float trap = cap(b, vec3(.08, -.36, -.06), vec3(.36, -.5, -.05), .1, .11); chest = smin(chest, trap, .08);
  float plate = min(abs(b.x - .02), abs(b.y + .84 + b.x * .3)); chest += .007 * smoothstep(.007, .001, plate);
  r = mn(r, vec2(neck, 5));
  float cape = B.x; r = mn(r, vec2(chest, cape > .5 ? 4. : 1.));
  float belly = box(w - vec3(0, -1.35, -.03), vec3(.25 - .06 * sat(-w.y - .95), .5, .07), .09); belly += .009 * smoothstep(.009, .002, min(abs(mod(w.y + .04, .17) - .085), abs(b.x - .13))); r = mn(r, vec2(belly, cape > .5 ? 4. : 5.));
  vec3 s = b - vec3(.47, -.57, -.03); s.xy = rot(.35) * s.xy;
  float pad = ell(s, vec3(.2, .165, .2)); pad = smax(pad, -(s.y + .07), .02); float pad2 = smax(ell(s - vec3(.02, -.07, 0), vec3(.19, .17, .19)), -(s.y + .15), .02);
  r = mn(r, vec2(pad + .006 * smoothstep(.01, .003, abs(s.y - .02)), 2)); r = mn(r, vec2(pad2, 1));
  r = mn(r, vec2(cap(b, vec3(.52, -.6, -.03), vec3(.62, -1.2, 0), .13, .1), 5));
  if (B.z > .5) {
    vec3 e = w - vec3(0, -.66, .245); e.yz = rot(.18) * e.yz; vec2 g = e.xy; float d2;
    if (B.z < 1.5) d2 = length(g) - .06; else if (B.z < 2.5) d2 = max(abs(g.x) * .86 + g.y * .5, -g.y) - .045; else d2 = abs(g.x) * .8 + abs(g.y) - .075;
    float em = max(d2, abs(e.z) - .04); r = mn(r, vec2(max(abs(d2) - .013, abs(e.z) - .045), 2)); r = mn(r, vec2(em, 3));
  }
  return r;
}
Mat look(float id, vec3 p, vec3 n) {
  float worn = smoothstep(.55, .75, fbm3(p * 9.)) * B.y, scratch = smoothstep(.62, .7, n3(p * vec3(60, 8, 60))) * B.y;
  if (id < 1.5) return Mat(mix(C0, vec3(.18), worn), .75, .28 + .3 * worn + .1 * scratch, vec3(0));
  if (id < 2.5) return Mat(mix(C1, vec3(.12), worn), .9, .22 + .3 * worn, vec3(0));
  if (id < 3.5) return Mat(vec3(.02), 0., .1, C2 * 3.2);
  if (id < 4.5) return Mat(C0 * (.75 + .5 * n3(p * 90.)), 0., .85, vec3(0));
  return Mat(vec3(.018), .2, .5, vec3(0));
}
Eye eye() { return Eye(vec3(0, -.28, 3.), vec3(0, -.17, 0), 2.5); }
vec3 bg(vec2 u) {
  vec3 c = mix(C4, pow(C3, vec3(1. / 2.2)), sat(u.y * .5 + .55)); vec2 q = u - vec2(0, .12);
  c += C5 * exp(-dot(q, q) * 5.) * .75;
  c *= .72 + .5 * fbm(u * 2.4 + vec2(0, S));
  float ray = pow(n2(vec2(atan(q.x, q.y) * 7., S)), 3.); c += C5 * ray * .22 * exp(-length(q) * 1.6);
  if (B.w > .5) { vec2 r = rot(.12) * u; float l = n2(vec2(r.x * 260., r.y * 5. + h1(floor(r.x * 260.)) * 40.)); c += vec3(.35) * smoothstep(.86, 1., l); }
  return c;
}
vec4 fg(vec2 u) { vec4 c = render(u); c.rgb = film(c.rgb); c.rgb *= smoothstep(-1.25, -.35, u.y) * .85 + .15;
  if (B.w > .5) { vec2 r = rot(.12) * u; c.rgb += .12 * smoothstep(.88, 1., n2(vec2(r.x * 200., r.y * 4. + h1(floor(r.x * 200.)) * 40.))); }
  return c; }
