'use strict';
// Run: node tests/PokSambungTest.js
// Feedback 28 Dec 2026 (ruang 37432749): pok 7♠7♥7♦ ditolak "Seri penuh"
// karena kelompok yang terketuk mengunci pilihan. Koreksi aturan hari yang
// sama: sambung TIDAK dibatasi maksimal 5 — seri boleh terus memanjang.
// Batas 5 hanya untuk open seri baru sekali turun. Seri yang belum penuh
// tetap tampil open semua kartunya; flip jadi tumpukan hanya bila seri
// sudah penuh tepat 2-As atau As-K, 13 kartu, dan terkunci.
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
const recapTable = extract('recapTable');
const nextFirstPlayer = extract('nextFirstPlayer');

// Tangan screenshot: 7♠=6, 7♥=19, 7♦=45 (indeks 0,1,2), Q♣=40 (indeks 3).
const hand = [6, 19, 45, 40];
const pokMove = {cards: [6, 19, 45], target: -1, label: '7♠  7♥  7♦'};
// Kelompok 1 (indeks 0) seri 6♠–10♠ (tumpukan) sedang terketuk sebagai target.
let valid = matchesFor([pokMove], hand, new Set([0, 1, 2]), 0);
assert.deepStrictEqual(valid, [pokMove], 'pok harus tetap bisa turun walau target tumpukan seri');
let text = guidanceFor({valid, targetGroup: 0, selectedCount: 3, opened: true});
assert(text.includes('Siap') && !text.includes('penuh'), text);

// Pok joker (BangBoss 28 Des 2026): 2 kartu sama angka + joker bisa
// diturunkan sebagai pok, baik joker cetak ★=52 maupun As sekop A♠★=53.
for (const joker of [52, 53]) {
  const jokerHand = [6, 19, joker, 40];
  const pokJokerMove = {cards: [6, 19, joker], target: -1,
    label: joker === 52 ? '7♠  7♥  ★' : '7♠  7♥  A♠★'};
  valid = matchesFor([pokJokerMove], jokerHand, new Set([0, 1, 2]), 0);
  assert.deepStrictEqual(valid, [pokJokerMove], 'pok joker harus bisa turun walau target seri');
  text = guidanceFor({valid, targetGroup: 0, selectedCount: 3, opened: true});
  assert(text.includes('Siap') && text.includes('★'), text);
}
text = guidanceFor({valid: [], targetGroup: -1, selectedCount: 3, opened: true});
assert(text.includes('2 kartu sama angka + joker'), text);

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
assert.strictEqual(stackInfo('A♥  2♥  3♥  4♥  ★5♥', true), null, 'baru ujung bawah As tetap open');
assert.strictEqual(stackInfo('9♥  10♥  J♥  ★Q♥  K♥  A♥', true), null, 'baru ujung atas As tetap open');
assert.strictEqual(stackInfo('2♦  3♦  4♦  5♦  6♦  7♦  8♦  9♦  10♦  J♦  Q♦  K♦', true), null,
  '12 kartu 2-K belum penuh tetap open');
// Penuh itu 2-As atau As-K saja, 13 kartu: di-flip jadi satu tumpukan
// berbadge ×13 dengan rentangnya (screenshot BangBoss kelompok 1).
const fullHigh = '2♦  3♦  4♦  5♦  6♦  7♦  8♦  9♦  10♦  J♦  Q♦  K♦  A♦';
assert.deepStrictEqual(stackInfo(fullHigh, true),
  {faces: fullHigh.split(/\s+/), count: 13, range: '2♦–A♦', top: 'A♦'});
const fullLow = 'A♥  2♥  3♥  4♥  5♥  6♥  7♥  8♥  9♥  10♥  J♥  Q♥  K♥';
assert.deepStrictEqual(stackInfo(fullLow, true),
  {faces: fullLow.split(/\s+/), count: 13, range: 'A♥–K♥', top: 'K♥'});
// Joker melengkapi rank ke-13: tetap penuh, bintang ikut di rentang.
const fullJokerTop = '2♦  3♦  4♦  5♦  6♦  7♦  8♦  9♦  10♦  J♦  Q♦  K♦  ★A♦';
assert.deepStrictEqual(stackInfo(fullJokerTop, true),
  {faces: fullJokerTop.split(/\s+/), count: 13, range: '2♦–★A♦', top: '★A♦'});
const fullJokerLow = '★2♦  3♦  4♦  5♦  6♦  7♦  8♦  9♦  10♦  J♦  Q♦  K♦  A♦';
assert.deepStrictEqual(stackInfo(fullJokerLow, true),
  {faces: fullJokerLow.split(/\s+/), count: 13, range: '★2♦–A♦', top: 'A♦'});
const fullJokerK = 'A♥  2♥  3♥  4♥  5♥  6♥  7♥  8♥  9♥  10♥  J♥  Q♥  ★K♥';
assert.deepStrictEqual(stackInfo(fullJokerK, true),
  {faces: fullJokerK.split(/\s+/), count: 13, range: 'A♥–★K♥', top: '★K♥'});
// Bentuk lama 14 kartu As..As bukan seri penuh lagi.
assert.strictEqual(stackInfo(
  'A♠  2♠  3♠  4♠  5♠  6♠  7♠  8♠  9♠  10♠  J♠  Q♠  K♠  A♠', true), null,
  '14 kartu As-As bukan tumpukan');
assert.strictEqual(stackInfo('7♠  7♥  7♣  7♦  7♥', false), null, 'pok bukan tumpukan seri');
// Matikan kartu (BangBoss 28 Des 2026): 5♠-6♠-7♠-★(8♠) di meja, kartu
// 8♠=7 mati (tidak ada langkah untuknya), cuma 9♠=8 yang bisa masuk.
// Di bawah sama: ★(4♠)-5♠-6♠-7♠, 4♠=3 mati, cuma 3♠=2 yang masuk.
const deadHand = [7, 8, 40];
const join9 = {cards: [8], target: 0, label: '5♠  6♠  7♠  ★8♠  9♠'};
valid = matchesFor([join9], deadHand, new Set([0]), 0);
assert.deepStrictEqual(valid, [], '8♠ mati sesudah joker menempati posisinya');
valid = matchesFor([join9], deadHand, new Set([1]), 0);
assert.deepStrictEqual(valid, [join9], '9♠ tetap bisa menyambung sesudah joker');
const deadBelowHand = [2, 3, 40];
const join3 = {cards: [2], target: 0, label: '3♠  ★4♠  5♠  6♠  7♠'};
valid = matchesFor([join3], deadBelowHand, new Set([1]), 0);
assert.deepStrictEqual(valid, [], '4♠ mati sesudah joker menempati posisinya');
valid = matchesFor([join3], deadBelowHand, new Set([0]), 0);
assert.deepStrictEqual(valid, [join3], '3♠ tetap bisa menyambung sesudah joker');
// Sambung satu ujung (BangBoss 28 Des 2026 13:33 WIB): seri 3♦..Q♦,
// tangan 2♦=40 dan K♦=51. Server hanya menawarkan 2♦ saja atau K♦
// saja; memilih dua-duanya tidak menghasilkan langkah sambung.
const shotHand = [40, 51, 26];
const joinLow = {cards: [40], target: 0,
  label: '2♦  3♦  4♦  5♦  6♦  7♦  8♦  9♦  10♦  J♦  Q♦'};
const joinHigh = {cards: [51], target: 0,
  label: '3♦  4♦  5♦  6♦  7♦  8♦  9♦  10♦  J♦  Q♦  K♦'};
valid = matchesFor([joinLow, joinHigh], shotHand, new Set([0, 1]), 0);
assert.deepStrictEqual(valid, [], '2♦+K♦ dibagi dua ujung tidak boleh jadi satu sambung');
text = guidanceFor({valid, targetGroup: 0, selectedCount: 2, opened: true});
assert(text.includes('satu ujung seri saja'), text);
valid = matchesFor([joinLow, joinHigh], shotHand, new Set([0]), 0);
assert.deepStrictEqual(valid, [joinLow], '2♦ saja tetap bisa menyambung');
valid = matchesFor([joinLow, joinHigh], shotHand, new Set([1]), 0);
assert.deepStrictEqual(valid, [joinHigh], 'K♦ saja tetap bisa menyambung');
// Prioritas Pok (BangBoss 28 Des 2026 13:55 WIB): 5♠=4 tunggal yang
// bisa masuk Pok 5 sekaligus menyambung seri hanya ditawari langkah
// Pok oleh server, jadi dialog pilihan tidak muncul; walau seri yang
// terketuk, pilihan terarah ke Pok. Ditemani 4♠=3, sambung seri
// 4♠+5♠ ditawarkan lagi.
const pokPriorityHand = [4, 3, 40];
const pokJoin = {cards: [4], target: 5, label: '5♠  5♥  5♣  5♠'};
valid = matchesFor([pokJoin], pokPriorityHand, new Set([0]), 4);
assert.deepStrictEqual(valid, [pokJoin], '5♠ tunggal auto masuk Pok, bukan sambung seri');
text = guidanceFor({valid, targetGroup: 4, selectedCount: 1, opened: true});
assert(text.includes('Sambung ke kelompok 6'), text);
const pairJoin = {cards: [3, 4], target: 4,
  label: '4♠  5♠  6♠  7♠  8♠  9♠  ★10♠  J♠'};
valid = matchesFor([pokJoin, pairJoin], pokPriorityHand, new Set([0, 1]), 4);
assert.deepStrictEqual(valid, [pairJoin], '4♠+5♠ boleh sambung seri');
text = guidanceFor({valid, targetGroup: 4, selectedCount: 2, opened: true});
assert(text.startsWith('Sambung kelompok 5'), text);
// Rekap per ronde = tabel sungguhan (BangBoss 28 Des 2026): baris per
// pemain urut peringkat total, kolom Ronde 1..total ronde + Total,
// ronde belum dimainkan bertanda —.
const recapNames = ['Febby', 'Ayu', 'Bima', 'Citra', 'Dewi'];
const recapScores = [[-33, -26, -60, -38, -67]];
assert.deepStrictEqual(recapTable(recapNames, recapScores, 5), {
  headers: ['Pemain', 'Ronde 1', 'Ronde 2', 'Ronde 3', 'Ronde 4', 'Ronde 5', 'Total'],
  rows: [
    {name: 'Ayu', cells: ['-26', '—', '—', '—', '—'], total: '-26'},
    {name: 'Febby', cells: ['-33', '—', '—', '—', '—'], total: '-33'},
    {name: 'Citra', cells: ['-38', '—', '—', '—', '—'], total: '-38'},
    {name: 'Bima', cells: ['-60', '—', '—', '—', '—'], total: '-60'},
    {name: 'Dewi', cells: ['-67', '—', '—', '—', '—'], total: '-67'},
  ]});
const recap2 = recapTable(recapNames, [...recapScores, [50, 10, 50, 0, -5]], 5);
assert.deepStrictEqual(recap2.rows[0],
  {name: 'Febby', cells: ['-33', '50', '—', '—', '—'], total: '17'});
assert.deepStrictEqual(recap2.rows.map(r => r.name),
  ['Febby', 'Bima', 'Ayu', 'Citra', 'Dewi']);
// Penurun pertama PvP ronde berikutnya = poin tertinggi ronde
// sebelumnya; seri dipecah urutan kursi dari penurun pertama sebelumnya.
assert.strictEqual(nextFirstPlayer(recapScores), 1, 'Ayu -26 tertinggi turun pertama');
assert.strictEqual(nextFirstPlayer([[-5, 20, 100, 30, 0]]), 2, 'plus terbesar');
assert.strictEqual(nextFirstPlayer([[50, 50, 10, 50, 0]]), 0, 'seri: kursi 0 mempertahankan');
assert.strictEqual(nextFirstPlayer([[-33, -26, -60, -38, -67], [50, 10, 50, 0, -5]]), 2,
  'seri berantai dari penurun pertama ronde sebelumnya');
console.log('Pok, pok joker, prioritas pok, matikan kartu, sambung satu ujung, sambung tanpa batas 5, open maksimal 5, flip tumpukan, tabel rekap, dan penurun pertama PvP lulus.');
