package id.febby.songleng;

import java.io.*;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static id.febby.songleng.RoomApi.*;

public final class RoomTest {
    static String server;

    private static State send(State s, int action, int move) throws Exception {
        return call(server, action, s.code, s.token, "Ganti", s.revision, move);
    }

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private static void reject(Callable<State> request) throws Exception {
        try {
            request.call();
            throw new AssertionError("Request accepted");
        } catch (Rejected expected) { }
    }

    private static State join(String code, String name) throws Exception {
        return call(server, JOIN, code, "", name, 0, 0);
    }

    private static void readyAll(State... players) throws Exception {
        for (State player : players)
            if (player != null && player.seat != 0) send(player, READY, 1);
    }

    private static State startReady(State host, State... players) throws Exception {
        readyAll(players);
        return send(host, START, 0);
    }

    private static void joinLimits(AtomicLong clock, ExecutorService pool) throws Exception {
        State host = call(server, CREATE, "", "", "Uji", 0, 0);
        for (int i = 0; i < 5; i++) reject(() -> join("00000000", "Pemain"));
        long before = System.nanoTime();
        List<Future<State>> joining = new ArrayList<>();
        for (int i = 1; i < SEATS; i++) {
            String name = i == 1 ? "Pemain" : "Teman " + i;
            joining.add(pool.submit(() -> join(host.code, name)));
        }
        State[] joined = new State[SEATS];
        for (Future<State> f : joining) { State s = f.get(); check(s.seat > 0); joined[s.seat] = s; }
        check(System.nanoTime() - before >= TimeUnit.SECONDS.toNanos(3));
        check(send(host, POLL, 0).count() == SEATS);
        reject(() -> send(host, START, 0)); // belum semua Siap
        readyAll(joined);
        check(send(host, START, 0).count() == SEATS);
        send(host, LEAVE, 0);
        clock.addAndGet(60_000);
        State lobby = call(server, CREATE, "", "", "Uji", 0, 0);
        check(join(lobby.code, "Pemain").count() == 2);
        send(lobby, LEAVE, 0);
        System.out.println("Join pacing, same-name retry and shared Wi-Fi passed");
    }

    private static void disconnects(AtomicLong clock) throws Exception {
        State[] players = new State[SEATS];
        players[0] = call(server, CREATE, "", "", "Host", 0, 0);
        for (int i = 1; i < SEATS; i++) players[i] = join(players[0].code, "Tamu " + i);
        State start = startReady(players[0], players);
        clock.addAndGet(120_000);
        State guest = send(players[1], POLL, 0);
        check(guest.game.turn == 0 && guest.revision == start.revision);
        clock.incrementAndGet();
        State after = send(guest, POLL, 0);
        check(!after.game.over && after.game.turn == 1 && after.game.last[0].equals("PASS"));
        check(after.revision == start.revision + 1 && send(after, POLL, 0).revision == after.revision);
        reject(() -> join(start.code, "Pengganti"));
        reject(() -> send(start, PLAY, 0));
        State host = send(start, POLL, 0);
        check(host.game.hands.get(0).equals(start.game.hands.get(0)));
        check(Arrays.equals(host.names, start.names) && host.game.matchId.equals(start.game.matchId));
        State round = send(after, PLAY, 0);
        check(round.game.turn == 1 && round.game.passes == 4 && round.game.passed[0]);
        for (int i = 2; i < SEATS; i++) check(round.game.last[i].equals("PASS"));
        State resumed = send(host, POLL, 0);
        reject(() -> send(resumed, PLAY, 0));
        check(resumed.game.passed[0] && resumed.game.turn == 1);
        send(resumed, LEAVE, 0);
        State second = call(server, CREATE, "", "", "Host", 0, 0);
        for (int i = 1; i < SEATS; i++) players[i] = join(second.code, "Tamu " + i);
        State played = send(startReady(second, players), PLAY, 0);
        clock.addAndGet(120_000);
        send(second, POLL, 0);
        clock.incrementAndGet();
        State returning = send(players[2], POLL, 0);
        check(returning.game.turn == 2 && returning.revision == played.revision + 1);
        clock.addAndGet(120_001);
        State wake = send(players[2], POLL, 0);
        // Timer giliran seat 2 habis: PASS otomatis, menunggu ronde berikut.
        check(wake.game.turn == 3 && wake.waiting[2] && !wake.game.over);
        clock.addAndGet(600_001);
        reject(() -> send(wake, POLL, 0));
        State lobby = call(server, CREATE, "", "", "Host", 0, 0);
        for (int i = 1; i < SEATS; i++) players[i] = join(lobby.code, "Tamu " + i);
        State active = startReady(lobby, players);
        clock.addAndGet(120_001);
        // Host balik sesudah timer gilirannya habis: sudah PASS otomatis,
        // langkahnya ditolak dan dia menunggu ronde berikutnya.
        reject(() -> send(active, PLAY, 0));
        State paused = send(active, POLL, 0);
        check(paused.waiting[0] && paused.game.turn == 1 && !paused.game.over);
        send(players[1], LEAVE, 0);
        reject(() -> send(paused, POLL, 0));
        System.out.println("Disconnect PASS and reconnection passed");
    }

    // Reconnect PvP (BangBoss, 31 Dec 2026 18:25-18:26 WIB): timer
    // hanya untuk pemain giliran; putus >10 detik ditandai; PASS
    // otomatis 120 detik lalu pemain tetap bisa masuk lagi ke kursi
    // yang sama tetapi menunggu ronde berikutnya; balik sebelum timer
    // habis lanjut main ronde berjalan.
    private static void reconnect(AtomicLong clock) throws Exception {
        clock.addAndGet(61_000);
        State[] players = new State[SEATS];
        players[0] = call(server, CREATE, "", "", "HostPutus", VIS_PRIVATE, 3);
        for (int i = 1; i < SEATS; i++) players[i] = join(players[0].code, "Tamu " + i);
        State start = startReady(players[0], players);
        check(start.turnSecondsLeft == -1 && !start.disconnected[0]);
        clock.addAndGet(11_000);
        State guest = send(players[1], POLL, 0);
        check(guest.disconnected[0] && !guest.disconnected[1]);
        // Timer sembunyi menit pertama walau pemain putus.
        check(guest.turnSecondsLeft == -1);
        clock.addAndGet(19_000);
        guest = send(guest, POLL, 0);
        check(guest.turnSecondsLeft == -1); // detik 30
        clock.addAndGet(29_000);
        guest = send(guest, POLL, 0);
        check(guest.turnSecondsLeft == -1); // detik 59
        clock.addAndGet(1_000);
        guest = send(guest, POLL, 0);
        check(guest.turnSecondsLeft == 60); // detik 60: timer muncul
        clock.addAndGet(59_000);
        guest = send(guest, POLL, 0);
        check(guest.game.turn == 0 && guest.turnSecondsLeft == 1 && !guest.waiting[0]); // detik 119
        clock.addAndGet(1_000);
        guest = send(guest, POLL, 0);
        check(guest.game.turn == 0 && guest.turnSecondsLeft == 0 && !guest.waiting[0]); // detik 120
        clock.incrementAndGet();
        guest = send(guest, POLL, 0);
        check(guest.game.turn == 1 && guest.waiting[0]
                && guest.game.last[0].equals("PASS"));
        // Kursi terkunci: nama lain tidak bisa mengambilnya.
        reject(() -> join(start.code, "Pengganti"));
        // Host masuk lagi dengan token yang sama: kartu utuh, tapi
        // menunggu ronde berikutnya dan tidak bisa turun ronde ini.
        State host = send(start, POLL, 0);
        check(host.waiting[0] && host.game.hands.get(0).equals(start.game.hands.get(0)));
        reject(() -> send(host, PLAY, 0));
        // Giliran berikutnya melewati host tanpa menunggu 120 detik.
        List<Game.Move> moves = guest.game.moves();
        State afterGuest = send(guest, PLAY, moves.isEmpty() ? -1 : moves.indexOf(Game.hint(moves)));
        check(afterGuest.game.turn != 0);
        // Pemain giliran putus 60 detik lalu balik sebelum timer habis:
        // lanjut main ronde berjalan, tidak ditandai menunggu.
        int seat = afterGuest.game.turn;
        clock.addAndGet(60_000);
        State returning = send(players[seat], POLL, 0);
        check(returning.game.turn == seat && !returning.waiting[seat]
                && returning.turnSecondsLeft == 60);
        moves = returning.game.moves();
        State played = send(returning, PLAY, moves.isEmpty() ? -1 : moves.indexOf(Game.hint(moves)));
        check(!played.waiting[seat] && played.turnSecondsLeft == -1); // giliran baru: timer sembunyi lagi
        // Selesaikan ronde; ronde berikutnya host main normal lagi.
        State current = played;
        int turns = 0;
        while (!current.game.over) {
            check(++turns < 510);
            int turn = current.game.turn;
            check(turn != 0);
            State view = send(players[turn], POLL, 0);
            moves = view.game.moves();
            current = send(view, PLAY, moves.isEmpty() ? -1 : moves.indexOf(Game.hint(moves)));
        }
        clock.addAndGet(BREAK_SECONDS * 1000L);
        State next = send(host, POLL, 0);
        check(!next.game.over && !next.waiting[0] && next.roundNumber() == 2);
        send(next, LEAVE, 0);
        System.out.println("Reconnect putus/timer/PASS/menunggu ronde berikut passed");
    }

    private static void table(AtomicLong clock, int rounds) throws Exception {
        clock.addAndGet(60_000);
        State[] players = new State[SEATS];
        State host = players[0] = call(server, CREATE, "", "", "Host", 0, rounds);
        check(host.rounds == rounds && !host.tableId.equals(host.code));
        for (int i = 1; i < SEATS; i++) players[i] = join(host.code, "Tamu " + i);
        State current = startReady(host, players);
        Set<String> deals = new HashSet<>();
        int[][] scores = new int[rounds][SEATS];
        int first = 0;
        for (int r = 0; r < rounds; r++) {
            check(current.roundNumber() == r + 1 && current.rounds == rounds);
            check(current.game.expandedExtensions);
            check(deals.add(current.game.matchId) && current.tableId.equals(host.tableId));
            // PvP: ronde 1 dibuka host; ronde berikutnya dibuka pemain
            // berpoin tertinggi ronde sebelumnya (Game.nextFirstPlayer).
            check(current.game.passes == 0 && !current.game.passed[first]
                    && current.game.turn == first);
            for (List<Integer> hand : current.game.hands) check(hand.size() == 20);
            for (State player : players) {
                State view = send(player, POLL, 0);
                for (int p = 0; p < SEATS; p++) {
                    List<Integer> hand = view.game.hands.get(p);
                    if (p != player.seat) {
                        check(Collections.frequency(hand, -1) == Game.HAND_SIZE);
                        check(view.game.last[p].isEmpty());
                    } else if (r == 0) {
                        check(Collections.frequency(hand, Game.JOKER) +
                                Collections.frequency(hand, Game.WILD_ACE) == 1);
                    }
                }
            }
            if (r == 0) {
                clock.addAndGet(120_000);
                for (int i = 1; i < SEATS; i++) send(players[i], POLL, 0);
                clock.incrementAndGet();
                current = send(host, POLL, 0);
                check(current.game.passed[0] && current.game.turn == 1);
            }
            int turns = 0;
            while (!current.game.over) {
                check(++turns < 510);
                int seat = current.game.turn;
                check(r != 0 || seat != 0);
                State turn = send(players[seat], POLL, 0);
                List<Game.Move> moves = turn.game.moves();
                current = send(turn, PLAY, moves.indexOf(Game.hint(moves)));
            }
            check(current.finished() == (r == rounds - 1));
            check(current.scores.length == r + 1 && current.roundNumber() == r + 1);
            for (int p = 0; p < SEATS; p++) scores[r][p] = current.game.points(p);
            check(Arrays.deepEquals(Arrays.copyOf(scores, r + 1), current.scores));
            first = Game.nextFirstPlayer(scores[r], first);
            State previous = current;
            clock.addAndGet(BREAK_SECONDS * 1000 - 1);
            check(send(previous, POLL, 0).revision == previous.revision);
            clock.incrementAndGet();
            if (!current.finished()) {
                current = send(previous, POLL, 0);
                check(!current.game.over && current.revision == previous.revision + 1);
                reject(() -> send(previous, PLAY, 0));
            }
        }
        for (State player : players) {
            State end = send(player, POLL, 0);
            check(end.finished() && Arrays.deepEquals(scores, end.scores));
            check(end.tableId.equals(host.tableId) && Arrays.equals(end.names, current.names));
        }
        System.out.println("Complete table, PASS reset and identical scores: " + rounds);
    }

    private static Game view(Game game, int seat) throws IOException {
        State state = new State();
        state.seat = seat;
        for (int p = 0; p < SEATS; p++) state.names[p] = game.name(p);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        writeGame(new DataOutputStream(bytes), game, seat);
        return readGame(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())), state);
    }

    private static void bonus(int expected, Integer... cards) throws IOException {
        Game game = new Game(new Random(123));
        game.turn = 3;
        game.opened[3] = cards.length < Game.HAND_SIZE;
        List<Integer> hand = new ArrayList<>(Arrays.asList(cards));
        Collections.sort(hand);
        game.hands.set(3, hand);
        if (expected == 50) game.table.add(new Game.Group(Arrays.asList(1, 2, 3), true, -1));
        List<Game.Move> options = view(game, 3).moves();
        int move = options.indexOf(Game.hint(options));
        if (expected == 150) check(move == options.size() - 1 && options.get(move).openingSong());
        game.play(game.moves().get(move));
        for (int seat = 0; seat < SEATS; seat++) {
            Game result = view(game, seat);
            check(result.over && result.bonus[3] == expected && result.points(3) == expected);
            check(result.table.size() == game.table.size());
            check(result.table.get(0).jokers.equals(game.table.get(0).jokers));
            check(result.pointDetails(3).equals(game.pointDetails(3)));
        }
    }

    private static void rejectMessage(Callable<State> request, String message) throws Exception {
        try {
            request.call();
            throw new AssertionError("Request accepted");
        } catch (Rejected e) {
            check(message.equals(e.getMessage()));
        }
    }

    private static void lobbyFeatures(AtomicLong clock) throws Exception {
        clock.addAndGet(61_000);
        State pub = call(server, CREATE, "", "", "HostUmum", VIS_PUBLIC, 3);
        check(pub.publicRoom && pub.ready[0]);
        State priv = call(server, CREATE, "", "", "HostPriv", VIS_PRIVATE, 3);
        State legacy = call(server, CREATE, "", "", "HostLama", 0, 3);
        check(!priv.publicRoom && !legacy.publicRoom);
        List<PublicRoom> list = publicRooms(server);
        check(list.stream().anyMatch(r -> r.code().equals(pub.code)
                && r.host().equals("HostUmum") && r.players() == 1 && r.rounds() == 3));
        check(list.stream().noneMatch(r -> r.code().equals(priv.code)
                || r.code().equals(legacy.code)));
        // Kick manual: pesan jelas, kursi kosong, nama tidak bisa masuk lagi.
        State guest = join(pub.code, "TamuKick");
        State afterKick = send(pub, KICK, guest.seat);
        check(afterKick.count() == 1 && afterKick.names[guest.seat].isEmpty());
        rejectMessage(() -> send(guest, POLL, 0), "Kamu dikeluarkan host dari ruang ini.");
        rejectMessage(() -> join(pub.code, "tamukick"), "Kamu dikeluarkan host dari ruang ini.");
        State other = join(pub.code, "Pengganti");
        check(other.seat == guest.seat);
        reject(() -> send(other, KICK, 0)); // bukan host
        send(pub, LEAVE, 0);
        send(priv, LEAVE, 0);
        send(legacy, LEAVE, 0);

        // Auto-kick heartbeat basi di lobby; nama boleh masuk lagi.
        clock.addAndGet(61_000);
        State host = call(server, CREATE, "", "", "HostSabar", VIS_PUBLIC, 3);
        State idle = join(host.code, "Diam");
        clock.addAndGet(30_000);
        send(host, POLL, 0);
        clock.addAndGet(31_000);
        check(send(host, POLL, 0).count() == 1);
        rejectMessage(() -> send(idle, POLL, 0),
                "Kamu dikeluarkan karena tidak aktif di ruang ini.");
        State back = join(host.code, "Diam");
        check(back.count() == 2);
        send(host, LEAVE, 0);

        // Auto-kick belum Siap dalam 3 menit walau heartbeat jalan.
        clock.addAndGet(61_000);
        host = call(server, CREATE, "", "", "HostSiap", VIS_PRIVATE, 3);
        State slow = join(host.code, "Lambat");
        for (int i = 0; i < 3; i++) {
            clock.addAndGet(50_000);
            send(host, POLL, 0);
            send(slow, POLL, 0);
        }
        clock.addAndGet(31_000);
        check(send(host, POLL, 0).count() == 1);
        rejectMessage(() -> send(slow, POLL, 0),
                "Kamu dikeluarkan karena belum menekan Siap.");
        send(host, LEAVE, 0);

        // Host hilang 60 detik: pemain tertua jadi host baru.
        clock.addAndGet(61_000);
        host = call(server, CREATE, "", "", "HostHilang", VIS_PUBLIC, 3);
        State first = join(host.code, "Tertua");
        State second = join(host.code, "Kedua");
        clock.addAndGet(30_000);
        send(first, POLL, 0);
        send(second, POLL, 0);
        clock.addAndGet(31_000);
        State promoted = send(first, POLL, 0);
        check(promoted.seat == 0 && promoted.names[0].equals("Tertua")
                && promoted.names[1].equals("HostHilang") && promoted.ready[0]);
        check(send(host, POLL, 0).seat == 1);
        String promotedCode = host.code;
        check(publicRooms(server).stream().anyMatch(r -> r.code().equals(promotedCode)
                && r.host().equals("Tertua")));
        send(promoted, LEAVE, 0);
        reject(() -> send(second, POLL, 0));
        System.out.println("Lobby umum/private, kick, siap, auto-kick, host berpindah passed");
    }

    public static void main(String[] args) throws Exception {
        bonus(50, 4);
        bonus(50, 4, 5);
        bonus(50, Game.JOKER, Game.WILD_ACE);
        bonus(100, 1, 2, 3);
        bonus(100, 9, 22, 35);
        bonus(150, 1, 2, 3, 4, 1, 2, 3, 4, 14, 15, 16, 27, 28, 29, 9, 22, 35, 40, 42, Game.JOKER);
        AtomicLong clock = new AtomicLong();
        RoomServer local = new RoomServer(new InetSocketAddress("127.0.0.1", 0), clock::get);
        server = args.length == 0 ? "http://127.0.0.1:" + local.start() : args[0];
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            reject(() -> call(server, CREATE, "", "", "  ", 0, 0));
            State host = call(server, CREATE, "", "", "  Febby ", 0, 0);
            State other = call(server, CREATE, "", "", "Host", 0, 0);
            for (int i = 0; i < 3; i++)
                send(call(server, CREATE, "", "", "Host", 0, 0), LEAVE, 0);
            reject(() -> call(server, CREATE, "", "", "Host", 0, 0));
            check(host.count() == 1 && host.seat == 0 && host.names[0].equals("Febby"));
            reject(() -> join(host.code, "febby"));
            reject(() -> join(host.code, "　"));
            reject(() -> join("INVALID", "Baru"));
            reject(() -> send(host, START, 0));
            State guest = join(host.code, "Guest");
            send(guest, LEAVE, 0);
            reject(() -> send(guest, POLL, 0));
            State[] players = new State[5];
            players[0] = host;
            List<Future<State>> joins = new ArrayList<>();
            for (int i = 1; i <= 8; i++) {
                String name = "Orang " + i;
                joins.add(pool.submit(() -> {
                    try { return join(host.code, name); }
                    catch (Rejected full) { return null; }
                }));
            }
            int accepted = 0;
            for (Future<State> f : joins) {
                State s = f.get();
                if (s != null) {
                    check(players[s.seat] == null);
                    players[s.seat] = s;
                    accepted++;
                }
            }
            check(accepted == 4);
            reject(() -> join(host.code, "Keenam"));
            reject(() -> send(players[1], START, 0));
            reject(() -> call(server, POLL, host.code, "invalid", "", 0, 0));
            State next = startReady(host, players);
            check(next.count() == 5 && next.names[0].equals("Febby"));
            reject(() -> join(host.code, "Late"));
            reject(() -> send(host, START, 0));
            for (int i = 0; i < 5; i++) {
                State s = players[i] = send(players[i], POLL, 0);
                check(s.game.hands.get(i).size() == 20 && Game.hasJoker(s.game.hands.get(i)));
                check(send(s, POLL, 0).revision == s.revision);
                for (int j = 0; j < 5; j++) if (j != i)
                    check(s.game.hands.get(j).equals(Collections.nCopies(20, -1)));
            }
            reject(() -> send(players[1], PLAY, 0));
            reject(() -> send(players[0], PLAY, -1));
            reject(() -> send(players[0], PLAY, 99999));
            int turns = 0;
            while (!next.game.over) {
                check(++turns < 510);
                int seat = next.game.turn;
                State update = send(players[seat], POLL, 0);
                if (update != null) players[seat] = update;
                State s = players[seat];
                List<Game.Move> options = s.game.moves();
                int choice = options.indexOf(Game.hint(options));
                next = send(s, PLAY, choice);
                check(next.revision == s.revision + 1 && Arrays.equals(s.names, next.names));
                if (turns == 1) reject(() -> send(s, PLAY, choice));
            }
            send(next, LEAVE, 0);
            for (State player : players) {
                State end = send(player, POLL, 0);
                check(end.game.over && end.game.result().equals(next.game.result()));
                check(end.game.matchId.equals(next.game.matchId) && !end.game.matchId.equals(host.code));
                if (args.length == 0) {
                    check(end.game.hands.equals(next.game.hands));
                    check(Arrays.equals(end.game.bonus, next.game.bonus));
                    check(Arrays.equals(end.game.passed, next.game.passed));
                    check(!end.game.legacyServer);
                    check(end.game.points(player.seat) == next.game.points(player.seat));
                    check(end.game.pointDetails(player.seat).equals(next.game.pointDetails(player.seat)));
                    for (List<Integer> cards : end.game.hands) check(!cards.contains(-1));
                }
            }
            State waiting = join(other.code, "Teman");
            send(other, LEAVE, 0);
            reject(() -> send(waiting, POLL, 0));
            System.out.println("RoomTest passed: 5 players, " + turns + " turns");
            if (args.length == 0) {
                check(host.code.matches("[2-9]{8}"));
                clock.addAndGet(60_000);
                State custom = call(server, CREATE, "01234567", "", "Uji", 0, 0);
                check(custom.code.equals("01234567"));
                reject(() -> call(server, CREATE, custom.code, "", "Lain", 0, 0));
                reject(() -> call(server, CREATE, "ABCD1234", "", "Lain", 0, 0));
                reject(() -> call(server, CREATE, "1234567", "", "Lain", 0, 0));
                check(join("01234567", "Tamu").count() == 2);
                send(custom, LEAVE, 0);
                clock.addAndGet(60_000);
                disconnects(clock);
                reconnect(clock);
                clock.addAndGet(60_000);
                joinLimits(clock, pool);
                for (int invalid : new int[]{1, 2, 11})
                    reject(() -> call(server, CREATE, "", "", "Uji", 0, invalid));
                for (int rounds : new int[]{MIN_ROUNDS, DEFAULT_ROUNDS, MAX_ROUNDS}) table(clock, rounds);
                lobbyFeatures(clock);
            }
        } finally {
            pool.shutdownNow();
            if (args.length == 0) local.stop();
        }
    }
}
