// Builds app/src/main/assets/body.tsv from react-native-body-highlighter (MIT).
// Usage: node build_body.js <unpacked package dir> <output>   (needs the "svgpath" package)
// TRICEPS is the one shape that shows two heads; the app cuts it.
// Columns: F(ront) or B(ack), muscle name or "-" for parts that are not tracked, path (absolute commands, no arcs)
const fs = require('fs'), path = require('path'), svgpath = require('svgpath');
const [dir, out] = process.argv.slice(2);
const MUSCLE = {
  F: { chest: 'CHEST', obliques: 'OBLIQUES', abs: 'ABS', biceps: 'BICEPS', triceps: 'TRICEPS_LONG', trapezius: 'TRAPS', deltoids: 'FRONT_DELTS',
       adductors: 'ADDUCTORS', quadriceps: 'QUADS', calves: 'CALVES_UPPER', forearm: 'FOREARMS_INNER' },
  B: { trapezius: 'TRAPS', deltoids: 'REAR_DELTS', 'upper-back': 'UPPER_BACK', triceps: 'TRICEPS',
       'lower-back': 'LOWER_BACK', forearm: 'FOREARMS_OUTER', gluteal: 'GLUTES', adductors: 'ADDUCTORS', hamstring: 'HAMSTRINGS', calves: 'CALVES_UPPER' },
};
const points = d => { const p = []; svgpath(d).abs().unarc().unshort().iterate((s, i, x, y) => { p.push([x, y]); }); return p; };
const height = d => { const y = points(d).map(p => p[1]); return Math.max(...y) - Math.min(...y); };
// The first point is where the pen was before, which is not in the shape.
const box = d => { const p = points(d).slice(1), x = p.map(q => q[0]), y = p.map(q => q[1]); return { x: (Math.min(...x) + Math.max(...x)) / 2, top: Math.min(...y), width: Math.max(...x) - Math.min(...x) }; };
const lines = [];
for (const [side, file, dx] of [['F', 'bodyFront', 0], ['B', 'bodyBack', -724]]) {
  const parts = Object.values(require(path.resolve(dir, 'dist/assets', file + '.js'))).find(Array.isArray);
  for (const p of parts) for (const half of ['left', 'right', 'common']) (p.path[half] || []).forEach(d => {
    let m = MUSCLE[side][p.slug];
    // The big shape on each half of the upper back is the lat. The two halves list their shapes in a different order.
    if (p.slug === 'upper-back' && height(d) === Math.max(...p.path[half].map(height))) m = 'LATS';
    const b = box(d), all = p.path[half].map(box), out = q => Math.abs(q.x + dx - 362), most = f => f(b) === Math.max(...all.map(f));
    // From behind: the highest shape holds both heads, then the outer one is the lateral head and the inner one the long head.
    if (side === 'B' && p.slug === 'triceps') m = most(q => -q.top) ? 'TRICEPS' : most(out) ? 'TRICEPS_LATERAL' : 'TRICEPS_LONG';
    // From the front the shape on the thumb side is the brachioradialis, which lifts with the palm down. It counts as the outer side.
    if (side === 'F' && p.slug === 'forearm' && most(out)) m = 'FOREARMS_OUTER';
    // From the front the inner shape is the upper calf; the strip on the outside is another muscle.
    if (side === 'F' && p.slug === 'calves' && most(out)) m = null;
    if (side === 'B' && p.slug === 'calves' && b.top > 1100) m = 'CALVES_LOWER';
    lines.push([side, m || '-', svgpath(d).abs().unarc().unshort().translate(dx, 0).round(1).toString()].join('\t'));
  });
}
fs.writeFileSync(out, lines.join('\n') + '\n');
console.log(lines.length, 'regions');
