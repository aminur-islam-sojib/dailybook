/**
 * Makes Daybook's own small icon font: only the MaterialCommunityIcons glyphs
 * the app actually uses, instead of all ~7,000 (1.3 MB -> a few KB). Faster
 * start (less font to load) and a smaller app.
 *
 * Run after using a new icon name anywhere in src/ (TypeScript tells you: an
 * unknown name is a type error):
 *
 *   npm run icons
 *
 * Needs Python's fonttools once: pip install fonttools
 *
 * How names are found: every quoted string in src/ that is also an icon name
 * is kept. That over-includes a little (a word like "home" is also an icon),
 * which costs a few bytes and never misses one.
 */
import { execFileSync } from 'node:child_process';
import { readdirSync, readFileSync, statSync, writeFileSync } from 'node:fs';
import path from 'node:path';

const root = path.resolve(import.meta.dirname, '..');
const vendor = path.join(root, 'node_modules/@expo/vector-icons/build/vendor/react-native-vector-icons');
const fullMap = JSON.parse(readFileSync(path.join(vendor, 'glyphmaps/MaterialCommunityIcons.json'), 'utf8'));
const outDir = path.join(root, 'src/icons');

function* files(dir) {
  for (const name of readdirSync(dir)) {
    const p = path.join(dir, name);
    if (statSync(p).isDirectory()) yield* files(p);
    else if (/\.(ts|tsx)$/.test(name)) yield p;
  }
}

const used = new Set(['shape-outline']); // fallback for unknown names (see Icon.tsx)
for (const file of files(path.join(root, 'src'))) {
  const text = readFileSync(file, 'utf8');
  for (const m of text.matchAll(/['"]([a-z0-9][a-z0-9-]*)['"]/g)) {
    if (Object.hasOwn(fullMap, m[1])) used.add(m[1]);
  }
}

const names = [...used].sort();
const map = Object.fromEntries(names.map((n) => [n, fullMap[n]]));
writeFileSync(path.join(outDir, 'glyphmap.json'), JSON.stringify(map, null, 0) + '\n');

const unicodes = [...new Set(names.map((n) => 'U+' + fullMap[n].toString(16).toUpperCase()))].join(',');
const python = process.env.PYTHON ?? 'python3';
execFileSync(
  python,
  [
    '-m', 'fontTools.subset',
    path.join(vendor, 'Fonts/MaterialCommunityIcons.ttf'),
    `--unicodes=${unicodes}`,
    `--output-file=${path.join(outDir, 'daybook-icons.ttf')}`,
    '--no-hinting', '--layout-features=', '--name-IDs=*', '--notdef-outline',
  ],
  { stdio: 'inherit' },
);
const size = statSync(path.join(outDir, 'daybook-icons.ttf')).size;
console.log(`${names.length} icons, font ${(size / 1024).toFixed(1)} KB`);
