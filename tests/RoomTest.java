package id.febby.songleng;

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

    private static void joinLimits(AtomicLong clock, ExecutorService pool) throws Exception {
        State host = call(server, CREATE, "", "", "Uji", 0, 0);
        for (int i = 0; i < 5; i++) reject(() -> join("00000000", "Pemain"));
        try {
            join(host.code, " pemain ");
            throw new AssertionError("Expected cooldown");
        } catch (Rejected expected) {
            check(expected.getMessage().contains("satu menit"));
        }
        for (int i = 0; i < 7; i++) {
            String name = "Tamu " + i;
            reject(() -> join("00000000", name));
        }
        long before = System.nanoTime();
        List<Future<State>> joining = new ArrayList<>();
        for (int i = 1; i < SEATS; i++) {
            String name = "Teman " + i;
            joining.add(pool.submit(() -> join(host.code, name)));
        }
        for (Future<State> f : joining) check(f.get().seat > 0);
        check(System.nanoTime() - before >= TimeUnit.SECONDS.toNanos(3));
        check(send(host, START, 0).count() == SEATS);
        send(host, LEAVE, 0);
        clock.addAndGet(60_000);
        State lobby = call(server, CREATE, "", "", "Uji", 0, 0);
        check(join(lobby.code, "Pemain").count() == 2);
        send(lobby, LEAVE, 0);
        System.out.println("Join cooldown, shared Wi-Fi and recovery passed");
    }

    private static void disconnects(AtomicLong clock) throws Exception {
        State[] players = new State[SEATS];
        players[0] = call(server, CREATE, "", "", "Host", 0, 0);
        for (int i = 1; i < SEATS; i++) players[i] = join(players[0].code, "Tamu " + i);
        State start = send(players[0], START, 0);
        clock.addAndGet(120_000);
        State guest = send(players[1], POLL, 0);
        check(guest.game.turn == 0 && guest.revision == start.revision);
        clock.incrementAndGet();
        State after = send(guest, POLL, 0);
        check(!after.game.over && after.game.turn == 1 && after.game.last[0].equals("PASS"));
        check(after.revision == start.revision + 1 && send(after, POLL, 0) == null);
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
        State played = send(send(second, START, 0), PLAY, 0);
        clock.addAndGet(120_000);
        send(second, POLL, 0);
        clock.incrementAndGet();
        State returning = send(players[2], POLL, 0);
        check(returning.game.turn == 2 && returning.revision == played.revision + 1);
        clock.addAndGet(120_001);
        State wake = send(players[2], POLL, 0);
        check(wake.game.turn == 2 && wake.revision == returning.revision && !wake.game.over);
        clock.addAndGet(600_001);
        reject(() -> send(wake, POLL, 0));
        State lobby = call(server, CREATE, "", "", "Host", 0, 0);
        for (int i = 1; i < SEATS; i++) players[i] = join(lobby.code, "Tamu " + i);
        State active = send(lobby, START, 0);
        clock.addAndGet(120_000);
        send(lobby, POLL, 0);
        clock.incrementAndGet();
        State paused = send(active, PLAY, 0);
        check(paused.game.passes == 4 && !paused.game.over);
        clock.addAndGet(120_001);
        send(players[1], LEAVE, 0);
        reject(() -> send(paused, POLL, 0));
        System.out.println("Disconnect PASS and reconnection passed");
    }

    public static void main(String[] args) throws Exception {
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
            State next = send(host, START, 0);
            check(next.count() == 5 && next.names[0].equals("Febby"));
            reject(() -> join(host.code, "Late"));
            reject(() -> send(host, START, 0));
            for (int i = 0; i < 5; i++) {
                State s = players[i] = send(players[i], POLL, 0);
                check(s.game.hands.get(i).size() == 20 && Game.hasJoker(s.game.hands.get(i)));
                check(send(s, POLL, 0) == null);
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
                clock.addAndGet(60_000);
                joinLimits(clock, pool);
            }
        } finally {
            pool.shutdownNow();
            if (args.length == 0) local.stop();
        }
    }
}
