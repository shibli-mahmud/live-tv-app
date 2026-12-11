// Renders the Android TV banner with the app name (port of the banner part of icon.py, same art and font).
//   node design/brand/source/banner.mjs "Shibli TV"
// Writes app/src/main/res/drawable-xhdpi/tv_banner.png (320x180) and drawable-xxxhdpi/tv_banner.png (640x360)
// using headless Chrome (or Edge). The mark and name are centred so longer names still fit.
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const NAME = process.argv[2] || 'Shibli TV';
const font = fs.readFileSync(path.join(ROOT, 'app/src/main/res/font/manrope_800.ttf')).toString('base64');
const browser = ['C:/Program Files/Google/Chrome/Application/chrome.exe', 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe']
  .find(p => fs.existsSync(p));
if (!browser) throw new Error('Chrome or Edge not found');

const DEFS = (r) => `<defs>
<radialGradient id="bg" cx="0.5" cy="0.36" r="${r}"><stop offset="0" stop-color="#1A2442"/><stop offset="0.55" stop-color="#0C1020"/><stop offset="1" stop-color="#08090C"/></radialGradient>
<radialGradient id="glow" cx="0.82" cy="0.86" r="0.5"><stop offset="0" stop-color="#6B3DF2" stop-opacity="0.28"/><stop offset="1" stop-color="#6B3DF2" stop-opacity="0"/></radialGradient>
<linearGradient id="up" gradientUnits="userSpaceOnUse" x1="34" y1="34" x2="76" y2="55"><stop offset="0" stop-color="#46D6FF"/><stop offset="1" stop-color="#2D7DFF"/></linearGradient>
<linearGradient id="lo" gradientUnits="userSpaceOnUse" x1="38" y1="55" x2="66" y2="78"><stop offset="0" stop-color="#3A57FF"/><stop offset="1" stop-color="#7A3CF0"/></linearGradient>
<linearGradient id="fold" gradientUnits="userSpaceOnUse" x1="0" y1="55" x2="0" y2="63"><stop offset="0" stop-color="#05061A" stop-opacity="0.55"/><stop offset="1" stop-color="#05061A" stop-opacity="0"/></linearGradient>
</defs>`;
const FG = `<g stroke-linejoin="round" stroke-width="6">
<path d="M34 55 L76 55 L34 76 Z" fill="url(#lo)" stroke="url(#lo)"/>
<path d="M34 55 L74 55 L34 75 Z" fill="url(#fold)" stroke="none"/>
<path d="M34 34 L76 55 L34 55 Z" fill="url(#up)" stroke="url(#up)"/>
</g>
<circle cx="71" cy="36" r="8" fill="#0B0F1E"/><circle cx="71" cy="36" r="5.6" fill="#FFB23F"/>`;

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'banner-'));
for (const [d, k] of [['xhdpi', 1], ['xxxhdpi', 2]]) {
  const W = 320 * k, H = 180 * k, m = Math.round(88 * k);
  const mark = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="26 26 56 56" width="${m}" height="${m}">${DEFS(0.72)}${FG}</svg>`;
  const bg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 180" width="${W}" height="${H}" preserveAspectRatio="none" style="position:absolute;inset:0">${DEFS(0.9)}<rect width="320" height="180" fill="url(#bg)"/><rect width="320" height="180" fill="url(#glow)"/></svg>`;
  const html = `<html><head><style>@font-face{font-family:M;font-weight:800;src:url(data:font/ttf;base64,${font})}html,body{margin:0;background:#08090C;overflow:hidden}svg{display:block}</style></head><body>
<div style="position:relative;width:${W}px;height:${H}px;overflow:hidden">${bg}<div style="position:absolute;inset:0;display:flex;align-items:center;justify-content:center;gap:${12 * k}px;padding-right:${8 * k}px">${mark}<div style="font-family:M;font-weight:800;font-size:${40 * k}px;letter-spacing:-0.02em;color:#F4F5F7;line-height:1;white-space:nowrap">${NAME.replace(/ /g, '&#160;')}</div></div></div></body></html>`;
  const page = path.join(tmp, `${d}.html`);
  fs.writeFileSync(page, html);
  const out = path.join(ROOT, `app/src/main/res/drawable-${d}/tv_banner.png`);
  execFileSync(browser, ['--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1', `--window-size=${W},${H}`,
    '--virtual-time-budget=1500', `--screenshot=${out}`, 'file:///' + page.replace(/\\/g, '/')], { stdio: 'ignore' });
  console.log(`${d}: ${out}`);
}
fs.rmSync(tmp, { recursive: true, force: true });
