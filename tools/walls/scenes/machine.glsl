// Machines. A.x picks one: 0 gears, 1 turbine, 2 lens, 3 robot, 4 walker, 5 reactor, 6 gyroscope, 8 watch, 9 rocket engine. A.yzw: turn, tilt, detail. B: height, size, backdrop, wear
// C0 body, C1 second metal, C2 glow, C3 top, C4 bottom, C5 light behind
float gear(vec3 p, float r, float n, float h, float a) {
  p.xy = rot(a) * p.xy; vec2 q = spin(p.xy, n); float tooth = 2. * PI * r / n * .26;
  float d = length(p.xy) - r; d = min(d, box2(q - vec2(r + .03, 0), vec2(.045, tooth * (1.15 - (q.x - r) * 5.)), .006));
  d = max(d, -(length(p.xy) - r * .8)); vec2 s = spin(p.xy, 5.); d = min(d, box2(s - vec2(r * .5, 0), vec2(r * .36, r * .075), .01)); d = min(d, length(p.xy) - r * .27); d = max(d, -(length(p.xy) - r * .12));
  vec2 w = vec2(d, abs(p.z) - h); return min(max(w.x, w.y), 0.) + length(max(w, 0.)) - .006; }
vec2 gears(vec3 p) {
  vec2 r = vec2(1e3, 0);
  r = mn(r, vec2(gear(p - vec3(-.08, .12, 0), .5, 30., .05, .03), 1));
  r = mn(r, vec2(gear(p - vec3(.42, -.35, .04), .22, 13., .06, .12), 2));
  r = mn(r, vec2(gear(p - vec3(-.42, -.52, -.02), .3, 18., .05, .1), 2));
  r = mn(r, vec2(gear(p - vec3(.12, -.86, .03), .32, 19., .05, .05), 1));
  r = mn(r, vec2(gear(p - vec3(.36, .42, .1), .17, 10., .04, .2), 2));
  r = mn(r, vec2(gear(p - vec3(-.3, -1.25, .05), .2, 12., .05, .2), 2));
  for (int i = 0; i < 5; i++) { vec2 c = i == 0 ? vec2(-.08, .12) : i == 1 ? vec2(.42, -.35) : i == 2 ? vec2(-.42, -.52) : i == 3 ? vec2(.12, -.86) : vec2(.36, .42);
    r = mn(r, vec2(cyl((p - vec3(c, .06)).xzy, .035, .11, .01), 3)); r = mn(r, vec2(sph(p - vec3(c, .165), .022), 6)); }
  float plate = box(p - vec3(0, -.6, -.16), vec3(.62, 1.1, .035), .02); vec2 g = p.xy - vec2(-.08, .12); plate = max(plate, -(length(g) - .3) ); r = mn(r, vec2(plate, 4));
  return r; }
vec2 turbine(vec3 p) {
  float l = length(p.xy); vec2 r = vec2(1e3, 0);
  vec2 q = p.xy; float n = 22.; q = rot(p.z * 1.6 + l * .55) * q; vec2 s = spin(q, n);
  float blade = max(box(vec3(s.x - .4, s.y, p.z - .02), vec3(.33, .009, .085), .006), l - .69) * .6; r = vec2(blade, 1);
  vec2 q2 = rot(-p.z * 1.4 - l * .4 + .1) * p.xy; s = spin(q2, 30.); r = mn(r, vec2(max(box(vec3(s.x - .4, s.y, p.z + .22), vec3(.33, .008, .06), .004), l - .69) * .6, 4));
  float cone = ell(p - vec3(0, 0, .02), vec3(.17, .17, .27)); r = mn(r, vec2(cone, 2));
  float sp = abs(fract(atan(p.y, p.x) / 2. / PI + l * 3.) - .5) - .44; if (cone < .02 && sp > 0.) r = mn(r, vec2(cone - .0015, 6));
  float shell = max(abs(l - .76) - .05, abs(p.z + .05) - .3) - .02; r = mn(r, vec2(shell, 2)); r = mn(r, vec2(tor((p - vec3(0, 0, .27)).xzy, .76, .068), 2));
  vec2 b = spin(p.xy, 26.); r = mn(r, vec2(length(vec3(b.x - .775, b.y, p.z - .335)) - .011, 4)); r = mn(r, vec2(max(abs(p.z + .36) - .004, l - .72), 6)); return r; }
vec2 lens(vec3 p) {
  float l = length(p.xy); vec2 r = vec2(max(abs(l - .64) - .1, abs(p.z + .1) - .34) - .015, 4);
  vec2 k = spin(p.xy, 90.); if (p.z < .1 && p.z > -.3) r.x = min(r.x, max(box2(k - vec2(.755, 0), vec2(.014, .013), .004), abs(p.z + .1) - .17));
  for (int i = 0; i < 4; i++) { float f = float(i); r = mn(r, vec2(max(abs(l - .52 + f * .075) - .034, abs(p.z - .13 + f * .085) - .05) - .006, i == 0 ? 2 : 4)); }
  r = mn(r, vec2(tor((p - vec3(0, 0, .235)).xzy, .565, .009), 6));
  float g = max(sph(p - vec3(0, 0, -.92), 1.), l - .47); r = mn(r, vec2(g, 7));
  return r; }
vec2 robot(vec3 p) {
  vec3 q = vec3(abs(p.x), p.yz); vec2 r;
  float head = box(p - vec3(0, .12, 0), vec3(.33, .27, .27), .12); head = smax(head, -box(p - vec3(0, .14, .3), vec3(.262, .165, .08), .07), .015); r = vec2(head, 1);
  r = mn(r, vec2(box(p - vec3(0, .14, .2), vec3(.262, .165, .035), .06), 5));
  float eye = A.w < .5 ? length(q.xy - vec2(.12, .15)) - .058 : A.w < 1.5 ? box2(q.xy - vec2(.12, .15), vec2(.05, .075), .035) : max(length(q.xy - vec2(.12, .12)) - .066, -(length(q.xy - vec2(.12, .085)) - .062));
  r = mn(r, vec2(max(eye, abs(p.z - .235) - .008), 6)); if (A.w > .5) r = mn(r, vec2(max(max(abs(length(p.xy - vec2(0, .07)) - .06) - .008, p.y - .04), abs(p.z - .235) - .008), 6));
  r = mn(r, vec2(cyl((q - vec3(.36, .13, 0)).yxz, .105, .05, .02), 2)); r = mn(r, vec2(cyl((q - vec3(.41, .13, 0)).yxz, .065, .02, .01), 6));
  r = mn(r, vec2(cap(q, vec3(.36, .2, 0), vec3(.4, .5, -.03), .012, .008), 2)); r = mn(r, vec2(sph(q - vec3(.4, .51, -.03), .026), 6));
  r = mn(r, vec2(cyl(p + vec3(0, .22, 0), .1, .09, .02) + .008 * sin(p.y * 130.), 4));
  float body = box(p - vec3(0, -.68, 0), vec3(.43 - .1 * sat(-p.y - .5), .4, .27), .14); body += .006 * smoothstep(.006, .001, min(abs(p.y + .62), abs(q.x - .27))); r = mn(r, vec2(body, 1));
  r = mn(r, vec2(box(p - vec3(0, -.52, .265), vec3(.2, .1, .02), .03), 5)); for (int i = 0; i < 3; i++) r = mn(r, vec2(max(length(p.xy - vec2(-.11 + .11 * float(i), -.52)) - .028, abs(p.z - .285) - .008), i == 0 ? 6 : 2));
  vec2 v = vec2(p.x, mod(p.y + .74, .045) - .022); if (p.y < -.72 && p.y > -.94) r.x = max(r.x, -max(box2(v, vec2(.15, .008), .004), abs(p.z - .27) - .02));
  r = mn(r, vec2(sph(q - vec3(.53, -.45, 0), .125), 2)); r = mn(r, vec2(cap(q, vec3(.56, -.5, 0), vec3(.63, -.92, .06), .055, .055) + .006 * sin(q.y * 100.), 4)); r = mn(r, vec2(box(q - vec3(.65, -1.12, .09), vec3(.09, .2, .1), .05), 1));
  r = mn(r, vec2(cap(q, vec3(.17, -1.05, 0), vec3(.18, -1.9, 0), .1, .1) + .006 * sin(q.y * 90.), 4));
  return r; }
vec2 walker(vec3 p) {
  vec3 q = vec3(abs(p.x), p.yz); vec2 r;
  float hull = box(p - vec3(0, .32, 0), vec3(.36 - .12 * sat((p.y - .3) * 2.5), .24, .34 - .1 * sat((p.y - .3) * 3.)), .05); hull += .008 * smoothstep(.007, .001, min(abs(q.x - .16), abs(p.y - .3))); r = vec2(hull, 1);
  r = mn(r, vec2(box(p - vec3(0, .4, .29), vec3(.15, .035, .07), .02), 6)); r = mn(r, vec2(box(q - vec3(.07, .2, .35), vec3(.035, .03, .05), .01), 4));
  r = mn(r, vec2(box(q - vec3(.45, .4, -.02), vec3(.09, .16, .27), .03), 2)); for (int i = 0; i < 3; i++) for (int j = 0; j < 2; j++) { vec2 c = vec2(.41 + .08 * float(j), .3 + .1 * float(i)); float t = max(length(q.xy - c) - .031, abs(p.z - .27) - .03); r.x = max(r.x, -t); }
  r = mn(r, vec2(cap(q, vec3(.1, .52, -.2), vec3(.12, .86, -.28), .01, .005), 4)); r = mn(r, vec2(cyl(p - vec3(0, .05, 0), .17, .07, .02), 4));
  vec3 a = vec3(.2, .0, 0), b = vec3(.34, -.38, .2), c = vec3(.31, -.82, -.14), d = vec3(.33, -1.12, .02);
  r = mn(r, vec2(cap(q, a, b, .085, .07), 1)); r = mn(r, vec2(cyl((q - b).yxz, .095, .09, .02), 2)); r = mn(r, vec2(cap(q, b, c, .055, .05), 4)); r = mn(r, vec2(cap(q, mix(b, c, .2) + vec3(0, 0, .05), mix(b, c, .85) + vec3(0, 0, .05), .05, .045), 1)); r = mn(r, vec2(cyl((q - c).yxz, .075, .075, .02), 2));
  r = mn(r, vec2(cap(q, c, d, .045, .05), 4)); r = mn(r, vec2(box(q - vec3(.33, -1.17, .1), vec3(.12, .045, .22), .03), 1)); r = mn(r, vec2(cap(q, a + vec3(.05, 0, -.12), b + vec3(0, .05, -.1), .018, .018), 2));
  float y = p.y + 1.21 + .02 * n2(p.xz * 9.); r = mn(r, vec2(y * .8, 5)); return r; }
vec2 reactor(vec3 p) {
  vec2 r = vec2(sph(p, .2 + .012 * sin(p.x * 40.) * sin(p.y * 40.) * sin(p.z * 40.)), 6);
  for (int i = 0; i < 3; i++) { float f = float(i); vec3 q = p; q.xy = rot(f * 1.05 + .3) * q.xy; q.yz = rot(.55 + f * .75) * q.yz; float R = .36 + f * .15; float a = atan(q.z, q.x);
    float d = max(abs(length(q.xz) - R) - .028, abs(q.y) - .05 - .012 * step(.0, sin(a * (12. + f * 6.)))) - .008; r = mn(r, vec2(d, i == 1 ? 1 : 2)); d = max(abs(length(q.xz) - R) - .034, abs(q.y) - .008); r = mn(r, vec2(d, 6)); }
  vec3 q = p; q.xz = abs(q.xz); r = mn(r, vec2(cyl(p + vec3(0, 1.02, 0), .34 + .08 * step(p.y, -1.), .24, .02), 4)); r = mn(r, vec2(cyl(p + vec3(0, .78, 0), .22, .06, .02), 1)); r = mn(r, vec2(cyl(p + vec3(0, 1.45, 0), .5, .2, .03), 1)); r = mn(r, vec2(cap(q, vec3(.2, -.8, .2), vec3(.42, -.52, .3), .022, .012), 2)); r = mn(r, vec2(tor(p + vec3(0, .8, 0), .235, .008), 6));
  return r; }
vec2 gyro(vec3 p) {
  vec2 r = vec2(sph(p, .19), 2); float eq = max(abs(p.y) - .012, length(p) - .2); r = mn(r, vec2(eq, 6));
  for (int i = 0; i < 5; i++) { float f = float(i); vec3 q = p; q.xz = rot(f * .7) * q.xz; q.xy = rot(f * .62 + .2) * q.xy; float R = .3 + f * .085; float a = atan(q.z, q.x); float notch = .004 * step(.6, cos(a * 60.));
    float d = max(abs(length(q.xz) - R) - .012 , abs(q.y) - .026 + notch) - .003; r = mn(r, vec2(d, mod(f, 2.) < .5 ? 1 : 2)); r = mn(r, vec2(sph(vec3(abs(q.x) - R, q.yz), .024), 3)); r = mn(r, vec2(sph(q - vec3(R * .7, 0, R * .714), .03), i == 2 ? 6 : 4)); }
  r = mn(r, vec2(cap(p, vec3(0, -.66, 0), vec3(0, -1.05, 0), .025, .035), 1)); r = mn(r, vec2(ell(p + vec3(0, .8, 0), vec3(.07, .05, .07)), 2)); r = mn(r, vec2(cyl(p + vec3(0, 1.1, 0), .2 + .1 * sat(-(p.y + 1.05) * 5.), .07, .02), 1)); r = mn(r, vec2(cyl(p + vec3(0, 1.5, 0), .42, .32, .02), 4)); return r; }
vec2 watch(vec3 p) {
  float l = length(p.xy); vec2 r = vec2(max(abs(l - .7) - .055, abs(p.z) - .1) - .02, 1); r = mn(r, vec2(tor((p - vec3(0, 0, .11)).xzy, .7, .035), 1)); vec2 k = spin(p.xy, 60.); r = mn(r, vec2(box(vec3(k.x - .615, k.y, p.z - .02), vec3(.022, .004, .01), .002), 2)); k = spin(p.xy, 12.); r = mn(r, vec2(box(vec3(k.x - .585, k.y, p.z - .03), vec3(.05, .011, .016), .003), 6));
  float pl = max(l - .64, abs(p.z + .1) - .02); pl = max(pl, -(length(p.xy - vec2(-.05, -.2)) - .27)); r = mn(r, vec2(pl, 4));
  r = mn(r, vec2(gear(p - vec3(-.05, -.2, -.08), .2, 26., .014, .1), 2)); r = mn(r, vec2(gear(p - vec3(.21, -.33, -.05), .11, 16., .014, .2), 1)); r = mn(r, vec2(gear(p - vec3(.2, .2, -.05), .17, 28., .014, 0.), 2)); r = mn(r, vec2(gear(p - vec3(-.22, .17, -.05), .2, 32., .014, 0.), 1)); r = mn(r, vec2(gear(p - vec3(0, .4, -.04), .1, 16., .014, .1), 2));
  float br = box(vec3(rot(.6) * (p.xy - vec2(.02, .02)), p.z + .02), vec3(.42, .05, .012), .03); r = mn(r, vec2(br, 1)); vec3 j = p; for (int i = 0; i < 6; i++) { float a = float(i) * 2.4; float R = .12 + .06 * float(i); r = mn(r, vec2(sph(p - vec3(cos(a) * R, sin(a) * R, .0), .018), 3)); }
  vec3 h = p - vec3(0, 0, .07); r = mn(r, vec2(cap(h, vec3(0), vec3(-.25, .17, 0), .014, .008), 6)); r = mn(r, vec2(cap(h, vec3(0), vec3(.27, .37, .01), .011, .005), 6)); r = mn(r, vec2(sph(h, .026), 2));
  vec3 q = vec3(abs(p.x), abs(p.y), p.z); r = mn(r, vec2(cap(q, vec3(.36, .64, 0), vec3(.31, .9, -.08), .07, .05), 1)); r = mn(r, vec2(box(vec3(p.x, abs(p.y) - 1.35, p.z + .1), vec3(.29, .5, .035), .03) + .004 * step(.5, fract(p.y * 8.)) , 5)); r = mn(r, vec2(cyl((p - vec3(.8, 0, 0)).yxz, .07, .05, .01) + .004 * sin(atan(p.y, p.z) * 24.), 1)); return r; }
vec2 nozzle(vec3 p) {
  vec2 r = vec2(1e3, 0); float y = p.y; float bell = .16 + .33 * pow(sat((.05 - y) / .95), .62); float l = length(p.xz); float a = atan(p.z, p.x);
  float d = max(abs(l - bell) - .016 - .006 * cos(a * 60.), max(y - .06, -y - .92)) * .6; r = vec2(d, 1); for (int i = 0; i < 5; i++) { float yy = -.15 - float(i) * .16; float R = .16 + .33 * pow((.05 - yy) / .95, .62); r = mn(r, vec2(tor(p - vec3(0, yy, 0), R + .02, .016), 2)); }
  r = mn(r, vec2(cyl(p - vec3(0, .18, 0), .2, .12, .03), 2)); r = mn(r, vec2(cyl(p - vec3(0, .36, 0), .3, .06, .02), 1)); r = mn(r, vec2(cyl(p - vec3(0, .56, 0), .4 - .25 * sat(p.y - .5), .14, .05), 4));
  vec3 q = p; q.xz = abs(q.xz); r = mn(r, vec2(cap(q, vec3(.27, .4, .12), vec3(.2, .02, .06), .03, .03), 2)); r = mn(r, vec2(sph(p - vec3(.33, .16, .1), .1), 1)); r = mn(r, vec2(tor((p - vec3(-.3, .1, .08)).xzy, .12, .03), 2)); r = mn(r, vec2(cap(p, vec3(.33, .16, .1), vec3(.18, -.12, .12), .035, .03), 2));
  float fl = ell(p + vec3(0, 1.25, 0), vec3(.36 - .1 * sat(-p.y - 1.), .72, .36 - .1 * sat(-p.y - 1.))); r = mn(r, vec2(max(fl, p.y + .8), 9)); return r; }
vec2 map(vec3 p) {
  p.y -= B.x; p /= B.y; p.yz = rot(A.z) * p.yz; p.xz = rot(A.y) * p.xz; vec2 r;
#if KIND == 0
  r = gears(p);
#elif KIND == 1
  r = turbine(p);
#elif KIND == 2
  r = lens(p);
#elif KIND == 3
  r = robot(p);
#elif KIND == 4
  r = walker(p);
#elif KIND == 5
  r = reactor(p);
#elif KIND == 6
  r = gyro(p);
#elif KIND == 8
  r = watch(p);
#else
  r = nozzle(p);
#endif
  r.x *= B.y; return r; }
Mat look(float id, vec3 p, vec3 n) {
  float worn = smoothstep(.5, .72, fbm3(p * 7.)) * B.w, br = .9 + .2 * n3(p * vec3(12, 200, 12));
  if (id < 1.5) return Mat(mix(C0, vec3(.12, .1, .09), worn) * br, .85, .26 + .35 * worn, vec3(0));
  if (id < 2.5) return Mat(mix(C1, vec3(.1), worn) * br, .95, .2 + .3 * worn, vec3(0));
  if (id < 3.5) return Mat(vec3(.5, .03, .05), .2, .08, vec3(.12, .0, .01));
  if (id < 4.5) return Mat(vec3(.055, .058, .068) * br, .6, .42, vec3(0));
  if (id < 5.5) return Mat(vec3(.018), .0, .5, vec3(0));
  if (id < 6.5) return Mat(vec3(.02), 0., .2, C2 * 2.6);
  if (id < 7.5) return Mat(vec3(.02, .015, .035), .2, .03, KIND == 2 ? C2 * .35 * pow(1. - sat(n.z), 1.2) * vec3(1, .6, 1.4) + C2 * .05 : vec3(0));
  if (id < 8.5) return Mat(vec3(.012), .4, .12 + .3 * n2(p.xz * 6.), C2 * .16 * exp(-length(p.xz - vec2(0, 1.2)) * 1.6));
  float f = sat(-p.y * .8); return Mat(vec3(0), 0., 1., mix(vec3(1.6, 1.8, 2.6), C2 * 2.2, sat(f * 1.4 - .3)) * (1.4 - f)); }
Eye eye() { return Eye(vec3(0, .02, 4.6), vec3(0, 0, 0), 2.45); }
vec3 bg(vec2 u) {
  vec3 c = mix(C4, pow(C3, vec3(1. / 2.2)), sat(u.y * .5 + .5)); vec2 q = u - vec2(0, .15);
  if (B.z < .5) { c += C5 * exp(-dot(q, q) * 6.) * .6; c *= .8 + .4 * fbm(u * 2.); }
  else if (B.z < 1.5) { // workshop: long lights and pipes far out of focus
    for (int i = 0; i < 9; i++) { float f = float(i); vec2 o = vec2(h1(f) - .5, (h1(f + 20.) - .5) * 2.); float r = .03 + .06 * h1(f + 40.); float d = length(u - o) - r; c += C5 * (.1 + .22 * h1(f + 60.)) * smoothstep(.012, -.012, d) * (.6 + .4 * smoothstep(-r, 0., d)); } c += C5 * .25 * exp(-abs(u.x + u.y * .3 - .2) * 7.); }
  else if (B.z < 2.5) { // panel grid
    vec2 g = abs(fract(u * 9.) - .5); float l = smoothstep(.47, .5, max(g.x, g.y)); c += C5 * exp(-dot(q, q) * 4.) * .5; c += C5 * l * .2 * exp(-dot(q, q) * 3.); vec2 i = floor(u * 9.); c += C5 * step(.86, h2(i)) * .14 * exp(-dot(q, q) * 3.); }
  else { // dust and low sun
    float d = length(u - vec2(.12, .1)); c = mix(c, C5, exp(-d * 2.2) * .75); c = mix(c, vec3(1, .95, .85), aa(d - .13) * .6); c = mix(c, C4, smoothstep(.35, .8, fbm(u * vec2(1.6, 5.))) * .5);
    float m = u.y + .32 - .16 * fbm(vec2(u.x * 3.2, S)); c = mix(c, mix(C4, C5, .3) * .75, aa(m)); }
  return c * (1. - .4 * dot(u * vec2(.9, .5), u * vec2(.9, .5))); }
vec4 fg(vec2 u) { vec4 c = render(u); c.rgb = film(c.rgb) * (.25 + .75 * smoothstep(-1.2, -.45, u.y));
#if KIND == 4
  if (hitId > 4.5 && hitId < 5.5) { float k = smoothstep(4.6, 9., hitT); c.rgb = mix(c.rgb * vec3(1., .8, .62) * 1.1, bg(vec2(u.x, max(u.y, -.3))), k); c.a *= 1. - smoothstep(9., 16., hitT); }
#endif
  return c; }
