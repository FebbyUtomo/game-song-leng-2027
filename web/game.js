'use strict';
const $ = id => document.getElementById(id);
let table, busy, timer, target = -1, selected = new Set(), byRank = false;
let hintMode = false;
let chatDraft = '', chatFocused = false, peeked = new Set();
let currentTheme = 'nusantara', soundMuted = false, audioContext = null;
let pendingMoveKind = '', pendingFlyCards = [], enteringGroups = new Set();
let lastTurnCue = '', lastWinCue = '';
let resumeTried = false;
// Theme + sound (BangBoss, 28 Dec 2026): four table themes, saved on
// this device; Nusantara Emas is the Paket 1 look and the default.
function themeCatalog() {
  return [
    {id:'nusantara', name:'Nusantara Emas'},
    {id:'malam', name:'Malam Ungu'},
    {id:'kasino', name:'Kasino Merah'},
    {id:'samudra', name:'Samudra Biru'}];
}
function normalizeTheme(value) {
  return themeCatalog().some(theme => theme.id === value) ? value : 'nusantara';
}
function soundKindForMove(move) {
  if (!move) return '';
  if (move.kind === 'pok' || (move.label
      && new Set(move.label.split(/\s+/).map(f => f.replace(/[★☆]/g,'').slice(0,-1))).size === 1))
    return 'pok';
  return move.target >= 0 ? 'sambung' : 'turun';
}
function element(tag, text, cls) {
  const node = document.createElement(tag);
  if (text != null) node.textContent = text;
  if (cls) node.className = cls;
  return node;
}
function button(text, action, cls) {
  const node = element('button', text, cls);
  node.onclick = action;
  return node;
}
function storage(store, key, value) {
  try {
    if (value === undefined) return window[store].getItem(key);
    window[store].setItem(key, value);
  } catch { return null; }
}
// Reconnect (BangBoss, 31 Dec 2026): the seat session (room code +
// seat token) is saved on this device only, never rendered, so
// closing the tab and reopening returns to the same seat. Keluar or
// a finished/closed room clears it.
function parseResume(value) {
  try {
    const data = JSON.parse(value || '');
    if (/^[0-9]{8}$/.test(data.code || '') && typeof data.token === 'string'
        && data.token.length > 0 && data.token.length <= 64)
      return {code:data.code, token:data.token};
  } catch {}
  return null;
}
function saveResume(resume) {
  const parsed = resume && parseResume(JSON.stringify(resume));
  if (parsed) storage('localStorage', 'songResume', JSON.stringify(parsed));
}
function clearResume() {
  try { window.localStorage.removeItem('songResume'); } catch {}
  storage('localStorage', 'songResume', '');
}
// Only the player whose turn it is has a timer, and it only appears
// after 60 seconds without a move, counting down the last 60 of the
// 120-second limit (server sends -1 while it stays hidden).
function formatTurnTimer(seconds) {
  if (!Number.isFinite(seconds) || seconds < 0) return '';
  const left = Math.max(0, Math.min(60, Math.ceil(seconds)));
  return Math.floor(left / 60) + ':' + String(left % 60).padStart(2, '0');
}
let turnDeadline = 0;
function armTurnTimer(secondsLeft) {
  turnDeadline = Number.isFinite(secondsLeft) && secondsLeft >= 0
    ? Date.now() + secondsLeft * 1000 : 0;
  tickTurnTimer();
}
function tickTurnTimer() {
  document.querySelectorAll('.turn-timer').forEach(node => {
    node.textContent = turnDeadline
      ? ' · ' + formatTurnTimer((turnDeadline - Date.now()) / 1000) : '';
  });
}
setInterval(tickTurnTimer, 500);
function applyTheme(value, save = true) {
  currentTheme = normalizeTheme(value);
  document.documentElement.dataset.theme = currentTheme;
  const select = $('themeSelect');
  if (select) select.value = currentTheme;
  if (save) storage('localStorage', 'songTheme', currentTheme);
}
function updateSoundToggle() {
  const toggle = $('soundToggle');
  if (!toggle) return;
  toggle.textContent = soundMuted ? '🔇 Senyap' : '🔊 Suara';
  toggle.setAttribute('aria-pressed', String(soundMuted));
  toggle.title = soundMuted ? 'Nyalakan suara dan getar' : 'Matikan suara dan getar';
}
function setSoundMuted(value, save = true) {
  soundMuted = !!value;
  updateSoundToggle();
  if (save) storage('localStorage', 'songMuted', soundMuted ? '1' : '0');
}
// Synthesized WebAudio cues, no external assets. The context is only
// created/resumed from a player gesture, so nothing autoplays.
function ensureAudio() {
  if (soundMuted) return null;
  try {
    audioContext ||= new (window.AudioContext || window.webkitAudioContext)();
    if (audioContext.state === 'suspended') audioContext.resume();
    return audioContext;
  } catch { return null; }
}
function tone(ctx, at, frequency, duration, gainValue, type = 'sine') {
  const osc = ctx.createOscillator(), gain = ctx.createGain();
  osc.type = type;
  osc.frequency.setValueAtTime(frequency, at);
  gain.gain.setValueAtTime(0.0001, at);
  gain.gain.exponentialRampToValueAtTime(gainValue, at + 0.012);
  gain.gain.exponentialRampToValueAtTime(0.0001, at + duration);
  osc.connect(gain).connect(ctx.destination);
  osc.start(at);
  osc.stop(at + duration + 0.03);
}
function playSound(kind) {
  if (soundMuted || !kind) return;
  const ctx = ensureAudio();
  if (!ctx) return;
  const now = ctx.currentTime + 0.01;
  const notes = {
    turun: [[392, 0], [523, .07]],
    sambung: [[523, 0], [659, .07]],
    pok: [[440, 0], [587, .07], [880, .14]],
    giliran: [[784, 0], [988, .09]],
    menang: [[523, 0], [659, .11], [784, .22], [1047, .34]]
  }[kind] || [];
  for (const [frequency, delay] of notes)
    tone(ctx, now + delay, frequency, kind === 'menang' ? .24 : .13, .045,
      kind === 'pok' || kind === 'menang' ? 'triangle' : 'sine');
  if (kind === 'turun' || kind === 'sambung') tone(ctx, now, 150, .07, .018, 'triangle');
}
function vibrate(pattern) {
  if (!soundMuted && navigator.vibrate) {
    try { navigator.vibrate(pattern); } catch {}
  }
}
function reducedMotion() {
  return window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
}
function notice(message) {
  $('notice').hidden = !message;
  $('notice').textContent = message;
}
// Share links carry only the room code the creator chose to share, never a
// player token: ?ruang=12345678&mode=join for players, &mode=tonton to watch.
function parseShareParams(search) {
  const params = new URLSearchParams(search);
  const code = params.get('ruang') || '';
  const mode = params.get('mode') || '';
  if (!/^[0-9]{8}$/.test(code) || !['join', 'tonton'].includes(mode)) return null;
  return {code, mode};
}
function shareLink(code, mode) {
  return location.origin + location.pathname + '?ruang=' + code + '&mode=' + mode;
}
// A button named Salin must copy to the clipboard, never open a share
// sheet: try the async clipboard first, then the textarea fallback that
// still works where clipboard permission is denied.
async function copyText(text) {
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {}
  const area = element('textarea');
  area.value = text;
  area.setAttribute('readonly', '');
  area.style.position = 'fixed';
  area.style.opacity = '0';
  document.body.append(area);
  area.select();
  area.setSelectionRange(0, text.length);
  let copied = false;
  try { copied = document.execCommand('copy'); } catch {}
  area.remove();
  return copied;
}
async function copyLink(code, mode, node) {
  const link = shareLink(code, mode);
  const label = mode === 'join' ? 'Join' : 'Tonton';
  if (await copyText(link)) {
    const original = 'Salin link ' + label;
    node.textContent = 'Link ' + label + ' tersalin ✓';
    notice('Link ' + label + ' tersalin: ' + link);
    setTimeout(() => { node.textContent = original; }, 2500);
  } else {
    notice('Salin link ' + label + ' ini: ' + link);
  }
}
async function shareLinkSheet(code, mode) {
  const link = shareLink(code, mode);
  const text = mode === 'join'
    ? 'SONG LENG • Gabung ruang ' + code + ', isi nama lalu tekan Gabung.'
    : 'SONG LENG • Tonton pertandingan ruang ' + code + '.';
  try {
    await navigator.share({title:'SONG LENG', text, url:link});
  } catch (error) {
    if (error?.name !== 'AbortError') notice('Bagikan link ini: ' + link);
  }
}
function sharePanel(code) {
  const panel = element('div', null, 'share');
  panel.append(element('p', 'Bagikan link ruang ' + code + ':'));
  for (const mode of ['join', 'tonton']) {
    const row = element('div', null, 'share-row');
    const link = element('a', shareLink(code, mode));
    link.href = shareLink(code, mode);
    const label = mode === 'join' ? 'Join' : 'Tonton';
    const copy = button('Salin link ' + label, () => copyLink(code, mode, copy));
    row.append(link, copy);
    if (navigator.share) row.append(button('Bagikan ' + label,
      () => shareLinkSheet(code, mode)));
    panel.append(row);
  }
  return panel;
}
let roomsTimer = null;
async function refreshPublicRooms() {
  if ($('home').hidden) return;
  try {
    const response = await fetch('/game', {method:'POST', headers:{'X-Song-Leng':'1'},
      body:new URLSearchParams({op:'rooms'})});
    const data = await response.json();
    const list = $('publicRoomList');
    if (!Array.isArray(data.rooms) || !data.rooms.length) {
      list.replaceChildren(element('p', 'Belum ada ruang umum yang menunggu. Buat ruang Umum untuk membuka meja.'));
    } else {
      list.replaceChildren(...data.rooms.map(room => {
        const row = element('div', null, 'row public-room');
        row.append(element('span', 'Ruang ' + room.code + ' · Host ' + room.host +
          ' · ' + room.players + '/5 pemain · ' + room.rounds + ' ronde'));
        row.append(button('Gabung', () => joinPublicRoom(room.code), 'gold'));
        return row;
      }));
    }
  } catch { /* daftar menyegar lagi pada giliran berikutnya */ }
  clearTimeout(roomsTimer);
  if (!$('home').hidden) roomsTimer = setTimeout(refreshPublicRooms, 5000);
}
function joinPublicRoom(code) {
  const player = $('setup').elements.player.value.trim();
  if (!player) {
    mode(true);
    notice('Isi nama pemain dulu, lalu tekan Gabung pada ruang yang dipilih.');
    $('setup').elements.player.focus();
    return;
  }
  send('join', {player, code, rounds:5});
}
function home(clearSaved = false) {
  if (clearSaved) clearResume();
  turnDeadline = 0;
  clearTimeout(timer);
  watching?.controller.abort();
  watching = null;
  storage('sessionStorage', 'watchRoom', '');
  $('leave').textContent = 'Keluar';
  document.body.classList.remove('playing');
  storage('sessionStorage', 'table', '');
  storage('sessionStorage', 'selection', '');
  table = null;
  chatDraft = '';
  chatFocused = false;
  peeked.clear();
  $('desk').hidden = $('leave').hidden = true;
  $('home').hidden = false;
  $('status').textContent = 'MEJA PUBLIK';
  showHistory();
  refreshPublicRooms();
}
function mode(online, spectator = false) {
  $('watch').setAttribute('aria-pressed', spectator);
  $('playerField').hidden = $('roundField').hidden = spectator;
  $('setup').elements.player.disabled = spectator;
  $('setup').elements.code.placeholder = spectator ? 'Masukkan 8 digit nomor ruang' : 'Kosongkan untuk nomor otomatis';
  $('solo').setAttribute('aria-pressed', !online && !spectator);
  $('online').setAttribute('aria-pressed', online);
  $('join').hidden = $('address').hidden = !online;
  $('visibilityField').hidden = !online;
  $('room').hidden = !online && !spectator;
  $('begin').value = online ? 'create' : 'solo';
  $('begin').textContent = online ? 'Buat ruang' : 'Mulai bermain';
  $('info').textContent = online
    ? 'Isi nomor 8 digit lalu tekan Enter untuk bergabung. Ronde mengikuti pembuat ruang.'
    : 'Kamu akan bermain melawan empat pemain komputer.';
  if (spectator) {
    $('begin').value = 'watch';
    $('begin').textContent = 'Tonton pertandingan';
    $('info').textContent = 'Lihat meja dan skor tanpa mengambil kursi. Kartu di tangan tetap rahasia. Di server lama, satu pemain harus aktif di web ini.';
  }
  notice('');
}
fetch('/server').then(response => {
  if (!response.ok) throw Error();
  return response.text();
}).then(address => {
  $('address').textContent = 'Server Android: ' + address;
}).catch(() => {
  $('address').textContent = 'Gunakan server yang sama dengan pemain Android.';
});
refreshPublicRooms();
$('solo').onclick = () => mode(false);
$('online').onclick = () => mode(true);
$('watch').onclick = () => mode(false, true);
for (let n = 3; n <= 10; n++) $('setup').elements.rounds.add(new Option(n + ' ronde', n, n === 5, n === 5));
$('setup').onsubmit = event => {
  event.preventDefault();
  const fields = Object.fromEntries(new FormData($('setup')));
  if ($('begin').value === 'watch') return startWatching(fields.code.trim());
  const action = !$('room').hidden && fields.code.trim() ? 'join' : $('begin').value;
  send(event.submitter?.value || action, fields);
};
$('leave').onclick = () => {
  if (watching) {
    notice('');
    return home();
  }
  if (table.finished) return home(!!table.code);
  if (confirm(table.code ? 'Keluar bisa menutup ruang untuk semua pemain. Lanjutkan?' : 'Tinggalkan pertandingan ini?')) send('leave');
};

function tableEffects(previous, data, op) {
  enteringGroups = new Set();
  if (!data?.id || data.watching) return;
  const sameMatch = previous?.id && previous.match === data.match;
  if (sameMatch && Array.isArray(previous.groups) && Array.isArray(data.groups)) {
    data.groups.forEach((group, i) => {
      if (previous.groups[i] !== group) enteringGroups.add(i);
    });
    if (pendingMoveKind && op === 'play') playSound(pendingMoveKind);
    else if (enteringGroups.size && op === 'poll')
      playSound(data.groups.length > previous.groups.length ? 'turun' : 'sambung');
  }
  pendingMoveKind = '';
  const turnKey = data.match + ':' + data.round + ':' + data.turn + ':' + data.revision;
  if (data.moves && !data.over && lastTurnCue !== turnKey
      && (!previous?.moves || previous.turn !== data.turn || previous.round !== data.round)) {
    lastTurnCue = turnKey;
    playSound('giliran');
    vibrate(35);
  }
}
function flyPlayedCards() {
  if (!pendingFlyCards.length || reducedMotion()) { pendingFlyCards = []; return; }
  const felt = document.querySelector('.felt');
  if (!felt) { pendingFlyCards = []; return; }
  const destination = felt.getBoundingClientRect();
  pendingFlyCards.forEach((card, index) => {
    const clone = element('div', card.text, 'fly-card ' + card.cls);
    clone.style.left = card.left + 'px';
    clone.style.top = card.top + 'px';
    clone.style.width = card.width + 'px';
    clone.style.height = card.height + 'px';
    document.body.append(clone);
    const dx = destination.left + destination.width / 2 - (card.left + card.width / 2)
      + (index - (pendingFlyCards.length - 1) / 2) * 22;
    const dy = destination.top + Math.min(90, destination.height / 2)
      - (card.top + card.height / 2);
    clone.animate([
      {transform:'translate(0,0) rotate(0deg) scale(1)', opacity:1},
      {transform:'translate(' + dx + 'px,' + dy + 'px) rotate(' + (index % 2 ? 7 : -7) + 'deg) scale(.55)', opacity:.15}
    ], {duration:380, delay:index * 35, easing:'cubic-bezier(.2,.8,.25,1)', fill:'forwards'})
      .finished.then(() => clone.remove()).catch(() => clone.remove());
  });
  pendingFlyCards = [];
}
async function send(op, extra = {}) {
  if (busy) {
    if (busy === 'poll' && op !== 'poll') {
      notice('Sedang menyegarkan meja…');
      setTimeout(() => send(op, extra), 450);
    }
    return;
  }
  clearTimeout(timer);
  busy = op;
  if (op !== 'poll') notice('Menghubungkan…');
  try {
    const response = await fetch('/game', {
      method:'POST', headers:{'X-Song-Leng':'1'},
      body:new URLSearchParams({op, id:table?.id || '', revision:table?.revision ?? -1, ...extra})
    });
    if (!response.ok) throw Error();
    const data = await response.json();
    notice(data.error || '');
    if (data.error && data.error.startsWith('Kamu dikeluarkan')) {
      home(true);
      notice(data.error);
    } else if (data.closed || data.error === 'Sesi berakhir.') {
      // A stale web session (server restarted) falls back once to the
      // seat session saved on this device before giving up.
      const saved = op === 'poll' && !resumeTried
        ? parseResume(storage('localStorage', 'songResume')) : null;
      if (saved) {
        resumeTried = true;
        table = null;
        setTimeout(() => send('resume', saved), 0);
      } else {
        home(!!table?.code || op === 'resume');
        if (op !== 'leave') notice('Sesi berakhir. Silakan masuk kembali.');
      }
    } else if (data.id) {
      const previous = table;
      table = data;
      storage('sessionStorage', 'table', data.id);
      if (data.code && data.resume && !data.finished) saveResume(data.resume);
      if (data.finished) clearResume();
      restoreSelection();
      if (!previous || previous.revision !== data.revision
          || previous.match !== data.match || previous.turn !== data.turn)
        $('picker').close();
      tableEffects(previous, data, op);
      render();
      flyPlayedCards();
      if (target >= 0) revealTarget();
    } else if (data.error && !table) {
      home();
    }
  } catch {
    notice('Tidak dapat terhubung. Periksa jaringan dan coba lagi.');
  } finally {
    busy = false;
    if (table?.code && !table.finished) timer = setTimeout(() => send('poll'), 1800);
  }
}

function lastAction(last) {
  if (!last.startsWith('+')) return last;
  if (/^\+\d+ kartu$/.test(last)) return 'Turun ' + last.slice(1);
  return 'Sambung ' + last.slice(1);
}
function passMessage(t) {
  return t.round === t.rounds
    ? 'Tak ada langkah. Lewat dan tunggu hasil akhir.'
    : 'Tak ada langkah. Lewat hingga ronde berikutnya.';
}
function inferRun(label) {
  const faces = label.split(/\s+/).filter(Boolean).map(f => f.replace(/[★☆]/, ''));
  if (faces.length < 3) return false;
  const suit = faces[0].slice(-1);
  return faces.every(f => f.endsWith(suit));
}
function faceOf(value) {
  return value === 52 ? 'JOKER★' : value === 54 ? 'JOKER☆' : value === 53 ? 'A♠★' :
    'A 2 3 4 5 6 7 8 9 10 J Q K'.split(' ')[value % 13] + '♠♥♣♦'[Math.floor(value / 13)];
}
// Printed jokers (BangBoss, 28 Dec 2026 14:24 WIB): two JOKER WARNA
// (52, coloured) and two JOKER HITAM (54, black), each with a real
// joker picture, not just a star. The wild ace A♠★ (53) keeps its own
// face. Art is drawn as inline SVG, no external assets.
function isPrintedJoker(value) {
  return value === 52 || value === 54;
}
function jokerName(value) {
  return value === 54 ? 'JOKER HITAM' : 'JOKER WARNA';
}
function jokerArt(value) {
  // Jester Klasik (BangBoss's pick, 28 Dec 2026 14:29 WIB): a detailed
  // classic playing-card jester in a 100x140 portrait frame — three
  // curled hat points with gold bells, white clown face, ruffle collar,
  // diamond costume, vertical JOKER lettering on both edges like a real
  // joker card, plus the wild star. Same drawing, two palettes:
  // JOKER WARNA (red/teal/gold) and JOKER HITAM (black/grey/silver).
  const black = value === 54;
  const hatA = black ? '#22262b' : '#c32044';
  const hatB = black ? '#565d66' : '#0e7a6d';
  const hatC = black ? '#3a3f46' : '#7b2d8b';
  const bell = black ? '#c7ccd1' : '#f2c14e';
  const skin = black ? '#f2efe8' : '#fff1dc';
  const cheek = black ? '#b9bec4' : '#f6a6a6';
  const nose = black ? '#22262b' : '#e2543e';
  const hair = black ? '#454b53' : '#e07b2a';
  const frame = black ? '#565d66' : '#b57313';
  const costume = black ? '#2b2f36' : '#14532d';
  const ink = '#22262b';
  const art = document.createElement('span');
  art.className = 'joker-art ' + (black ? 'joker-black' : 'joker-color');
  art.setAttribute('aria-hidden', 'true');
  art.innerHTML =
    '<svg viewBox="0 0 100 140" role="img" aria-label="' + jokerName(value) + '">' +
    // Ornate double frame with corner suit ornaments.
    '<rect x="3" y="3" width="94" height="134" rx="8" fill="none" stroke="' + frame + '" stroke-width="2"/>' +
    '<rect x="7" y="7" width="86" height="126" rx="6" fill="none" stroke="' + frame + '" stroke-width=".8" stroke-dasharray="3 3"/>' +
    '<text x="14" y="17" font-size="9" fill="' + hatA + '">♠</text>' +
    '<text x="80" y="17" font-size="9" fill="' + hatB + '">♥</text>' +
    '<text x="14" y="131" font-size="9" fill="' + hatB + '">♣</text>' +
    '<text x="80" y="131" font-size="9" fill="' + hatA + '">♦</text>' +
    // Vertical JOKER lettering on both edges, like a real joker card.
    '<text transform="translate(13 70) rotate(-90)" text-anchor="middle" font-size="9" font-weight="bold" letter-spacing="3" fill="' + hatA + '">JOKER</text>' +
    '<text transform="translate(87 70) rotate(90)" text-anchor="middle" font-size="9" font-weight="bold" letter-spacing="3" fill="' + hatA + '">JOKER</text>' +
    // Costume shoulders with diamond pattern (behind collar).
    '<path d="M24 138 C27 119 38 111 50 111 C62 111 73 119 76 138 Z" fill="' + costume + '"/>' +
    '<path d="M38 122 l5 6 -5 6 -5 -6 Z" fill="' + hatA + '"/>' +
    '<path d="M62 122 l5 6 -5 6 -5 -6 Z" fill="' + hatB + '"/>' +
    '<path d="M50 126 l5 6 -5 6 -5 -6 Z" fill="' + bell + '"/>' +
    // Three curled hat points.
    '<path d="M42 44 C30 36 17 38 11 27 C19 25 23 19 21 10 C31 16 39 27 43 38 Z" fill="' + hatA + '"/>' +
    '<path d="M58 44 C70 36 83 38 89 27 C81 25 77 19 79 10 C69 16 61 27 57 38 Z" fill="' + hatB + '"/>' +
    '<path d="M39 42 C41 26 45 15 50 7 C55 15 59 26 61 42 C54 37 46 37 39 42 Z" fill="' + hatC + '"/>' +
    '<circle cx="28" cy="30" r="2.4" fill="' + bell + '"/>' +
    '<circle cx="72" cy="30" r="2.4" fill="' + bell + '"/>' +
    '<circle cx="50" cy="24" r="2.4" fill="' + bell + '"/>' +
    // Gold bells with highlights at every point tip.
    '<circle cx="21" cy="10" r="5" fill="' + bell + '" stroke="' + frame + '"/>' +
    '<circle cx="79" cy="10" r="5" fill="' + bell + '" stroke="' + frame + '"/>' +
    '<circle cx="50" cy="7" r="5" fill="' + bell + '" stroke="' + frame + '"/>' +
    '<circle cx="19.5" cy="8.5" r="1.6" fill="#fff"/>' +
    '<circle cx="77.5" cy="8.5" r="1.6" fill="#fff"/>' +
    '<circle cx="48.5" cy="5.5" r="1.6" fill="#fff"/>' +
    // Hair tufts and ears.
    '<circle cx="30" cy="60" r="6" fill="' + hair + '"/>' +
    '<circle cx="70" cy="60" r="6" fill="' + hair + '"/>' +
    '<circle cx="31" cy="70" r="4" fill="' + skin + '" stroke="' + ink + '" stroke-width=".7"/>' +
    '<circle cx="69" cy="70" r="4" fill="' + skin + '" stroke="' + ink + '" stroke-width=".7"/>' +
    // White clown face.
    '<ellipse cx="50" cy="69" rx="19" ry="23" fill="' + skin + '" stroke="' + ink + '" stroke-width=".8"/>' +
    // Hat band over the forehead, dotted.
    '<path d="M32 50 Q50 41 68 50 L66 58 Q50 50 34 58 Z" fill="' + hatC + '"/>' +
    '<circle cx="41" cy="51" r="1.8" fill="' + bell + '"/>' +
    '<circle cx="50" cy="49" r="1.8" fill="' + bell + '"/>' +
    '<circle cx="59" cy="51" r="1.8" fill="' + bell + '"/>' +
    // Brows, eyes with highlights, lashes.
    '<path d="M38 62 Q43 59 47 62" fill="none" stroke="' + ink + '" stroke-width="1.8" stroke-linecap="round"/>' +
    '<path d="M53 62 Q57 59 62 62" fill="none" stroke="' + ink + '" stroke-width="1.8" stroke-linecap="round"/>' +
    '<ellipse cx="42.5" cy="67" rx="3.4" ry="4" fill="#fff" stroke="' + ink + '" stroke-width=".7"/>' +
    '<ellipse cx="57.5" cy="67" rx="3.4" ry="4" fill="#fff" stroke="' + ink + '" stroke-width=".7"/>' +
    '<circle cx="42.5" cy="67.5" r="1.9" fill="' + ink + '"/>' +
    '<circle cx="57.5" cy="67.5" r="1.9" fill="' + ink + '"/>' +
    '<circle cx="43.2" cy="66.7" r=".7" fill="#fff"/>' +
    '<circle cx="58.2" cy="66.7" r=".7" fill="#fff"/>' +
    // Rosy cheeks and the red nose.
    '<ellipse cx="37" cy="76" rx="4.6" ry="3.2" fill="' + cheek + '" opacity=".85"/>' +
    '<ellipse cx="63" cy="76" rx="4.6" ry="3.2" fill="' + cheek + '" opacity=".85"/>' +
    '<circle cx="50" cy="73" r="5" fill="' + nose + '"/>' +
    '<circle cx="48.3" cy="71.3" r="1.6" fill="#fff" opacity=".85"/>' +
    // Wide grin with teeth.
    '<path d="M38 82 Q50 95 62 82 Q50 88 38 82 Z" fill="#7f1d1d"/>' +
    '<path d="M41 83.5 Q50 88 59 83.5 L57.5 86.5 Q50 90 42.5 86.5 Z" fill="#fff"/>' +
    '<path d="M38 82 Q50 95 62 82" fill="none" stroke="' + ink + '" stroke-width="1.6" stroke-linecap="round"/>' +
    '<rect x="44" y="88" width="12" height="17" fill="' + skin + '"/>' +
    // Layered ruffle collar with the wild-star medallion.
    '<circle cx="33" cy="103" r="7" fill="' + hatB + '"/>' +
    '<circle cx="67" cy="103" r="7" fill="' + hatA + '"/>' +
    '<circle cx="41" cy="108" r="7.5" fill="' + hatA + '"/>' +
    '<circle cx="59" cy="108" r="7.5" fill="' + hatB + '"/>' +
    '<circle cx="50" cy="110" r="8" fill="' + bell + '" stroke="' + frame + '"/>' +
    '<text x="50" y="114.5" text-anchor="middle" font-size="11" fill="' + ink + '">' + (black ? '☆' : '★') + '</text>' +
    '</svg>';
  return art;
}
// Chip label above a table group (Paket 1 mockup): full stacks name
// their range, runs their suit, pok their rank.
function groupLabel(group, isRun, stack) {
  if (stack) return '★ PENUH ×' + stack.count + ' · ' + stack.range;
  const faces = group.split(/\s+/).filter(Boolean);
  const plain = faces.filter(f => !/[★☆]/.test(f) && !f.startsWith('JOKER'));
  if (!plain.length) return isRun ? 'JOKER' : 'POK ★';
  return isRun ? 'SERI ' + plain[0].slice(-1)
    : 'POK ' + plain[0].slice(0, -1);
}
// Hand colour is normal for every card. Only Petunjuk mode dims the
// cards it did not suggest; selected cards keep the raised gold glow.
// (BangBoss, 28 Dec 2026 14:53 WIB: dark "unplayable" cards looked
// dead, so colour changes only after the player asks for Petunjuk.)
function handCardState(index, selectedIndexes, hintActive) {
  if (selectedIndexes.has(index)) return 'selected';
  return hintActive ? 'dim' : '';
}
function board(t) {
  const heading = element('div', null, 'row');
  const turnTitle = element('h3', t.over ? t.result
      : t.watching ? 'Giliran ' + t.names[t.turn]
      : t.moves ? 'Giliranmu' : 'Giliran ' + t.names[t.turn], 'turn-label');
  if (!t.over && t.code && Number.isFinite(t.turnSecondsLeft) && t.turnSecondsLeft >= 0)
    turnTitle.append(element('span', ' · ' + formatTurnTimer(t.turnSecondsLeft), 'turn-timer'));
  heading.append(element('span', 'RONDE ' + t.round + ' / ' + t.rounds
      + (t.code ? ' · PVP' : ' · KOMPUTER'), 'pill'), turnTitle);
  const players = element('div', null, 'players');
  t.names.forEach((name, i) => {
    const active = !t.over && i === t.turn;
    const down = !!(t.disconnected && t.disconnected[i]);
    const wait = !!(t.waiting && t.waiting[i]);
    const seat = element('div', null, 'player' + (active ? ' active' : '')
      + (down ? ' disconnected' : ''));
    seat.title = name + ' · ' + t.sizes[i] + ' kartu'
      + (down ? ' · putus' : '') + (wait ? ' · menunggu ronde berikut' : '');
    const wrap = element('span', null, 'avatar-wrap');
    wrap.append(element('span', (name || '?').trim().charAt(0).toUpperCase() || '?',
        'avatar' + (active ? ' turn' : '') + (down ? ' disconnected' : '')),
      element('span', t.sizes[i], 'count-badge'));
    seat.append(wrap,
      element('span', i === t.seat ? 'Kamu' : name, 'player-name'),
      element('small', wait ? 'menunggu ronde berikut'
        : down ? 'putus…' : active ? 'giliran' : lastAction(t.last[i]), 'player-status'));
    players.append(seat);
  });
  const felt = element('div', null, 'felt');
  if (!t.groups.length) felt.append(element('div', '♠  ♥  ♣  ♦  ·  Meja kosong', 'empty'));
  t.groups.forEach((group,i) => {
    const stack = stackInfo(group, t.runs ? t.runs[i] : inferRun(group));
    const key = i + ':' + group;
    const open = peeked.has(key);
    const row = button('', () => {
      if (stack) {
        // A stacked run is full and locked (2..Ace or Ace..K; spades
        // 2..K): tapping
        // it peeks at the pile; tapping again folds it back. It can no
        // longer be sambung, so it is not selected as a target.
        if (open) peeked.delete(key); else peeked.add(key);
        if (target === i) target = -1;
        if (t.watching) renderWatch(t); else render();
        return;
      }
      if (t.watching || !t.moves || !t.opened) return;
      hintMode = false;
      target = target === i ? -1 : i;
      update();
    }, 'group' + (stack ? ' stack' : '') + (open ? ' peeked' : '')
      + (enteringGroups.has(i) ? (stack ? ' stack-flip' : ' group-enter') : ''));
    row.append(element('span', groupLabel(group, t.runs ? t.runs[i] : inferRun(group), stack),
      'group-chip' + (stack ? ' full' : '')));
    const cards = element('span', null, 'group-cards');
    cards.append(element('b', i+1));
    if (stack && !open) {
      const pile = element('span', null, 'pile');
      pile.append(element('span', stack.top, 'mini ' + color(stack.top)),
        element('span', '×' + stack.count, 'badge'));
      cards.append(pile);
      row.title = 'Tumpukan ' + stack.count + ' kartu: ' + group;
      row.setAttribute('aria-label', row.title + '. Seri penuh terkunci. Ketuk untuk melihat isinya.');
    } else {
      const physicals = t.groupCards && t.groupCards[i];
      group.split(/\s+/).forEach((face, at) => {
        const physical = physicals && physicals[at];
        if (isPrintedJoker(physical)) {
          const mini = element('span', null,
            'mini joker-mini ' + (physical === 54 ? 'joker-black' : 'joker-color'));
          mini.append(jokerArt(physical), element('span', face, 'joker-value'));
          mini.title = jokerName(physical) + ' sebagai ' + face.replace(/[★☆]/, '');
          cards.append(mini);
        } else cards.append(element('span', face, 'mini ' + color(face)));
      });
      if (stack) cards.append(element('small', 'ketuk untuk lipat', 'stack-range'));
    }
    row.append(cards);
    felt.append(row);
  });
  return {heading, players, felt};
}

// Room chat: players only. Names and text render through textContent, so a
// message can never inject markup. The draft survives poll re-renders.
function chatPanel(t) {
  const panel = element('section', null, 'chat panel');
  panel.append(element('h3', 'Ngobrol · ruang ' + t.code));
  const list = element('div', null, 'chat-list');
  list.id = 'chatList';
  const messages = t.chats || [];
  if (!messages.length) list.append(element('p', 'Belum ada obrolan. Sapa pemain lain di sini.', 'chat-empty'));
  for (const msg of messages) {
    const row = element('div', null, 'chat-msg' + (msg.seat === t.seat ? ' mine' : ''));
    row.append(element('strong', msg.seat === t.seat ? 'Kamu' : msg.name),
      element('span', msg.text));
    list.append(row);
  }
  panel.append(list);
  if (t.chatUnavailable) {
    panel.append(element('p', 'Chat perlu server baru. Permainan tetap jalan.', 'chat-empty'));
    return panel;
  }
  const form = element('form', null, 'chat-form');
  const input = element('input');
  input.name = 'text';
  input.maxLength = 200;
  input.placeholder = 'Tulis pesan untuk pemain lain…';
  input.autocomplete = 'off';
  input.value = chatDraft;
  input.oninput = () => { chatDraft = input.value; };
  input.onfocus = () => { chatFocused = true; };
  input.onblur = () => { chatFocused = false; };
  const submit = button('Kirim', null, 'gold');
  submit.type = 'submit';
  form.append(input, submit);
  form.onsubmit = event => {
    event.preventDefault();
    const text = input.value.trim();
    if (!text) return;
    chatDraft = '';
    input.value = '';
    send('chat', {text});
  };
  panel.append(form);
  requestAnimationFrame(() => {
    list.scrollTop = list.scrollHeight;
    if (chatFocused) {
      const fresh = document.querySelector('.chat-form input');
      if (fresh && document.activeElement !== fresh) {
        fresh.focus();
        fresh.setSelectionRange(fresh.value.length, fresh.value.length);
      }
    }
  });
  return panel;
}

function render() {
  clearTimeout(roomsTimer);
  const t = table;
  armTurnTimer(t.code && !t.over ? t.turnSecondsLeft : -1);
  document.body.classList.toggle('playing', !!t.match && !t.over);
  $('home').hidden = true;
  $('desk').hidden = $('leave').hidden = false;
  $('status').textContent = t.code ? 'RUANG ' + t.code : 'KOMPUTER';
  $('desk').replaceChildren();
  if (!t.match) {
    const lobby = element('div', null, 'panel center');
    lobby.append(element('h2', 'Ruang ' + t.code), element('p', t.rounds + ' ronde · ' +
      (t.publicRoom ? 'Umum — tampil di daftar halaman awal.' : 'Private — hanya lewat kode/link.') +
      ' Bagikan link Join ke empat teman, link Tonton ke penonton.'));
    lobby.append(sharePanel(t.code));
    const ready = Array.isArray(t.ready) ? t.ready : t.names.map(() => true);
    t.names.forEach((name,i) => {
      const row = element('div', null, 'row lobby-player');
      const status = (!name ? 'Menunggu…' : i === 0 ? 'Host · Siap'
        : ready[i] ? 'Siap ✓' : 'Belum siap')
        + (name && t.disconnected && t.disconnected[i] ? ' · putus…' : '');
      row.append(element('span', (i+1) + '. ' + (name || 'Menunggu…') +
        (i === t.seat ? ' (kamu)' : '') + ' — ' + status));
      if (t.seat === 0 && name && i !== 0)
        row.append(button('Kick', () => {
          if (confirm('Keluarkan ' + name + ' dari ruang ini?')) send('kick', {move:i});
        }, 'kick'));
      lobby.append(row);
    });
    const start = button('Mulai permainan', () => send('start'), 'gold');
    start.disabled = !(t.names.every(Boolean) && ready.slice(1).every(Boolean));
    const actions = element('div', null, 'actions');
    if (t.seat === 0) actions.append(start);
    else {
      const mine = !!ready[t.seat];
      actions.append(button(mine ? 'Batal siap' : 'Siap', () => send('ready', {move:mine ? 0 : 1}), 'gold'),
        element('p', mine ? 'Menunggu semua siap dan host memulai.' : 'Tekan Siap bila sudah siap bermain.'));
    }
    lobby.append(actions);
    $('desk').append(lobby);
    if (t.code) $('desk').append(chatPanel(t));
    return;
  }
  if (t.over) return results();
  const {heading, players, felt} = board(t);
  if (!t.expanded) heading.append(element('small','Server lama: sambung 1 kartu'));
  const rack = element('div', null, 'rack');
  const line = element('div', null, 'row');
  const guidance = element('p');
  guidance.id = 'guidance';
  line.append(element('strong', 'Kartu ' + t.names[t.seat]), button(byRank ? 'Urut lambang' : 'Urut angka', () => {
    byRank = !byRank;
    const scroll = felt.scrollTop;
    render();
    document.querySelector(".felt").scrollTop = scroll;
  }));
  const hand = element('div', null, 'hand');
  const cards = t.hand.map((value,i) => ({value,i}));
  if (byRank) cards.sort((a,b) => rank(a.value) - rank(b.value));
  for (const {value,i} of cards) {
    const face = faceOf(value);
    const printed = isPrintedJoker(value);
    const state = handCardState(i, selected, hintMode);
    const card = button(printed ? '' : face.slice(0,-1), () => {
      if (!t.moves) return;
      hintMode = false;
      if (selected.has(i)) selected.delete(i); else selected.add(i);
      if (!selected.size || selected.size >= 3) target = -1;
      update();
    }, 'face ' + color(face) + (printed ? ' joker-face ' + (value === 54 ? 'joker-black' : 'joker-color') : '') + (state ? ' ' + state : ''));
    if (printed) card.append(jokerArt(value),
      element('span', 'JOKER' + (value === 54 ? '☆' : '★'), 'joker-word'));
    else card.append(element('span', face.slice(-1)));
    card.dataset.index = i;
    card.setAttribute('aria-label', printed ? jokerName(value) : face);
    hand.append(card);
  }
  const actions = element('div', null, 'actions');
  if (t.moves?.length) {
    const play = button('Turunkan', choose, 'gold');
    play.id = 'play';
    actions.append(button('Batal', () => {
      hintMode = false; selected.clear(); target = -1; update();
    }), button('Petunjuk', hint), play);
  } else if (t.moves) actions.append(button('Lewat', () => {
    hintMode = false; send('play');
  }, 'gold'));
  rack.append(line, guidance, hand, actions);
  $('desk').append(heading, players, felt, rack);
  if (t.code) $('desk').append(chatPanel(t), sharePanel(t.code));
  update();
}
function rank(c) { return c >= 52 ? c : c % 13; }
function color(face) { return /[★☆]/.test(face) ? 'wild' : /[♥♦]/.test(face) ? 'red' : ''; }
function hint() {
  const move = table.moves[table.hint];
  target = move.target;
  selected.clear();
  for (const card of move.cards) selected.add(table.hand.findIndex((v,i) => v === card && !selected.has(i)));
  hintMode = true;
  update();
  revealTarget();
}
function revealTarget() {
  const row = document.querySelector('.group.selected');
  if (row) {
    const felt = row.parentElement;
    if (felt.scrollHeight > felt.clientHeight) {
      felt.scrollTop = row.offsetTop - (felt.clientHeight - row.offsetHeight) / 2;
    } else row.scrollIntoView({block:'center'});
  }
}
// Pure selection logic. A tapped group narrows extensions to that group,
// but it must never block a new group (pok/seri baru): three or more cards
// can only be a new group. That trap rejected a valid pok 7-7-7 with
// "Seri penuh" on 28 Dec 2026. Sambung itself has no five-card cap; only
// opening a new run drops at most five cards at once.
function matchesFor(moves, hand, selectedIndexes, targetGroup) {
  const cards = [...selectedIndexes].map(i => hand[i]).sort((a,b) => a-b).join();
  const same = moves.filter(m => m.cards.join() === cards);
  // Narrow to the tapped group only while it can actually take these cards.
  // Otherwise (full run, wrong suit) redirect to any group that can, plus a
  // new group, instead of leaving the player at a dead end.
  if (targetGroup < 0 || !same.some(m => m.target === targetGroup)) return same;
  return same.filter(m => m.target < 0 || m.target === targetGroup);
}
// Legal subset inside an invalid selection (screenshot 28 Dec 2026
// 14:04 WIB: 7♠ 7♠ 7♣ ★ A♠★ selected, Turunkan dead). The pok that
// can drop is 7♠+7♣+one joker; guidance must name it, not go generic.
function subsetMoveFor(moves, selectedCards) {
  let best = null;
  for (const move of moves || []) {
    if (move.cards.length >= selectedCards.length) continue;
    const rest = [...selectedCards];
    let inside = true;
    for (const card of move.cards) {
      const at = rest.indexOf(card);
      if (at < 0) { inside = false; break; }
      rest.splice(at, 1);
    }
    if (!inside) continue;
    if (!best || move.cards.length > best.cards.length
        || (move.cards.length === best.cards.length
            && best.target >= 0 && move.target < 0)) best = move;
  }
  if (!best) return '';
  if (best.target < 0)
    return (best.kind === 'pok' ? 'Pok' : 'Seri') + ' bisa turun: pilih '
      + best.label + ' saja, lepas kartu lain yang terpilih.';
  return 'Sambung kelompok ' + (best.target + 1)
    + ' bisa: lepas kartu lain yang terpilih, sisakan yang cocok.';
}
// Why a same-rank selection is not a pok (BangBoss, 29 Dec 2026
// 23:08 + 23:13 WIB): pok is 3-5 cards at once, suits may repeat
// (2♠+2♠+2♥ is legal) and jokers are unlimited inside a pok
// (2+2+3 joker, 1 card + 4 joker, even all-joker). Only fewer
// than 3 or more than 5 cards is blamed.
function pokGuide(selectedCards) {
  const cards = selectedCards || [];
  const plain = cards.filter(c => c < 52);
  if (plain.length && plain.some(c => c % 13 !== plain[0] % 13)) return '';
  const rankLabel = plain.length ? faceOf(plain[0]).slice(0, -1) + ' ' : '';
  if (cards.length > 5)
    return 'Pok ' + rankLabel + 'maksimal 5 kartu sekali turun. '
      + 'Pilih 3–5 kartu saja, sisanya isi Pok di meja maksimal 2 kartu per giliran.';
  if (cards.length < 3)
    return 'Pok ' + rankLabel + 'perlu minimal 3 kartu sekali turun. '
      + 'Joker bebas berapa saja, mis. 2 kartu + 1 joker atau 1 kartu + 2 joker.';
  return '';
}
// One plain card plus jokers (5★★) is not a run (BangBoss, 29 Dec
// 2026 23:48 WIB): a new run needs at least two plain anchor cards,
// so that selection falls to a Pok of the plain card's rank.
function anchorGuide(selectedCards) {
  const cards = selectedCards || [];
  const plain = cards.filter(c => c < 52);
  if (cards.length < 3 || plain.length !== 1) return '';
  return 'Seri butuh minimal 2 kartu biasa berjangkar, jadi '
    + faceOf(plain[0]) + ' + joker jatuhnya Pok '
    + faceOf(plain[0]).slice(0, -1) + '.';
}
function guidanceFor(state) {
  const {valid, targetGroup, selectedCount, opened, subset, pok, anchor} = state;
  if (valid.length && anchor && valid.every(m => m.target < 0 && m.kind === 'pok'))
    return anchor + ' Siap: ' + valid[0].label;
  if (!valid.length && anchor && !subset) return anchor;
  if (!valid.length && subset) return subset;
  if (!valid.length && pok) return pok;
  const extensions = [...new Set(valid.filter(m => m.target >= 0).map(m => m.target))];
  const fresh = valid.filter(m => m.target < 0);
  if (valid.length && extensions.length && targetGroup >= 0 && !extensions.includes(targetGroup))
    return 'Kelompok ' + (targetGroup+1) + ' tidak bisa disambung kartu ini. ' +
      'Sambung ke kelompok ' + extensions.map(i => i+1).join(' atau ') + ': ' + valid[0].label + '.';
  if (valid.length > 1) {
    // Lone joker: every legal run end and pok is a choice (BangBoss
    // 28 Dec 2026 14:06 WIB) — name them all, never just the first.
    const choices = [...new Map(valid.map(m => [m.target + ':' + m.label,
      (m.target >= 0 ? 'Kelompok ' + (m.target + 1) + ' · '
        : m.kind === 'pok' ? 'Pok baru · ' : 'Seri baru · ') + m.label])).values()];
    if (choices.length > 1)
      return choices.length + ' pilihan: ' + choices.join(' · ')
        + '. Tekan Sambung untuk memilih.';
  }
  if (valid.length && extensions.length === 1 && !fresh.length)
    return 'Sambung kelompok ' + (extensions[0]+1) + ': ' + valid[0].label;
  if (valid.length) return 'Siap: ' + valid[0].label;
  if (selectedCount > 5)
    return 'Open kelompok baru maksimal 5 kartu sekali turun, seri maupun Pok. ' +
      'Pilih 3–5 kartu, atau ketuk kelompok di meja untuk menyambung selebihnya.';
  if (targetGroup >= 0)
    return 'Kelompok ' + (targetGroup+1) + ' · Pilih kartu yang cocok untuk menyambung ' +
      '(1–2 kartu urutan di satu ujung seri saja, tanpa batas total lima).';
  if (!opened) return 'Buka dengan 3–5 kartu berurutan satu lambang.';
  if (selectedCount === 1 || selectedCount === 2)
    return 'Kartu ini tidak bisa disambung ke kelompok mana pun. Pilih kartu lain, atau 3+ kartu untuk pok/seri baru.';
  return 'Buat seri, pok (3–5 kartu sama angka sekali turun, lambang boleh dobel), atau ketuk kelompok untuk menyambung.';
}
// Only a full run flips into one stacked card: exactly 2..Ace or
// Ace..K, thirteen ranks ("penuh itu 2 - As , atau As - K", BangBoss
// 28 Dec 2026); spades 2..K, twelve ranks, because the Ace of Spades
// is a joker and never part of a spade run (29 Dec 2026 23:48 WIB).
// It is locked and cannot be extended at either end.
// A run that is not full yet stays open with every card visible,
// however long it grows. A joker completing the thirteenth rank keeps
// its star in the range, e.g. 2♦–★A♦ or ★2♦–A♦.
function stackInfo(label, isRun) {
  const faces = label.split(/\s+/).filter(Boolean);
  const rank = face => face.replace(/[★☆]/, '').slice(0, -1);
  const first = rank(faces[0] || ''), last = rank(faces[faces.length-1] || '');
  const suit = (faces[faces.length-1] || '').slice(-1);
  const full = suit === '♠'
    ? faces.length === 12 && first === '2' && last === 'K'
    : faces.length === 13
      && ((first === '2' && last === 'A') || (first === 'A' && last === 'K'));
  if (!isRun || !full) return null;
  return {faces, count: faces.length, range: faces[0] + '–' + faces[faces.length-1],
    top: faces[faces.length-1]};
}
function matches() {
  return matchesFor(table.moves, table.hand, selected, target);
}
function selectionKey() {
  const {id, match, revision, seat, turn, hand} = table;
  return JSON.stringify([id, match, revision, seat, turn, hand]);
}
function restoreSelection() {
  selected.clear();
  target = -1;
  hintMode = false;
  const saved = storage('sessionStorage', 'selection');
  storage('sessionStorage', 'selection', '');
  if (!table.moves?.length || !saved) return;
  let data;
  try { data = JSON.parse(saved); } catch { return; }
  if (data?.key !== selectionKey() || !Array.isArray(data.cards)
      || !data.cards.every(i => Number.isInteger(i) && i >= 0 && i < table.hand.length)
      || !Number.isInteger(data.target) || data.target < -1 || data.target >= table.groups.length) return;
  selected = new Set(data.cards);
  target = data.target;
  byRank = !!data.byRank;
  hintMode = !!data.hintMode && selected.size > 0;
}
function update() {
  storage('sessionStorage', 'selection', JSON.stringify({
    key:selectionKey(), cards:[...selected], target, byRank, hintMode
  }));
  document.querySelectorAll('.face').forEach(node => {
    const index = Number(node.dataset.index);
    const state = handCardState(index, selected, hintMode);
    node.classList.toggle('selected', state === 'selected');
    node.classList.toggle('dim', state === 'dim');
    node.setAttribute('aria-pressed', state === 'selected');
  });
  let text;
  if (table.waiting && table.waiting[table.seat])
    text = 'Kamu sudah dilewatkan otomatis ronde ini. Menunggu ronde berikutnya — kursimu tetap milikmu.';
  else if (!table.moves) text = 'Menunggu giliranmu…';
  else if (!table.moves.length) {
    const pok = pokGuide([...selected].map(i => table.hand[i]));
    const anchor = anchorGuide([...selected].map(i => table.hand[i]));
    text = (anchor || pok) ? (anchor || pok) + ' ' + passMessage(table)
      : passMessage(table);
  }
  else {
    const valid = matches();
    const extensions = [...new Set(valid.filter(move => move.target >= 0).map(move => move.target))];
    const focus = extensions.length === 1 && valid.every(move => move.target >= 0) ? extensions[0]
      : target >= 0 ? target : -1;
    document.querySelectorAll('.group').forEach((node,i) => node.classList.toggle('selected', i === focus));
    $('play').disabled = !valid.length;
    const choices = [...new Map(valid.map(m => [m.target + ':' + m.label, m])).values()];
    const verb = valid.length && valid.every(move => move.target >= 0) ? 'Sambung' : 'Turunkan';
    $('play').textContent = !valid.length ? 'Turunkan'
      : choices.length > 1 ? verb + ' · ' + choices.length + ' pilihan'
      : choices[0].cards.length >= 20 ? verb + ' semua 20 kartu'
      : verb + ' ' + choices[0].cards.map(faceOf).join(' ');
    const placements = [...new Set(valid.map(move => move.joker).filter(Boolean))];
    text = guidanceFor({valid, targetGroup: target,
      selectedCount: selected.size, opened: table.opened,
      subset: valid.length ? '' : subsetMoveFor(table.moves,
        [...selected].map(i => table.hand[i])),
      pok: valid.length ? '' : pokGuide(
        [...selected].map(i => table.hand[i])),
      anchor: anchorGuide([...selected].map(i => table.hand[i]))});
    if (placements.length > 1 && focus >= 0 && valid.length)
      text += ' Joker bisa menjadi ' + placements.join(' atau ') + '.';
  }
  $('guidance').textContent = text;
}
function choose() {
  const choices = [...new Map(matches().map(m => [m.target + ':' + m.label,m])).values()];
  function submit(move) {
    hintMode = false;
    $('picker').close();
    pendingMoveKind = soundKindForMove(move);
    pendingFlyCards = [...document.querySelectorAll('.face.selected')].map(node => {
      const rect = node.getBoundingClientRect();
      return {text:node.getAttribute('aria-label') || node.textContent.trim(),
        cls:node.className.includes('red') ? 'red' : '',
        left:rect.left, top:rect.top, width:rect.width, height:rect.height};
    });
    send('play', {move:table.moves.indexOf(move)});
  }
  if (choices.length === 1) return submit(choices[0]);
  $('pickerTitle').textContent = choices.some(m => m.kind === 'pok')
    ? 'Pilih sambungan: seri atau Pok' : 'Pilih posisi joker';
  $('choices').replaceChildren(...choices.map(m => button(
    (m.target >= 0 ? 'Sambung kelompok ' + (m.target+1) + ' · ' : 'Kelompok baru · ') + m.label.replaceAll('JOKER★', 'JOKER WARNA★').replaceAll('JOKER☆', 'JOKER HITAM☆'), () => submit(m))));
  $('picker').showModal();
}

function readRows(store, key) {
  try {
    const rows = JSON.parse(storage(store, key) || '[]');
    return Array.isArray(rows) ? rows : null;
  } catch { return null; }
}
function pointDetails(round, lines) {
  const box = element('details');
  box.append(element('summary', 'Rincian poin ronde ' + round));
  lines.forEach(line => box.append(element('p', line)));
  return box;
}
function showHistory() {
  const rows = readRows('localStorage', 'songLog');
  if (!rows) {
    $('history').textContent = 'Log lama tidak dapat dibaca. Data tetap disimpan.';
    return;
  }
  $('history').replaceChildren(...rows.map(row => {
    const entry = element('article');
    entry.append(element('pre', row?.text));
    if (Array.isArray(row?.rounds)) {
      for (const round of row.rounds) {
        if (Array.isArray(round?.lines)) entry.append(pointDetails(round.number, round.lines));
      }
    }
    return entry;
  }));
  if (!rows.length) $('history').textContent = 'Belum ada pertandingan selesai.';
}
// Rekap per ronde as a real table (BangBoss, 28 Dec 2026): one row per
// player in total-points ranking order, one column per round of the
// match plus Total. Rounds not played yet are an em dash.
function recapTable(names, scores, rounds) {
  const totalRounds = Math.max(rounds || 0, scores.length);
  const headers = ['Pemain',
    ...Array.from({length: totalRounds}, (_, r) => 'Ronde ' + (r + 1)), 'Total'];
  const rows = names.map((name, i) => ({
      name, i, total: scores.reduce((sum, row) => sum + row[i], 0)}))
    .sort((a, b) => b.total - a.total || a.i - b.i)
    .map(({name, i, total}) => ({name,
      cells: Array.from({length: totalRounds},
        (_, r) => r < scores.length ? String(scores[r][i]) : '—'),
      total: String(total)}));
  return {headers, rows};
}
function recapTableView(names, scores, rounds) {
  const data = recapTable(names, scores, rounds);
  const wrap = element('div', null, 'recap-wrap');
  const table = element('table', null, 'recap-table');
  const head = element('tr');
  data.headers.forEach(text => head.append(element('th', text)));
  const thead = element('thead');
  thead.append(head);
  const tbody = element('tbody');
  data.rows.forEach(row => {
    const tr = element('tr');
    tr.append(element('th', row.name));
    row.cells.forEach(text => tr.append(element('td', text)));
    tr.append(element('td', row.total, 'recap-total'));
    tbody.append(tr);
  });
  table.append(thead, tbody);
  wrap.append(table);
  return wrap;
}
// PvP next-round opener: highest points in the previous round, ties
// scanned from the previous opener (round 1 opener is seat 0). Mirrors
// Game.nextFirstPlayer on the room server.
function nextFirstPlayer(scores) {
  let first = 0;
  for (const row of scores) {
    let best = first;
    for (let offset = 1; offset < row.length; offset++) {
      const seat = (first + offset) % row.length;
      if (row[seat] > row[best]) best = seat;
    }
    first = best;
  }
  return first;
}

// Result image (BangBoss, 28 Dec 2026): Simpan gambar / Bagikan on the
// result screen render a PNG from result data — ranking, per-round
// recap, last-round point details, plus room detail, play time and
// duration. Timing is recorded by the server (room server for PvP,
// web server for solo); 0 means an old server, labelled honestly.
// The image never carries a seat token.
function formatDuration(ms) {
  const seconds = Math.max(0, Math.floor(ms / 1000));
  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor(seconds % 3600 / 60);
  const rest = seconds % 60;
  if (hours) return hours + ' j ' + String(minutes).padStart(2, '0') + ' mnt';
  if (minutes) return minutes + ' mnt ' + String(rest).padStart(2, '0') + ' dtk';
  return rest + ' dtk';
}
function formatDateTimeID(ms) {
  return new Intl.DateTimeFormat('id-ID', {day:'numeric', month:'short', year:'numeric',
    hour:'2-digit', minute:'2-digit', hour12:false, timeZoneName:'short'})
    .format(new Date(ms)).replace(' pukul ', ', ').replace('.', ':');
}
function resultImageModel(t, now) {
  const title = t.finished ? 'Peringkat akhir' : 'Hasil ronde ' + t.round;
  const roomDetail = t.code
    ? 'PvP · Ruang ' + t.code + ' · Host: ' + t.names[0] + ' · Pemain: ' + t.names.join(', ')
    : 'Lawan komputer · ' + t.names[0] + ' vs ' + t.names.slice(1).join(', ');
  const startedAt = t.startedAt || 0, roundStartedAt = t.roundStartedAt || 0;
  const finishedAt = t.finishedAt || now;
  const timeLine = startedAt
    ? 'Mulai ' + formatDateTimeID(startedAt) + ' · Selesai ' + formatDateTimeID(finishedAt)
    : 'Selesai ' + formatDateTimeID(finishedAt);
  const durationLine = startedAt && finishedAt >= startedAt
    ? 'Durasi permainan: ' + formatDuration(finishedAt - startedAt)
    : roundStartedAt && finishedAt >= roundStartedAt
      ? 'Durasi ronde ini: ' + formatDuration(finishedAt - roundStartedAt)
      : 'Durasi: tidak tercatat (sesi lama)';
  let rank;
  const ranking = t.names.map((name, i) => ({name, i,
      total: t.scores.reduce((sum, row) => sum + row[i], 0)}))
    .sort((a, b) => b.total - a.total || a.i - b.i)
    .map((row, i, all) => {
      if (!i || row.total !== all[i - 1].total) rank = i + 1;
      return {rank, name: row.name, total: row.total};
    });
  const recap = recapTable(t.names, t.scores, t.rounds);
  const details = (t.details || []).map((detail, i) => t.names[i] + ': ' + detail);
  const stamp = new Date(finishedAt);
  const pad = n => String(n).padStart(2, '0');
  const fileName = 'song-leng-hasil-' + (t.finished ? 'akhir' : 'ronde-' + t.round) + '-'
    + stamp.getFullYear() + pad(stamp.getMonth() + 1) + pad(stamp.getDate())
    + '-' + pad(stamp.getHours()) + pad(stamp.getMinutes()) + '.png';
  const summary = ['SONG LENG · ' + title, t.result, roomDetail, timeLine, durationLine, '',
    'Peringkat berdasarkan total poin',
    ...ranking.map(row => row.rank + '. ' + row.name + '   ' + row.total), '',
    'Rekap per ronde',
    ...recap.rows.map(row => row.name + ': ' + row.cells.join(' · ') + ' · Total ' + row.total),
    '', 'Rincian poin ronde ' + t.round, ...details].join('\n');
  return {title, result: t.result, roomDetail, timeLine, durationLine,
    meta: [roomDetail, timeLine, durationLine], ranking, recap, details,
    round: t.round, fileName, summary};
}
function drawResultImage(model) {
  const W = 1080, M = 56, width = W - 2 * M;
  const canvas = document.createElement('canvas');
  const ctx = canvas.getContext('2d');
  const wrap = (text, font, max) => {
    ctx.font = font;
    const lines = [];
    let line = '';
    for (const word of String(text).split(/\s+/)) {
      if (line && ctx.measureText(line + ' ' + word).width > max) {
        lines.push(line);
        line = word;
      } else line = line ? line + ' ' + word : word;
    }
    if (line) lines.push(line);
    return lines;
  };
  const metaFont = '30px system-ui', detailFont = '28px system-ui';
  const metaLines = model.meta.flatMap(line => wrap(line, metaFont, width));
  const detailLines = model.details.flatMap(line => wrap(line, detailFont, width));
  const recapRows = model.recap.rows.length + 1;
  canvas.width = W;
  canvas.height = 300 + metaLines.length * 42 + 70 + model.ranking.length * 60
    + 80 + recapRows * 54 + 80 + detailLines.length * 40 + 70;
  const H = canvas.height;
  const grad = ctx.createLinearGradient(0, 0, 0, H);
  grad.addColorStop(0, '#0d3b2e');
  grad.addColorStop(1, '#06231c');
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, W, H);
  ctx.strokeStyle = '#c9a24b';
  ctx.lineWidth = 4;
  ctx.strokeRect(18, 18, W - 36, H - 36);
  let y = 104;
  ctx.fillStyle = '#ffda89';
  ctx.font = 'bold 58px Georgia, serif';
  ctx.fillText('♠ SONG LENG', M, y);
  y += 76;
  ctx.fillStyle = '#fffaf0';
  ctx.font = 'bold 46px Georgia, serif';
  ctx.fillText(model.title, M, y);
  y += 56;
  ctx.font = '34px system-ui';
  ctx.fillStyle = '#a2debf';
  ctx.fillText(model.result, M, y);
  y += 58;
  ctx.font = metaFont;
  ctx.fillStyle = '#e8f2e4';
  for (const line of metaLines) { ctx.fillText(line, M, y); y += 42; }
  y += 28;
  ctx.fillStyle = '#ffda89';
  ctx.font = 'bold 36px system-ui';
  ctx.fillText('Peringkat berdasarkan total poin', M, y);
  y += 24;
  for (const row of model.ranking) {
    y += 60;
    ctx.fillStyle = row.rank === 1 ? '#c9a24b' : 'rgba(255,255,255,.08)';
    ctx.beginPath();
    ctx.roundRect(M, y - 44, width, 54, 12);
    ctx.fill();
    ctx.fillStyle = row.rank === 1 ? '#06231c' : '#fffaf0';
    ctx.font = 'bold 34px system-ui';
    ctx.fillText(row.rank + '. ' + row.name, M + 22, y - 6);
    ctx.textAlign = 'right';
    ctx.fillText(String(row.total), W - M - 22, y - 6);
    ctx.textAlign = 'left';
  }
  y += 76;
  ctx.fillStyle = '#ffda89';
  ctx.font = 'bold 36px system-ui';
  ctx.fillText('Rekap per ronde', M, y);
  y += 24;
  const cols = model.recap.headers.length;
  const nameW = Math.min(280, width * .3);
  const colW = (width - nameW) / (cols - 1);
  const cell = (text, x, yy, align, color, bold) => {
    ctx.fillStyle = color;
    ctx.font = (bold ? 'bold ' : '') + (cols > 8 ? '24px' : '28px') + ' system-ui';
    ctx.textAlign = align;
    ctx.fillText(text, x, yy, align === 'left' ? nameW - 16 : colW - 10);
    ctx.textAlign = 'left';
  };
  // Real ruled table, mirroring .recap-table on the result screen:
  // dark gold header, alternating rows, gold Total column, full grid.
  const rowH = 54, tableTop = y + 14;
  const tableRow = (cells, yy, head, index) => {
    ctx.fillStyle = head ? '#061d20'
      : index % 2 ? 'rgba(255,255,255,.05)' : 'rgba(0,0,0,.14)';
    ctx.fillRect(M, yy - 40, width, rowH);
    if (!head) { // Total column tint, under the grid lines
      ctx.fillStyle = 'rgba(201,162,75,.16)';
      ctx.fillRect(M + nameW + colW * (cols - 2), yy - 40, colW, rowH);
    }
    cells.forEach((text, i) => {
      const last = i === cells.length - 1;
      cell(text, i === 0 ? M + 16 : M + nameW + colW * i - 14, yy,
        i === 0 ? 'left' : 'right',
        head || last ? '#ffda89' : '#fffaf0', head || last || i === 0);
    });
  };
  y += rowH;
  tableRow(model.recap.headers, y, true, 0);
  model.recap.rows.forEach((row, index) => {
    y += rowH;
    tableRow([row.name, ...row.cells, row.total], y, false, index);
  });
  const tableBottom = tableTop + rowH * recapRows;
  ctx.strokeStyle = 'rgba(255,255,255,.28)';
  ctx.lineWidth = 2;
  ctx.beginPath();
  for (let r = 1; r < recapRows; r++) { // row lines
    ctx.moveTo(M, tableTop + rowH * r);
    ctx.lineTo(W - M, tableTop + rowH * r);
  }
  for (let c = 1; c < cols; c++) { // column lines
    const x = M + nameW + colW * (c - 1);
    ctx.moveTo(x, tableTop);
    ctx.lineTo(x, tableBottom);
  }
  ctx.stroke();
  ctx.strokeStyle = 'rgba(255,218,137,.65)';
  ctx.lineWidth = 3;
  ctx.strokeRect(M, tableTop, width, rowH * recapRows);
  y += 76;
  ctx.fillStyle = '#ffda89';
  ctx.font = 'bold 36px system-ui';
  ctx.fillText('Rincian poin ronde ' + model.round, M, y);
  y += 52;
  ctx.font = detailFont;
  ctx.fillStyle = '#e8f2e4';
  for (const line of detailLines) { ctx.fillText(line, M, y); y += 40; }
  return canvas;
}
function resultImageBlob(model) {
  return new Promise((resolve, reject) =>
    drawResultImage(model).toBlob(blob => blob ? resolve(blob) : reject(Error()), 'image/png'));
}
async function saveResultImage(model) {
  try {
    const blob = await resultImageBlob(model);
    const link = element('a');
    link.download = model.fileName;
    link.href = URL.createObjectURL(blob);
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 4000);
    notice('Gambar hasil tersimpan: ' + model.fileName);
  } catch {
    notice('Gagal membuat gambar hasil. Coba lagi.');
  }
}
async function shareResultImage(model) {
  try {
    const blob = await resultImageBlob(model);
    const file = new File([blob], model.fileName, {type:'image/png'});
    if (navigator.canShare?.({files:[file]})) {
      await navigator.share({title:'SONG LENG · ' + model.title,
        text:model.summary, files:[file]});
      return;
    }
    // No file share here: download the PNG and copy the text summary.
    await saveResultImage(model);
    const copied = await copyText(model.summary);
    notice('Browser ini tidak bisa membagikan berkas gambar. PNG diunduh'
      + (copied ? ' dan ringkasan hasil tersalin.' : '.'));
  } catch (error) {
    if (error?.name !== 'AbortError') notice('Gagal membagikan gambar hasil. Coba Simpan gambar.');
  }
}

function results() {
  const t = table;
  const panel = element('div', null, 'panel center result-panel');
  const title = t.finished ? 'Peringkat akhir' : 'Hasil ronde ' + t.round;
  panel.append(element('h2', title));
  const iWon = t.names[t.seat] && t.result.startsWith(t.names[t.seat] + ' menang');
  if (iWon) {
    panel.append(element('div', '♛', 'winner-crown'));
    if (!reducedMotion()) {
      const confetti = element('div', null, 'confetti');
      confetti.setAttribute('aria-hidden', 'true');
      for (let i = 0; i < 42; i++) {
        const piece = element('i');
        piece.style.left = ((i * 37) % 100) + '%';
        piece.style.animationDelay = ((i * 53) % 900) + 'ms';
        piece.style.animationDuration = (1900 + (i * 71) % 1300) + 'ms';
        piece.style.transform = 'rotate(' + ((i * 47) % 360) + 'deg)';
        confetti.append(piece);
      }
      panel.append(confetti);
    }
    const winKey = t.match + ':' + t.round + ':' + t.finished;
    if (lastWinCue !== winKey) {
      lastWinCue = winKey;
      playSound('menang');
      vibrate([45, 60, 90]);
    }
  }
  panel.append(element('p', 'Ronde ' + t.round + ' · ' + t.result));
  const points = t.details.map((detail,i) => t.names[i] + ': ' + detail);
  const details = pointDetails(t.round, points);
  const rounds = (readRows('sessionStorage', 'roundPoints') || [])
    .filter(row => row?.table === t.id && row.number < t.round);
  rounds.push({table:t.id, number:t.round, lines:points});
  storage('sessionStorage', 'roundPoints', JSON.stringify(rounds));
  if (!t.scores.length) {
    panel.append(element('p', 'Server lama tidak mengirim semua poin. Peringkat tidak tersedia.'), details,
      button('Kembali', home, 'gold'));
    $('desk').append(panel);
    if (t.code) $('desk').append(chatPanel(t));
    return;
  }
  panel.append(element('h3', 'Peringkat berdasarkan total poin'));
  const ranking = t.names.map((name,i) => ({name, i, total:t.scores.reduce((sum,row) => sum+row[i],0)}))
    .sort((a,b) => b.total-a.total);
  let rank;
  const lines = ['SONG LENG · ' + title, 'Ronde ' + t.round + ' · ' + t.result, 'Total poin'];
  ranking.forEach(({name,total},i) => {
    if (!i || total !== ranking[i-1].total) rank = i+1;
    const line = rank + '. ' + name + '   ' + total;
    lines.push(line);
    panel.append(element('div', line, 'row'));
  });
  const recap = ['Rekap per ronde', ...ranking.map(({name,i}) => name + ': ' + t.scores.map(row => row[i]).join(' · '))];
  panel.append(element('h3', 'Rekap per ronde'));
  panel.append(recapTableView(t.names, t.scores, t.rounds));
  if (t.code && !t.finished && t.scores.length) {
    panel.append(element('p', 'Ronde berikutnya: ' +
      t.names[nextFirstPlayer(t.scores)] +
      ' turun pertama (poin tertinggi ronde ini).', 'next-first'));
  }
  panel.append(details);
  const imageModel = resultImageModel(t, Date.now());
  const imageActions = element('div', null, 'actions');
  imageActions.append(button('Simpan gambar', () => saveResultImage(imageModel)),
    button('Bagikan', () => shareResultImage(imageModel)));
  panel.append(imageActions);
  const actions = element('div', null, 'actions');
  if (t.finished) {
    const text = [...lines, '', ...recap].join('\n');
    const log = readRows('localStorage', 'songLog');
    if (log && !log.some(row => row?.id === t.match)) {
      const entry = {id:t.match, text, rounds:rounds.map(({number, lines}) => ({number, lines}))};
      storage('localStorage', 'songLog', JSON.stringify([entry, ...log].slice(0,20)));
    }
    actions.append(button('Kembali', home, 'gold'));
  } else if (t.code) actions.append(element('p','Ronde berikutnya dimulai otomatis dalam sekitar 15 detik.'));
  else actions.append(button('Ronde berikutnya', () => send('next'), 'gold'));
  panel.append(actions);
  $('desk').append(panel);
  if (t.code) $('desk').append(chatPanel(t));
}
// Spectators never receive or use a player session.
let watching;
function startWatching(code, stream = '') {
  if (busy || watching) return;
  if (!/^[0-9]{8}$/.test(code)) return notice('Nomor ruang harus 8 digit.');
  watching = {code, stream, controller:new AbortController()};
  $('home').hidden = true;
  $('desk').hidden = $('leave').hidden = false;
  $('status').textContent = 'TONTON · ' + code;
  $('leave').textContent = 'Kembali';
  $('desk').replaceChildren();
  notice('Menghubungkan…');
  refreshWatch(watching);
}

async function refreshWatch(view) {
  try {
    const response = await fetch('/game', {
      method:'POST', headers:{'X-Song-Leng':'1'}, signal:view.controller.signal,
      body:new URLSearchParams({op:'watch', code:view.code})
    });
    if (!response.ok) throw Error();
    const data = await response.json();
    if (view !== watching) return;
    if (data.error || !data.watching || data.code !== view.code || (view.stream && view.stream !== data.stream)) {
      home();
      mode(false, true);
      $('setup').elements.code.value = view.code;
      notice(data.error || 'Pertandingan sudah berakhir.');
      return;
    }
    view.stream = data.stream;
    storage('sessionStorage', 'watchRoom', view.code + ':' + view.stream);
    notice('');
    const presence = JSON.stringify([data.disconnected, data.waiting,
      data.turnSecondsLeft >= 0]);
    if (view.revision !== data.revision || view.presence !== presence) {
      renderWatch(data);
      view.revision = data.revision;
      view.presence = presence;
    } else armTurnTimer(data.over ? -1 : data.turnSecondsLeft);
    if (data.finished) return;
  } catch {
    if (view !== watching) return;
    notice('Siaran terputus. Mencoba kembali…');
  }
  timer = setTimeout(() => refreshWatch(view), 2000);
}

function renderWatch(t) {
  armTurnTimer(t.over ? -1 : t.turnSecondsLeft);
  const panel = element('div', null, 'watch-panel');
  const banner = element('div', null, 'row');
  banner.append(element('h2', t.finished ? 'Pertandingan selesai' : t.started ? 'Meja langsung' : 'Menunggu pemain'),
    element('span', 'Hanya menonton', 'watch-label'));
  panel.append(banner);
  if (!t.started) {
    const lobby = element('div', null, 'panel center');
    const count = t.names.filter(Boolean).length;
    lobby.append(element('h3', count + ' / 5 pemain · ' + t.rounds + ' ronde'));
    t.names.forEach((name, i) => lobby.append(element('div', (i+1) + '. ' + (name || 'Kursi kosong')
      + (name && t.disconnected && t.disconnected[i] ? ' · putus…' : ''), 'row')));
    lobby.append(element('p', count === 5 ? 'Menunggu pembuat ruang memulai.' : 'Meja akan tampil saat permainan dimulai.'));
    panel.append(lobby);
  } else {
    const {heading, players, felt} = board(t);
    panel.append(heading, players, felt);
    if (t.over && !t.finished) panel.append(element('p', 'Menunggu ronde berikutnya.'));
    if (t.scores.length) {
      const scores = element('div', null, 'panel center');
      scores.append(element('h2', t.finished ? 'Peringkat akhir' : 'Peringkat sementara'));
      const ranking = t.names.map((name,i) => ({name, total:t.scores.reduce((sum, row) => sum+row[i], 0)}))
        .sort((a,b) => b.total-a.total);
      let rank;
      ranking.forEach(({name,total},i) => {
        if (!i || total !== ranking[i-1].total) rank = i+1;
        const row = element('div', null, 'row');
        row.append(element('span', rank + '. ' + name), element('strong', total + ' poin'));
        scores.append(row);
      });
      if (t.over && !t.finished && t.scores.length) {
        scores.append(element('p', 'Ronde berikutnya: ' +
          t.names[nextFirstPlayer(t.scores)] +
          ' turun pertama (poin tertinggi ronde ini).', 'next-first'));
      }
      panel.append(scores);
    }
  }
  $('desk').replaceChildren(panel);
}

for (const theme of themeCatalog()) $('themeSelect').add(new Option(theme.name, theme.id));
applyTheme(storage('localStorage', 'songTheme') || 'nusantara', false);
$('themeSelect').onchange = event => applyTheme(event.target.value);
setSoundMuted(storage('localStorage', 'songMuted') === '1', false);
$('soundToggle').onclick = () => {
  setSoundMuted(!soundMuted);
  if (!soundMuted) playSound('giliran');
};
document.addEventListener('pointerdown', ensureAudio, {once:true});
document.addEventListener('keydown', ensureAudio, {once:true});
showHistory();
const shared = parseShareParams(location.search);
const saved = storage('sessionStorage','table');
const savedWatch = storage('sessionStorage', 'watchRoom');
if (shared) {
  // A shared link only pre-fills the room; joining/watching still needs the
  // visitor's own name and tap, never an automatic join.
  mode(shared.mode === 'join', shared.mode === 'tonton');
  $('setup').elements.code.value = shared.code;
  notice(shared.mode === 'join'
    ? 'Ruang ' + shared.code + ' terisi. Isi nama lalu tekan Gabung.'
    : 'Ruang ' + shared.code + ' terisi. Tekan Tonton pertandingan.');
  (shared.mode === 'join' ? $('setup').elements.player : $('begin')).focus();
} else if (saved) send('poll', {id:saved});
else if (parseResume(storage('localStorage', 'songResume'))) {
  resumeTried = true;
  send('resume', parseResume(storage('localStorage', 'songResume')));
} else if (savedWatch) startWatching(...savedWatch.split(':'));
