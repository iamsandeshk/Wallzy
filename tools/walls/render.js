// Renders the shader wallpapers that make.py lists. make.py runs this.
//   node render.js <walls.json> <out dir> <scale> <anti-aliasing> [id ...]
const fs = require('fs'), path = require('path'), { chromium } = require('playwright');
const [list, out, scale, aa, ...ids] = process.argv.slice(2);
const here = f => fs.readFileSync(path.join(__dirname, f), 'utf8');
const all = JSON.parse(fs.readFileSync(list, 'utf8')).filter(w => !ids.length || ids.includes(w.id));
const W = Math.round(1296 * scale / 2) * 2, H = Math.round(2808 * scale / 2) * 2;
const names = ['C0', 'C1', 'C2', 'C3', 'C4', 'C5', 'KEY', 'RIM', 'AMB', 'PAPER', 'INK'];
const base = { KEY: 'fff1e0', RIM: '7fb4ff', AMB: '20242e', INK: 'f4f4f4' };

(async () => {
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const page = await browser.newPage();
  await page.evaluate(([w, h]) => {
    const c = document.createElement('canvas'); c.width = w; c.height = 128;
    const g = window.g = c.getContext('webgl2', { alpha: true, premultipliedAlpha: false, preserveDrawingBuffer: true });
    g.bindBuffer(g.ARRAY_BUFFER, g.createBuffer());
    g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), g.STATIC_DRAW);
    g.enableVertexAttribArray(0); g.vertexAttribPointer(0, 2, g.FLOAT, false, 0, 0);
    window.programs = {};
    window.build = (key, src) => {
      if (programs[key]) return;
      const make = (t, s) => { const o = g.createShader(t); g.shaderSource(o, s); g.compileShader(o);
        if (!g.getShaderParameter(o, g.COMPILE_STATUS)) throw new Error(key + '\n' + g.getShaderInfoLog(o)); return o; };
      const p = g.createProgram();
      g.attachShader(p, make(g.VERTEX_SHADER, '#version 300 es\nlayout(location=0) in vec2 p; void main() { gl_Position = vec4(p, 0, 1); }'));
      g.attachShader(p, make(g.FRAGMENT_SHADER, src)); g.linkProgram(p);
      if (!g.getProgramParameter(p, g.LINK_STATUS)) throw new Error(key + g.getProgramInfoLog(p));
      programs[key] = p;
    };
    window.strip = (key, u, y) => {
      const p = programs[key]; g.useProgram(p); g.viewport(0, 0, w, 128);
      for (const [n, v] of Object.entries(u)) { const at = g.getUniformLocation(p, n); if (!at) continue;
        if (Number.isInteger(v)) (['PASS', 'AA', 'FX'].includes(n) ? g.uniform1i(at, v) : g.uniform1f(at, v));
        else if (typeof v === 'number') g.uniform1f(at, v); else g['uniform' + v.length + 'fv'](at, v); }
      g.uniform2f(g.getUniformLocation(p, 'OFF'), 0, y);
      g.drawArrays(g.TRIANGLES, 0, 3);
      const b = new Uint8Array(w * 128 * 4); g.readPixels(0, 0, w, 128, g.RGBA, g.UNSIGNED_BYTE, b);
      let s = ''; for (let i = 0; i < b.length; i += 32768) s += String.fromCharCode.apply(null, b.subarray(i, i + 32768));
      return btoa(s);
    };
  }, [W, H]);
  const finishes = { grain: 1, dots: 2, glass: 3 };
  for (const wall of all) {
    const src = here(`scenes/${wall.scene}.glsl`), t0 = Date.now(), kind = src.includes('#if KIND') ? wall.A[0] : '';
    await page.evaluate(([k, s]) => build(k, s), [wall.scene + kind, here('common.glsl') + `#define KIND ${kind || 0}\n` + (src.includes('Eye eye()') ? here('march.glsl') : '') + src + here('finish.glsl')]);
    const u = { RES: [W, H], AA: +aa, FX: finishes[wall.finish] || 0, S: wall.seed || 1, A: [0, 0, 0, 0], B: [0, 0, 0, 0], F: [0, 0, 0, 0], LIGHT: [-.6, .7, .6, 1] };
    for (const n of names) { const h = (wall.colors || {})[n] || base[n] || '000000'; const lin = 'KEY RIM AMB'.includes(n) || src.includes('Eye eye()') && !'C4 C5 PAPER INK'.includes(n);
      u[n] = [0, 2, 4].map(i => parseInt(h.substr(i, 2), 16) / 255).map(v => lin ? v ** 2.2 : v); }
    for (const n of ['A', 'B', 'F', 'LIGHT']) if (wall[n]) u[n] = [...wall[n], 0, 0, 0, 0].slice(0, 4);
    for (const pass of [0, 1]) {
      const file = Buffer.alloc(W * H * 4);
      for (let y = 0; y < H; y += 128) {
        const b = Buffer.from(await page.evaluate(([k, v, y]) => strip(k, v, y), [wall.scene + kind, { ...u, PASS: pass }, y]), 'base64');
        // Rows arrive bottom first.
        for (let r = 0; r < 128 && y + r < H; r++) b.copy(file, (H - 1 - y - r) * W * 4, r * W * 4, (r + 1) * W * 4);
      }
      fs.writeFileSync(path.join(out, `${wall.id}.${pass}.raw`), file);
    }
    fs.writeFileSync(path.join(out, `${wall.id}.size`), `${W} ${H}`);
    console.log(wall.id, ((Date.now() - t0) / 1000).toFixed(1) + 's');
  }
  await browser.close();
})().catch(e => { console.error(e.message.slice(0, 1500)); process.exit(1); });
