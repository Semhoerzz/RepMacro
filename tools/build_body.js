// Builds app/src/main/assets/body.tsv from react-native-body-highlighter (MIT).
// Usage: node build_body.js <unpacked package dir> <output>   (needs the "svgpath" package)
// Columns: F(ront) or B(ack), muscle name or "-" for parts that are not tracked, path (absolute commands, no arcs)
const fs = require('fs'), path = require('path'), svgpath = require('svgpath');
const [dir, out] = process.argv.slice(2);
const MUSCLE = {
  F: { chest: 'CHEST', obliques: 'OBLIQUES', abs: 'ABS', biceps: 'BICEPS', triceps: 'TRICEPS', trapezius: 'TRAPS', deltoids: 'FRONT_DELTS',
       adductors: 'ADDUCTORS', quadriceps: 'QUADS', calves: 'CALVES', forearm: 'FOREARMS' },
  B: { trapezius: 'TRAPS', deltoids: 'REAR_DELTS', 'upper-back': 'UPPER_BACK', triceps: 'TRICEPS',
       'lower-back': 'LOWER_BACK', forearm: 'FOREARMS', gluteal: 'GLUTES', adductors: 'ADDUCTORS', hamstring: 'HAMSTRINGS', calves: 'CALVES' },
};
const points = d => { const p = []; svgpath(d).abs().unarc().unshort().iterate((s, i, x, y) => { p.push([x, y]); }); return p; };
const height = d => { const y = points(d).map(p => p[1]); return Math.max(...y) - Math.min(...y); };
const lines = [];
for (const [side, file, dx] of [['F', 'bodyFront', 0], ['B', 'bodyBack', -724]]) {
  const parts = Object.values(require(path.resolve(dir, 'dist/assets', file + '.js'))).find(Array.isArray);
  for (const p of parts) for (const half of ['left', 'right', 'common']) (p.path[half] || []).forEach(d => {
    let m = MUSCLE[side][p.slug];
    // The big shape on each half of the upper back is the lat. The two halves list their shapes in a different order.
    if (p.slug === 'upper-back' && height(d) === Math.max(...p.path[half].map(height))) m = 'LATS';
    lines.push([side, m || '-', svgpath(d).abs().unarc().unshort().translate(dx, 0).round(1).toString()].join('\t'));
  });
}
fs.writeFileSync(out, lines.join('\n') + '\n');
console.log(lines.length, 'regions');
