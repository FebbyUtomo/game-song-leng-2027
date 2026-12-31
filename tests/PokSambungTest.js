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
const subsetMoveFor = extract('subsetMoveFor');
global.faceOf = extract('faceOf');
const pokGuide = extract('pokGuide');
const anchorGuide = extract('anchorGuide');
const groupLabel = extract('groupLabel');
const handCardState = extract('handCardState');
const faceOf = extract('faceOf');
const isPrintedJoker = extract('isPrintedJoker');
const jokerName = extract('jokerName');
const formatDuration = extract('formatDuration');
const themeCatalog = extract('themeCatalog');
global.themeCatalog = themeCatalog;
const normalizeTheme = extract('normalizeTheme');
const soundKindForMove = extract('soundKindForMove');
const formatTurnTimer = extract('formatTurnTimer');
const parseResume = extract('parseResume');
global.recapTable = recapTable;
global.formatDuration = formatDuration;
global.formatDateTimeID = extract('formatDateTimeID');
const resultImageModel = extract('resultImageModel');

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
for (const joker of [52, 54, 53]) {
  const jokerHand = [6, 19, joker, 40];
  const pokJokerMove = {cards: [6, 19, joker], target: -1,
    label: joker === 52 ? '7♠  7♥  JOKER★' : joker === 54 ? '7♠  7♥  JOKER☆' : '7♠  7♥  A♠★'};
  valid = matchesFor([pokJokerMove], jokerHand, new Set([0, 1, 2]), 0);
  assert.deepStrictEqual(valid, [pokJokerMove], 'pok joker harus bisa turun walau target seri');
  text = guidanceFor({valid, targetGroup: 0, selectedCount: 3, opened: true});
  assert(text.includes('Siap') && /[★☆]/.test(text), text);
}
text = guidanceFor({valid: [], targetGroup: -1, selectedCount: 3, opened: true});
assert(text.includes('3–5 kartu sama angka sekali turun, lambang boleh dobel'), text);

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
assert(text.includes('Open kelompok baru maksimal 5 kartu'), text);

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
  '12 kartu 2-K wajik belum penuh tetap open');
// Khusus sekop penuhnya 2-K 12 kartu (BangBoss 29 Des 23:48 WIB):
// As Sekop sudah jadi joker, jadi ×12 ter-flip terkunci.
const fullSpade = '2♠  3♠  4♠  5♠  6♠  7♠  8♠  9♠  10♠  J♠  Q♠  K♠';
assert.deepStrictEqual(stackInfo(fullSpade, true),
  {faces: fullSpade.split(/\s+/), count: 12, range: '2♠–K♠', top: 'K♠'});
assert.strictEqual(groupLabel(fullSpade, true, stackInfo(fullSpade, true)),
  '★ PENUH ×12 · 2♠–K♠');
const fullSpadeJoker = '2♠  3♠  4♠  5♠  6♠  7♠  8♠  9♠  10♠  J♠  Q♠  ★K♠';
assert.deepStrictEqual(stackInfo(fullSpadeJoker, true),
  {faces: fullSpadeJoker.split(/\s+/), count: 12, range: '2♠–★K♠', top: '★K♠'});
assert.strictEqual(stackInfo('2♠  3♠  4♠  5♠  6♠  7♠  8♠  9♠  10♠  J♠  Q♠', true), null,
  '11 kartu sekop belum penuh tetap open');
// Satu kartu + joker-joker bukan seri, jatuhnya Pok (23:48 WIB).
assert(anchorGuide([4, 52, 54]).includes('jatuhnya Pok 5'), anchorGuide([4, 52, 54]));
assert.strictEqual(anchorGuide([4, 5, 52]), '');
assert.strictEqual(anchorGuide([52, 54, 53]), '');
text = guidanceFor({valid: [{cards: [4, 52, 54], target: -1, kind: 'pok',
  label: '5♠  JOKER★  JOKER☆'}], targetGroup: -1, selectedCount: 3,
  opened: true, anchor: anchorGuide([4, 52, 54])});
assert(text.includes('jatuhnya Pok 5') && text.includes('Siap:'), text);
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

// Screenshot 14:04 WIB: seleksi 7♠ 7♠ 7♣ ★ A♠★ (6,6,32,52,53) tidak
// sah sebagai satu langkah, tetapi Pok 7♠+7♣+★ di dalamnya sah dan
// guidance wajib menunjuknya.
const pokSubsetMoves = [
  {cards: [6, 32, 52], target: -1, kind: 'pok', label: '7♠  7♣  ★'},
  {cards: [6, 32, 53], target: -1, kind: 'pok', label: '7♠  7♣  A♠★'}];
text = subsetMoveFor(pokSubsetMoves, [6, 6, 32, 52, 53]);
assert(text.startsWith('Pok bisa turun: pilih 7♠') && text.includes('lepas kartu lain'), text);
text = guidanceFor({valid: [], targetGroup: -1, selectedCount: 5, opened: true, subset: text});
assert(text.startsWith('Pok bisa turun'), text);
assert.strictEqual(subsetMoveFor(pokSubsetMoves, [6, 32, 52]), '');
// Aturan Pok baru 29 Des 23:08 + 23:13 WIB: 3-5 kartu sekali turun,
// lambang boleh dobel, joker bebas berapa saja. 2♠ 2♠ 2♥
// (screenshot 23:05) sah; alasan gagal yang benar hanya kurang
// dari 3 atau lebih dari 5 kartu.
assert.strictEqual(pokGuide([1, 1, 14]), '');
assert(pokGuide([1, 1]).includes('perlu minimal 3 kartu'));
assert(pokGuide([1, 1, 14, 14, 27, 40]).includes('maksimal 5 kartu sekali turun'));
assert.strictEqual(pokGuide([1, 14, 52, 53]), '', '2 kartu + 2 joker sah');
assert.strictEqual(pokGuide([1, 1, 52, 54, 53]), '', '2-2-Joker-Joker-Joker sah');
assert.strictEqual(pokGuide([1, 52, 52, 54, 53]), '', '2 + 4 joker sah');
assert.strictEqual(pokGuide([52, 54, 53]), '', 'Pok semua joker sah');
assert(pokGuide([1, 1, 14, 52, 54, 53]).includes('maksimal 5 kartu sekali turun'));
assert.strictEqual(pokGuide([1, 14, 27]), '');
assert.strictEqual(groupLabel('JOKER★  JOKER☆  A♠★', false, null), 'POK ★');
assert.strictEqual(groupLabel('2♠  JOKER★  JOKER☆', false, null), 'POK 2');
text = guidanceFor({valid: [], targetGroup: -1, selectedCount: 2,
  opened: true, pok: pokGuide([1, 1])});
assert(text.includes('perlu minimal 3 kartu'), text);
// Dua Pok angka sama di meja: kartu tunggal dapat dua pilihan Pok.
const twoPokMoves = [
  {cards: [4], target: 1, kind: 'pok', label: '5♠  5♥  5♣  5♠'},
  {cards: [4], target: 2, kind: 'pok', label: '5♠  5♥  5♦  5♠'}];
valid = matchesFor(twoPokMoves, [4, 40], new Set([0]), -1);
assert.strictEqual(valid.length, 2, 'kartu tunggal harus dapat picker dua Pok');
text = guidanceFor({valid, targetGroup: -1, selectedCount: 1, opened: true});
assert(text.startsWith('2 pilihan:'), text);
// Seri baru joker bebas (BangBoss, 29 Des 23:41 WIB): 5-★-★-8 dan
// 5-★-★-★-9 sah; satu kartu + joker-joker menawarkan semua
// penempatan. Panduan web menyebut semua pilihan, bukan satu joker.
const seriJokerMoves = [
  {cards: [4, 52, 54], target: -1, kind: 'seri', label: '★3♠  ☆4♠  5♠'},
  {cards: [4, 52, 54], target: -1, kind: 'seri', label: '★4♠  5♠  ☆6♠'},
  {cards: [4, 52, 54], target: -1, kind: 'seri', label: '5♠  ★6♠  ☆7♠'}];
valid = matchesFor(seriJokerMoves, [4, 52, 54, 40], new Set([0, 1, 2]), -1);
assert.strictEqual(valid.length, 3, '5-★-★ harus dapat tiga penempatan seri');
text = guidanceFor({valid, targetGroup: -1, selectedCount: 3, opened: false});
assert(text.startsWith('3 pilihan:') && text.includes('Seri baru'), text);
text = guidanceFor({valid: [{cards: [4, 7, 52, 54], target: -1, kind: 'seri',
  label: '5♠  ★6♠  ☆7♠  8♠'}], targetGroup: -1, selectedCount: 4, opened: false});
assert(text.includes('5♠') && text.includes('8♠'), text);
// Gambar hasil screenshot 14:02 WIB: Febby -20, Dewi -21, Ayu -23,
// Bima -30, Citra -41, Ronde 1 dari 3, Lawan komputer.
const finish = Date.parse('2026-12-28T07:02:00Z');
const model = resultImageModel({finished: false, round: 1, rounds: 3, code: '',
  names: recapNames, scores: [[-20, -23, -30, -41, -21]], result: 'Febby menang!',
  details: ['Q♥ (-10)', '3♣ (-3)', '2♠ (-2)', '5♠ (-5)', 'J♠ (-10)'],
  startedAt: finish - (12 * 60 + 34) * 1000, roundStartedAt: finish - 754000,
  finishedAt: finish}, finish);
assert.strictEqual(model.title, 'Hasil ronde 1');
assert.strictEqual(model.roomDetail, 'Lawan komputer · Febby vs Ayu, Bima, Citra, Dewi');
assert.strictEqual(model.durationLine, 'Durasi permainan: 12 mnt 34 dtk');
assert(model.timeLine.includes('28 Des 2026') && model.timeLine.includes('Selesai'), model.timeLine);
assert.deepStrictEqual(model.ranking.map(r => r.name), ['Febby', 'Dewi', 'Ayu', 'Bima', 'Citra']);
assert(model.summary.includes('Rekap per ronde') && model.summary.includes('Citra: -41 · — · — · Total -41'));
assert(model.fileName.startsWith('song-leng-hasil-ronde-1-20261228-') && model.fileName.endsWith('.png'), model.fileName);
const pvpModel = resultImageModel({finished: true, round: 3, rounds: 3, code: '12345678',
  names: recapNames, scores: [[-20, -23, -30, -41, -21]], result: 'Febby menang!',
  details: [], startedAt: 0, roundStartedAt: 0, finishedAt: finish}, finish);
assert(pvpModel.roomDetail.includes('PvP · Ruang 12345678 · Host: Febby'));
assert(pvpModel.durationLine.includes('tidak tercatat'));
assert.strictEqual(formatDuration(45000), '45 dtk');
// Joker tunggal: guidance menyebut semua pilihan, bukan valid[0] saja.
const jokerChoices = [
  {cards: [52], target: 0, kind: 'sambung', label: '5♥  6♥  7♥  ★8♥'},
  {cards: [52], target: 0, kind: 'sambung', label: '★4♥  5♥  6♥  7♥'},
  {cards: [52], target: 2, kind: 'sambung', label: 'A♥  2♥  3♥  4♥  5♥  ★6♥'},
  {cards: [52], target: 5, kind: 'sambung', label: '9♠  9♥  9♣  ★'}];
text = guidanceFor({valid: jokerChoices, targetGroup: -1, selectedCount: 1, opened: true});
assert(text.startsWith('4 pilihan:') && text.includes('Kelompok 1') && text.includes('★4♥')
  && text.includes('Kelompok 3') && text.includes('Tekan Sambung untuk memilih'), text);
// Paket 1 visual: chip kelompok. Warna kartu tangan normal terang
// semua; hanya mode Petunjuk yang meredupkan kartu non-saran
// (BangBoss, 28 Des 2026 14:53 WIB).
assert.strictEqual(groupLabel('5♥  6♥  7♥', true, null), 'SERI ♥');
assert.strictEqual(groupLabel('7♠  7♥  ★', false, null), 'POK 7');
assert.strictEqual(groupLabel(fullHigh, true, stackInfo(fullHigh, true)),
  '★ PENUH ×13 · 2♦–A♦');
assert.strictEqual(handCardState(0, new Set(), false), '',
  'normal: kartu tidak terpilih tetap terang');
assert.strictEqual(handCardState(0, new Set([0]), false), 'selected',
  'normal: kartu terpilih naik + glow emas');
assert.strictEqual(handCardState(1, new Set([0]), false), '',
  'normal: kartu lain tidak redup walau ada pilihan');
assert.strictEqual(handCardState(0, new Set([0, 1, 2]), true), 'selected',
  'Petunjuk: kartu saran menyala');
assert.strictEqual(handCardState(3, new Set([0, 1, 2]), true), 'dim',
  'Petunjuk: kartu non-saran redup');


// Joker cetak bergambar (BangBoss, 28 Des 2026 14:24 WIB): 52 = JOKER
// WARNA, 54 = JOKER HITAM, 53 = A♠★ tetap As sekop berbintang.
assert.strictEqual(faceOf(52), 'JOKER★');
assert.strictEqual(faceOf(54), 'JOKER☆');
assert.strictEqual(faceOf(53), 'A♠★');
assert(isPrintedJoker(52) && isPrintedJoker(54) && !isPrintedJoker(53));
assert.strictEqual(jokerName(52), 'JOKER WARNA');
assert.strictEqual(jokerName(54), 'JOKER HITAM');
// Label kelompok joker hitam tetap terbaca nilai wakilnya.
assert.strictEqual(groupLabel('5♥  6♥  ☆8♥', true, null), 'SERI ♥');
assert.strictEqual(groupLabel('7♠  7♥  JOKER☆', false, null), 'POK 7');
// Tema meja + suara (BangBoss, 28 Des 2026 14:38 WIB): empat tema,
// bawaan Nusantara Emas, nilai tersimpan tidak dikenal jatuh ke bawaan.
assert.deepStrictEqual(themeCatalog().map(t => t.id),
  ['nusantara', 'malam', 'kasino', 'samudra']);
assert.deepStrictEqual(themeCatalog().map(t => t.name),
  ['Nusantara Emas', 'Malam Ungu', 'Kasino Merah', 'Samudra Biru']);
assert.strictEqual(normalizeTheme('kasino'), 'kasino');
assert.strictEqual(normalizeTheme('samudra'), 'samudra');
assert.strictEqual(normalizeTheme('tidak-ada'), 'nusantara');
assert.strictEqual(normalizeTheme(null), 'nusantara');
assert.strictEqual(soundKindForMove({kind:'pok', target:-1, label:'7♠  7♥  ★'}), 'pok');
assert.strictEqual(soundKindForMove({kind:'sambung', target:5, label:'5♠  5♥  5♣  5♠'}), 'pok');
assert.strictEqual(soundKindForMove({kind:'sambung', target:0, label:'5♥  6♥  7♥  8♥'}), 'sambung');
assert.strictEqual(soundKindForMove({kind:'seri', target:-1, label:'5♥  6♥  7♥'}), 'turun');
assert.strictEqual(soundKindForMove(null), '');
// Reconnect: timer hanya pemain giliran, format m:ss; sesi tersimpan
// hanya kode 8 digit + token, selain itu ditolak.
assert.strictEqual(formatTurnTimer(120), '2:00');
assert.strictEqual(formatTurnTimer(107), '1:47');
assert.strictEqual(formatTurnTimer(0), '0:00');
assert.strictEqual(formatTurnTimer(-1), '');
assert.deepStrictEqual(parseResume(JSON.stringify({code:'12345678', token:'abc'})),
  {code:'12345678', token:'abc'});
assert.strictEqual(parseResume(JSON.stringify({code:'123', token:'abc'})), null);
assert.strictEqual(parseResume('bukan json'), null);
assert.strictEqual(parseResume(''), null);
console.log('Pok, pok joker, prioritas pok, matikan kartu, sambung satu ujung, sambung tanpa batas 5, open maksimal 5, flip tumpukan, tabel rekap, penurun pertama PvP, subset pok, gambar hasil, dan visual Paket 1, joker warna/hitam, tema meja, dan suara lulus.');
