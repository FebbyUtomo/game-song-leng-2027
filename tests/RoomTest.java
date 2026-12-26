package id.febby.songleng;

import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.*;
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

    public static void main(String[] args) throws Exception {
        RoomServer local = new RoomServer(new InetSocketAddress("127.0.0.1", 0));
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
            }
            State waiting = join(other.code, "Teman");
            send(other, LEAVE, 0);
            reject(() -> send(waiting, POLL, 0));
            System.out.println("RoomTest passed: 5 players, " + turns + " turns");
        } finally {
            pool.shutdownNow();
            if (args.length == 0) local.stop();
        }
    }
}
