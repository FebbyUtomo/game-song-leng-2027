'use strict';
// Run: node tests/PokSambungTest.js
// Feedback 28 Dec 2026 (ruang 37432749): pok 7♠7♥7♦ ditolak "Seri penuh"
// karena kelompok penuh yang terketuk mengunci pilihan. Sambung sah (hasil
// akhir <= 5 kartu) tidak boleh ikut tertolak, dan seri penuh tampil sebagai
// satu tumpukan kartu berbadge yang bisa diintip.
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
// Kelompok 1 (indeks 0) seri penuh 6♠–10♠ sedang terketuk sebagai target.
let valid = matchesFor([pokMove], hand, new Set([0, 1, 2]), 0);
assert.deepStrictEqual(valid, [pokMove], 'pok harus tetap bisa turun walau target seri penuh');
let text = guidanceFor({valid, targetGroup: 0, fullRuns: [true], selectedCount: 3, opened: true});
assert(text.includes('penuh (5 kartu)') && text.includes('kelompok baru') && text.includes('Turunkan'), text);

// Sambung sah ke kelompok lain saat target penuh: 7♦ menyambung kelompok 3.
const joinMove = {cards: [45], target: 2, label: '3♦  4♦  5♦  6♦  7♦'};
valid = matchesFor([joinMove], hand, new Set([2]), 0);
assert.deepStrictEqual(valid, [joinMove]);
text = guidanceFor({valid, targetGroup: 0, fullRuns: [true, false, false], selectedCount: 1, opened: true});
assert(text.includes('Sambung ke kelompok 3'), text);

// Sambung yang membuat seri > 5: tidak ada move sah, pesan menuntun keluar.
valid = matchesFor([pokMove], hand, new Set([2]), 0);
assert.deepStrictEqual(valid, []);
text = guidanceFor({valid, targetGroup: 0, fullRuns: [true], selectedCount: 1, opened: true});
assert(text.includes('penuh (5 kartu)') && text.includes('pok/seri baru'), text);

// Tanpa target, sambung sah disebut kelompok tujuannya.
valid = matchesFor([joinMove], hand, new Set([2]), -1);
text = guidanceFor({valid, targetGroup: -1, fullRuns: [], selectedCount: 1, opened: true});
assert(text.startsWith('Sambung kelompok 3'), text);

// Seri penuh di-flip jadi satu tumpukan: kartu atas + badge hitungan + rentang.
assert.deepStrictEqual(stackInfo('6♠  ★7♠  8♠  9♠  10♠', true),
  {faces: ['6♠', '★7♠', '8♠', '9♠', '10♠'], count: 5, range: '6♠–10♠', top: '10♠'});
assert.strictEqual(stackInfo('8♥  9♥  10♥', true), null, 'seri belum penuh tetap terbuka');
assert.strictEqual(stackInfo('7♠  7♥  7♣  7♦  7♥', false), null, 'pok bukan tumpukan seri');
console.log('Pok, sambung maksimal 5, dan flip tumpukan lulus.');
