'use strict';
const $ = id => document.getElementById(id);
let table, busy, timer, target = -1, selected = new Set(), byRank = false;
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
function home() {
  clearTimeout(timer);
  watching?.controller.abort();
  watching = null;
  storage('sessionStorage', 'watchRoom', '');
  $('leave').textContent = 'Keluar';
  document.body.classList.remove('playing');
  storage('sessionStorage', 'table', '');
  storage('sessionStorage', 'selection', '');
  table = null;
  $('desk').hidden = $('leave').hidden = true;
  $('home').hidden = false;
  $('status').textContent = 'MEJA PUBLIK';
  showHistory();
}
function mode(online, spectator = false) {
  $('watch').setAttribute('aria-pressed', spectator);
  $('playerField').hidden = $('roundField').hidden = spectator;
  $('setup').elements.player.disabled = spectator;
  $('setup').elements.code.placeholder = spectator ? 'Masukkan 8 digit nomor ruang' : 'Kosongkan untuk nomor otomatis';
  $('solo').setAttribute('aria-pressed', !online && !spectator);
  $('online').setAttribute('aria-pressed', online);
  $('join').hidden = $('address').hidden = !online;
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
  if (table.finished) return home();
  if (confirm(table.code ? 'Keluar bisa menutup ruang untuk semua pemain. Lanjutkan?' : 'Tinggalkan pertandingan ini?')) send('leave');
};

async function send(op, extra = {}) {
  if (busy) {
    if (busy === 'poll' && op !== 'poll') notice('Sedang menyegarkan meja. Ketuk lagi sebentar.');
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
    if (data.closed || data.error === 'Sesi berakhir.') {
      home();
      if (op !== 'leave') notice('Sesi berakhir. Silakan masuk kembali.');
    } else if (data.id) {
      table = data;
      storage('sessionStorage', 'table', data.id);
      restoreSelection();
      $('picker').close();
      render();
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
function board(t) {
  const heading = element('div', null, 'row');
  heading.append(element('h3', 'Ronde ' + t.round + ' / ' + t.rounds),
    element('h3', t.over ? t.result : t.moves ? 'Giliranmu' : 'Giliran ' + t.names[t.turn]));
  const players = element('div', null, 'players');
  t.names.forEach((name, i) => {
    const seat = element('div', i === t.seat ? 'Kamu' : name, 'player' + (!t.over && i === t.turn ? ' active' : ''));
    seat.title = name;
    const count = element('small', t.sizes[i] + ' kartu');
    const action = element('small', lastAction(t.last[i]));
    seat.append(count, action);
    players.append(seat);
  });
  const felt = element('div', null, 'felt');
  if (!t.groups.length) felt.append(element('div', '♠  ♥  ♣  ♦  ·  Meja kosong', 'empty'));
  t.groups.forEach((group,i) => {
    const row = t.watching ? element('div', null, 'group') : button('', () => {
      if (!t.moves || !t.opened) return;
      target = target === i ? -1 : i;
      update();
    }, 'group');
    row.append(element('b', i+1));
    for (const face of group.split(/\s+/)) row.append(element('span', face, 'mini ' + color(face)));
    felt.append(row);
  });
  return {heading, players, felt};
}

function render() {
  const t = table;
  document.body.classList.toggle('playing', !!t.match && !t.over);
  $('home').hidden = true;
  $('desk').hidden = $('leave').hidden = false;
  $('status').textContent = t.code ? 'RUANG ' + t.code : 'KOMPUTER';
  $('desk').replaceChildren();
  if (!t.match) {
    const lobby = element('div', null, 'panel center');
    lobby.append(element('h2', 'Ruang ' + t.code), element('p', t.rounds + ' ronde · Bagikan link Join ke empat teman, link Tonton ke penonton.'));
    lobby.append(sharePanel(t.code));
    t.names.forEach((name,i) => lobby.append(element('div', (i+1) + '. ' + (name || 'Menunggu…') + (i === t.seat ? ' (kamu)' : ''), 'row')));
    const start = button('Mulai permainan', () => send('start'), 'gold');
    start.disabled = !t.names.every(Boolean);
    const actions = element('div', null, 'actions');
    actions.append(t.seat === 0 ? start : element('p', 'Menunggu pembuat ruang memulai permainan.'));
    lobby.append(actions);
    $('desk').append(lobby);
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
    const face = value === 52 ? '★' : value === 53 ? 'A♠★' :
      'A 2 3 4 5 6 7 8 9 10 J Q K'.split(' ')[value%13] + '♠♥♣♦'[Math.floor(value/13)];
    const card = button(face.slice(0,-1), () => {
      if (!t.moves) return;
      if (selected.has(i)) selected.delete(i); else selected.add(i);
      update();
    }, 'face ' + color(face));
    card.append(element('span', face.slice(-1)));
    card.dataset.index = i;
    card.setAttribute('aria-label', face);
    hand.append(card);
  }
  const actions = element('div', null, 'actions');
  if (t.moves?.length) {
    const play = button('Turunkan', choose, 'gold');
    play.id = 'play';
    actions.append(button('Batal', () => { selected.clear(); target = -1; update(); }), button('Petunjuk', hint), play);
  } else if (t.moves) actions.append(button('Lewat', () => send('play'), 'gold'));
  rack.append(line, guidance, hand, actions);
  $('desk').append(heading, players, felt, rack);
  if (t.code) $('desk').append(sharePanel(t.code));
  update();
}
function rank(c) { return c >= 52 ? c : c % 13; }
function color(face) { return face.includes('★') ? 'wild' : /[♥♦]/.test(face) ? 'red' : ''; }
function hint() {
  const move = table.moves[table.hint];
  target = move.target;
  selected.clear();
  for (const card of move.cards) selected.add(table.hand.findIndex((v,i) => v === card && !selected.has(i)));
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
function matches() {
  const cards = [...selected].map(i => table.hand[i]).sort((a,b) => a-b).join();
  // Like Android: selected cards alone can match an extension; tapping a
  // group only narrows the choice to that group.
  return table.moves.filter(m => (target < 0 || m.target === target) && m.cards.join() === cards);
}
function selectionKey() {
  const {id, match, revision, seat, turn, hand} = table;
  return JSON.stringify([id, match, revision, seat, turn, hand]);
}
function restoreSelection() {
  selected.clear();
  target = -1;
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
}
function update() {
  storage('sessionStorage', 'selection', JSON.stringify({
    key:selectionKey(), cards:[...selected], target, byRank
  }));
  document.querySelectorAll('.face').forEach(node => {
    const on = selected.has(Number(node.dataset.index));
    node.classList.toggle('selected', on);
    node.setAttribute('aria-pressed', on);
  });
  let text;
  if (!table.moves) text = 'Menunggu giliranmu…';
  else if (!table.moves.length) text = passMessage(table);
  else {
    const valid = matches();
    const extensions = [...new Set(valid.filter(move => move.target >= 0).map(move => move.target))];
    const focus = target >= 0 ? target : extensions.length === 1 ? extensions[0] : -1;
    document.querySelectorAll('.group').forEach((node,i) => node.classList.toggle('selected', i === focus));
    $('play').disabled = !valid.length;
    $('play').textContent = valid.length && valid.every(move => move.target >= 0) ? 'Sambung' : 'Turunkan';
    const placements = [...new Set(valid.map(move => move.joker).filter(Boolean))];
    if (table.fullRuns[target]) text = 'Seri penuh (maksimal 5 kartu). Pilih kelompok lain.';
    else if (placements.length > 1 && focus >= 0) text = 'Kelompok ' + (focus+1) + ' · Joker bisa menjadi ' + placements.join(' atau ') + '.';
    else if (valid.length && focus >= 0 && valid.every(move => move.target === focus))
      text = 'Sambung kelompok ' + (focus+1) + ': ' + valid[0].label;
    else if (valid.length) text = 'Siap: ' + valid[0].label;
    else if (target >= 0) text = 'Kelompok ' + (target+1) + ' · Pilih kartu yang cocok untuk menyambung.';
    else if (!table.opened) text = 'Buka dengan 3–5 kartu berurutan satu lambang.';
    else text = 'Buat seri, kelompok senilai, atau ketuk kelompok untuk menyambung.';
  }
  $('guidance').textContent = text;
}
function choose() {
  const choices = [...new Map(matches().map(m => [m.target + ':' + m.label,m])).values()];
  function submit(move) {
    $('picker').close();
    send('play', {move:table.moves.indexOf(move)});
  }
  if (choices.length === 1) return submit(choices[0]);
  $('choices').replaceChildren(...choices.map(m => button(
    (m.target >= 0 ? 'Kelompok ' + (m.target+1) + ' · ' : '') + m.label, () => submit(m))));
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
function results() {
  const t = table;
  const panel = element('div', null, 'panel center');
  const title = t.finished ? 'Peringkat akhir' : 'Hasil ronde ' + t.round;
  panel.append(element('h2', title));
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
  panel.append(element('pre', recap.join('\n')));
  panel.append(details);
  const actions = element('div', null, 'actions');
  if (t.finished) {
    const text = [...lines, '', ...recap].join('\n');
    const log = readRows('localStorage', 'songLog');
    if (log && !log.some(row => row?.id === t.match)) {
      const entry = {id:t.match, text, rounds:rounds.map(({number, lines}) => ({number, lines}))};
      storage('localStorage', 'songLog', JSON.stringify([entry, ...log].slice(0,20)));
    }
    actions.append(button('Simpan PNG', () => saveImage(text)), button('Kembali', home, 'gold'));
  } else if (t.code) actions.append(element('p','Ronde berikutnya dimulai otomatis dalam sekitar 15 detik.'));
  else actions.append(button('Ronde berikutnya', () => send('next'), 'gold'));
  panel.append(actions);
  $('desk').append(panel);
}
function saveImage(text) {
  const canvas = document.createElement('canvas');
  canvas.width = 1360;
  canvas.height = 940;
  const ctx = canvas.getContext('2d');
  ctx.fillStyle = '#092729';
  ctx.fillRect(0,0,canvas.width,canvas.height);
  ctx.font = 'bold 34px system-ui';
  text.split('\n').forEach((line,i) => {
    ctx.fillStyle = i === 0 || line === 'Rekap per ronde' ? '#ffda89' : '#fffaf0';
    ctx.fillText(line,50,70+i*58,1260);
  });
  const link = element('a');
  link.download = 'song-leng.png';
  link.href = canvas.toDataURL();
  link.click();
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
    if (view.revision !== data.revision) {
      renderWatch(data);
      view.revision = data.revision;
    }
    if (data.finished) return;
  } catch {
    if (view !== watching) return;
    notice('Siaran terputus. Mencoba kembali…');
  }
  timer = setTimeout(() => refreshWatch(view), 2000);
}

function renderWatch(t) {
  const panel = element('div', null, 'watch-panel');
  const banner = element('div', null, 'row');
  banner.append(element('h2', t.finished ? 'Pertandingan selesai' : t.started ? 'Meja langsung' : 'Menunggu pemain'),
    element('span', 'Hanya menonton', 'watch-label'));
  panel.append(banner);
  if (!t.started) {
    const lobby = element('div', null, 'panel center');
    const count = t.names.filter(Boolean).length;
    lobby.append(element('h3', count + ' / 5 pemain · ' + t.rounds + ' ronde'));
    t.names.forEach((name, i) => lobby.append(element('div', (i+1) + '. ' + (name || 'Kursi kosong'), 'row')));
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
      panel.append(scores);
    }
  }
  $('desk').replaceChildren(panel);
}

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
else if (savedWatch) startWatching(...savedWatch.split(':'));
