// Renders the app icon, adaptive icon layers, splash and favicon from assets/brand/*.svg.
// Usage: node scripts/render-brand.js assets/brand/daybook-logo-rounded.svg assets/brand/daybook-logo-square.svg assets
// (needs Playwright; afterwards the PNGs were re-saved with Pillow optimize, opaque ones as RGB, to keep them small).
const fs = require('fs');
const { chromium } = require('playwright');
const [rounded, square, out] = process.argv.slice(2);
const R = fs.readFileSync(rounded, 'utf8');
const Q = fs.readFileSync(square, 'utf8');
// Pieces of the square logo: everything up to the mark is the background.
const markStart = Q.indexOf('<path d="M370 261');
const defsStart = Q.indexOf('<defs>');
const head = Q.slice(0, Q.indexOf('>') + 1);
const background = Q.slice(0, markStart) + Q.slice(defsStart);
const mark = Q.slice(markStart, defsStart);
const defs = Q.slice(defsStart, Q.lastIndexOf('</svg>'));
// Adaptive icon: Android shows the middle 72 of 108 units, so the logo is drawn at 2/3 size around the centre.
const shrink = (inner) => `${head}<g transform="translate(570 569) scale(0.6667) translate(-570 -569)">${inner}</g>${defs}</svg>`;
const foreground = shrink(mark);
const mono = shrink(mark.replace(/fill="url\(#paint\d_linear_7_27\)"/g, 'fill="#FFFFFF"'));
// Background layer: the gradient tile at full bleed (its middle is what shows).
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage();
  const shot = async (svg, name, size) => {
    await p.setViewportSize({ width: size, height: size });
    const sized = svg.replace(/<svg width="1140" height="1138"/, `<svg width="${size}" height="${size}" preserveAspectRatio="none"`);
    await p.setContent(`<html><body style="margin:0;background:transparent">${sized}</body></html>`);
    await p.screenshot({ path: `${out}/${name}`, omitBackground: true });
  };
  await shot(Q, 'icon.png', 512);
  await shot(background, 'android-icon-background.png', 512);
  await shot(foreground, 'android-icon-foreground.png', 512);
  await shot(mono, 'android-icon-monochrome.png', 512);
  await shot(R, 'splash-icon.png', 384);
  await shot(R, 'favicon.png', 48);
  // preview: adaptive icon as a circle launcher would show it
  await p.setViewportSize({ width: 600, height: 300 });
  const fg = fs.readFileSync(`${out}/android-icon-foreground.png`).toString('base64');
  const bg = fs.readFileSync(`${out}/android-icon-background.png`).toString('base64');
  const mo = fs.readFileSync(`${out}/android-icon-monochrome.png`).toString('base64');
  const layer = (src) => `<img src="data:image/png;base64,${src}" style="position:absolute;width:216px;height:216px;left:-36px;top:-36px">`;
  await p.setContent(`<html><body style="margin:20px;background:#ddd;display:flex;gap:30px">
    <div style="position:relative;width:144px;height:144px;border-radius:50%;overflow:hidden">${layer(bg)}${layer(fg)}</div>
    <div style="position:relative;width:144px;height:144px;border-radius:30%;overflow:hidden">${layer(bg)}${layer(fg)}</div>
    <div style="position:relative;width:144px;height:144px;border-radius:50%;overflow:hidden;background:#33302c">${layer(mo)}</div></body></html>`);
  await p.screenshot({ path: `${out}/preview.png` });
  await b.close();
})();
