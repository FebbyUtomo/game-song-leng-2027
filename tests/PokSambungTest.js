'use strict';
// Run: node tests/PokSambungTest.js
// Feedback 28 Dec 2026 (ruang 37432749): pok 7♠7♥7♦ ditolak "Seri penuh"
// karena kelompok yang terketuk mengunci pilihan. Koreksi aturan hari yang
// sama: sambung TIDAK dibatasi maksimal 5 — seri boleh terus memanjang.
// Batas 5 hanya untuk open seri baru sekali turun. Seri yang belum penuh
// tetap tampil open semua kartunya; flip jadi tumpukan hanya bila seri
// sudah penuh sampai ujung atas-bawah As (A-2-...-K-A).
const fs = require('fs');
const assert = require('assert');
const source = fs.readFileSync(__dirname + '/../web/game.js', 'utf8');
function extract(name) {
  const match = source.match(new RegExp('function ' + name + '\\([\\s\\S]*?\\n\\}'));
  assert(match, name + ' not found in web/game.js');
  return eval('(' + match[0] + ')');
}
const matchesFor = extract('matchesFor');
const guidanceFor = extract('guidanceFor');
const stackInfo = extract('stackInfo');

// Tangan screenshot: 7♠=6, 7♥=19, 7♦=45 (indeks 0,1,2), Q♣=40 (indeks 3).
const hand = [6, 19, 45, 40];
const pokMove = {cards: [6, 19, 45], target: -1, label: '7♠  7♥  7♦'};
// Kelompok 1 (indeks 0) seri 6♠–10♠ (tumpukan) sedang terketuk sebagai target.
let valid = matchesFor([pokMove], hand, new Set([0, 1, 2]), 0);
assert.deepStrictEqual(valid, [pokMove], 'pok harus tetap bisa turun walau target tumpukan seri');
let text = guidanceFor({valid, targetGroup: 0, selectedCount: 3, opened: true});
assert(text.includes('Siap') && !text.includes('penuh'), text);

// Sambung ke tumpukan seri 5 kartu sah dan menghasilkan 6 kartu.
const stackJoin = {cards: [45], target: 0, label: '6♠  ★7♠  8♠  9♠  10♠  J♠'};
valid = matchesFor([stackJoin], hand, new Set([2]), 0);
assert.deepStrictEqual(valid, [stackJoin]);
text = guidanceFor({valid, targetGroup: 0, selectedCount: 1, opened: true});
assert(text.startsWith('Sambung kelompok 1') && !text.includes('penuh'), text);

// Sambung sah ke kelompok lain saat target tidak cocok: 7♦ ke kelompok 3.
const joinMove = {cards: [45], target: 2, label: '3♦  4♦  5♦  6♦  7♦'};
valid = matchesFor([joinMove], hand, new Set([2]), 0);
assert.deepStrictEqual(valid, [joinMove]);
text = guidanceFor({valid, targetGroup: 0, selectedCount: 1, opened: true});
assert(text.includes('Sambung ke kelompok 3'), text);

// Target tumpukan terpilih, belum ada kartu cocok: pesan menyebut sambung
// tanpa batas total lima, bukan "penuh".
valid = matchesFor([pokMove], hand, new Set([2]), 0);
assert.deepStrictEqual(valid, []);
text = guidanceFor({valid, targetGroup: 0, selectedCount: 1, opened: true});
assert(text.includes('tanpa batas total lima') && !text.includes('penuh'), text);

// Open seri baru lebih dari 5 kartu sekali turun ditolak dengan pesan jelas.
text = guidanceFor({valid: [], targetGroup: -1, selectedCount: 6, opened: true});
assert(text.includes('Open seri baru maksimal 5 kartu'), text);

// Tanpa target, sambung sah disebut kelompok tujuannya.
valid = matchesFor([joinMove], hand, new Set([2]), -1);
text = guidanceFor({valid, targetGroup: -1, selectedCount: 1, opened: true});
assert(text.startsWith('Sambung kelompok 3'), text);

// Seri belum penuh tetap open, walau sudah 5-7 kartu atau satu ujungnya As.
assert.strictEqual(stackInfo('6♠  ★7♠  8♠  9♠  10♠', true), null, 'seri 5 belum penuh tetap open');
assert.strictEqual(stackInfo('6♠  7♠  8♠  9♠  10♠  J♠  Q♠', true), null, 'seri 7 belum penuh tetap open');
assert.strictEqual(stackInfo('A♠  2♠  3♠  4♠  5♠', true), null, 'baru ujung bawah As tetap open');
assert.strictEqual(stackInfo('10♠  J♠  Q♠  K♠  A♠', true), null, 'baru ujung atas As tetap open');
// Seri penuh ujung atas-bawah As di-flip jadi satu tumpukan berbadge.
const fullFaces = 'A♠  2♠  3♠  4♠  5♠  6♠  7♠  8♠  9♠  10♠  J♠  Q♠  K♠  A♠';
assert.deepStrictEqual(stackInfo(fullFaces, true),
  {faces: fullFaces.split(/\s+/), count: 14, range: 'A♠–A♠', top: 'A♠'});
assert.strictEqual(stackInfo('7♠  7♥  7♣  7♦  7♥', false), null, 'pok bukan tumpukan seri');
console.log('Pok, sambung tanpa batas 5, open maksimal 5, dan flip tumpukan lulus.');
