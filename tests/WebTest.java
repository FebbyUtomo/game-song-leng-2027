package id.febby.songleng;

import java.net.InetSocketAddress;
import java.util.*;
import java.util.regex.*;
import static id.febby.songleng.RoomApi.*;

public final class WebTest {
    private static String field(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\":\"?([-0-9a-zA-Z]+)").matcher(json);
        if (!m.find()) throw new AssertionError("Missing " + key);
        return m.group(1);
    }

    private static State send(String server, State s, int action, int move) throws Exception {
        return call(server, action, s.code, s.token, "", s.revision, move);
    }

    private static String send(WebServer web, String view, String op) throws Exception {
        return web.command(Map.of("op", op, "id", field(view, "id"), "revision", field(view, "revision"),
                "move", op.equals("play") ? field(view, "hint") : "-1"));
    }

    private static void solo(WebServer web) throws Exception {
        String view = web.command(Map.of("op","solo","player","Ayu","rounds","3"));
        String first = view;
        for (int step = 0; step < 100 && field(view,"finished").equals("false"); step++) {
            view = send(web, view, field(view,"over").equals("true") ? "next" : "play");
        }
        if (!field(view,"finished").equals("true") || !field(view,"round").equals("3"))
            throw new AssertionError("Incomplete solo match");
        if (Long.parseLong(field(view, "startedAt")) <= 0
                || Long.parseLong(field(view, "finishedAt")) < Long.parseLong(field(view, "startedAt")))
            throw new AssertionError("Missing result-image timing");
        if (!view.contains("\"result\":") || !view.contains("\"scores\":[["))
            throw new AssertionError("Missing round result or cumulative scores");
        try {
            send(web, first, "play");
            throw new AssertionError("Accepted stale move");
        } catch (Rejected expected) { }
    }

    private static void lobbyWeb(WebServer web, java.util.concurrent.atomic.AtomicLong clock)
            throws Exception {
        clock.addAndGet(61_000);
        String host = web.command(Map.of("op","create","player","HostWeb","visibility","public"));
        String code = field(host, "code");
        if (!host.contains("\"publicRoom\":true")) throw new AssertionError(host);
        String list = web.command(Map.of("op","rooms"));
        if (!list.contains(code) || !list.contains("HostWeb") || list.contains("token"))
            throw new AssertionError(list);
        String priv = web.command(Map.of("op","create","player","HostPriv","visibility","private"));
        if (web.command(Map.of("op","rooms")).contains(field(priv, "code")))
            throw new AssertionError("Private room listed");
        String guest = web.command(Map.of("op","join","code",code,"player","TamuWeb"));
        String ready = web.command(Map.of("op","ready","id",field(guest,"id"),
                "revision",field(guest,"revision"),"move","1"));
        if (!ready.contains("\"ready\":[true,true")) throw new AssertionError(ready);
        String hostView = send(web, host, "poll");
        String kicked = web.command(Map.of("op","kick","id",field(hostView,"id"),
                "revision",field(hostView,"revision"),"move","1"));
        if (kicked.contains("TamuWeb")) throw new AssertionError(kicked);
        try {
            send(web, guest, "poll");
            throw new AssertionError("Kicked guest still polls");
        } catch (Rejected e) {
            if (!e.getMessage().equals("Kamu dikeluarkan host dari ruang ini."))
                throw new AssertionError(e.getMessage());
        }
        send(web, kicked, "leave");
        send(web, priv, "leave");
        System.out.println("Web lobby umum/private/siap/kick passed");
    }

    private static void reconnectWeb(WebServer web, java.util.concurrent.atomic.AtomicLong clock)
            throws Exception {
        clock.addAndGet(61_000);
        String host = web.command(Map.of("op","create","player","HostResume","visibility","private"));
        String code = field(host, "code");
        String token = field(host, "token");
        if (!host.contains("\"disconnected\":[false") || !host.contains("\"turnSecondsLeft\":-1"))
            throw new AssertionError(host);
        // Tutup tab / server web restart: sesi kursi tersimpan masuk lagi.
        String resumed = web.command(Map.of("op","resume","code",code,"token",token));
        if (!field(resumed, "code").equals(code) || !field(resumed, "seat").equals("0"))
            throw new AssertionError(resumed);
        try {
            web.command(Map.of("op","resume","code",code,"token","token-salah"));
            throw new AssertionError("Resume token salah diterima");
        } catch (Rejected expected) { }
        // Keluar menghapus sesi: resume sesudahnya ditolak.
        send(web, resumed, "leave");
        try {
            web.command(Map.of("op","resume","code",code,"token",token));
            throw new AssertionError("Resume sesudah Keluar diterima");
        } catch (Rejected expected) { }
        System.out.println("Web resume sesi kursi passed");
    }

    private static void mixed(WebServer web, String server) throws Exception {
        String lobby = web.command(Map.of("op","create","player","Web"));
        String code = field(lobby, "code");
        State[] android = new State[SEATS];
        for (int i = 1; i < SEATS; i++)
            android[i] = call(server, JOIN, code, "", "Android " + i, 0, 0);
        for (int i = 1; i < SEATS; i++) send(server, android[i], READY, 1);
        String view = send(web, send(web, lobby, "poll"), "start");
        if (view.contains(android[1].token) || !field(view,"expanded").equals("true"))
            throw new AssertionError("Unexpected web snapshot");
        view = send(web, view, "play");
        State s = call(server, POLL, code, android[1].token, "", 0, 0);
        if (s.game.table.isEmpty() || s.game.hands.get(0).size() >= Game.HAND_SIZE)
            throw new AssertionError("Android did not see opening");
        if (!s.game.over) {
            List<Game.Move> options = s.game.moves();
            s = call(server, PLAY, code, s.token, "", s.revision, options.indexOf(Game.hint(options)));
            view = send(web, view, "poll");
            if (Integer.parseInt(field(view,"revision")) != s.revision)
                throw new AssertionError("Web did not see reply");
        }
        send(web, view, "leave");
        State host = call(server, CREATE, "", "", "Android", 0, 3);
        String guest = web.command(Map.of("op","join","code",host.code,"player","Web"));
        if (!field(guest,"seat").equals("1")) throw new AssertionError("Cannot join Android");
        send(web, guest, "leave");
    }

    private static String watch(WebServer web, State[] clients) throws Exception {
        String view = web.command(Map.of("op","watch","code",clients[0].code));
        if (!view.contains("\"watching\":true")) throw new AssertionError(view);
        for (String key : List.of("seat","id","token","hand","hands","opened","moves","hint","reserve","details"))
            if (view.contains("\"" + key + "\":")) throw new AssertionError(key);
        for (State client : clients)
            if (client != null && view.contains(client.token)) throw new AssertionError("Player token");
        return view;
    }

    private static void spectators(WebServer web, String server, java.util.concurrent.atomic.AtomicLong clock)
            throws Exception {
        State[] clients = new State[SEATS];
        clients[0] = call(server, CREATE, "", "", "APK 0", 0, 3);
        String code = clients[0].code;
        String lobby = watch(web, clients);
        if (!lobby.contains("\"started\":false")) throw new AssertionError(lobby);
        for (int i = 1; i < SEATS; i++) {
            clients[i] = call(server, JOIN, code, "", "APK " + i, 0, 0);
            if (clients[i].seat != i) throw new AssertionError("Spectator occupied seat");
        }
        for (String op : List.of("start","leave","play","next","poll"))
            if (!web.command(Map.of("op",op,"id",field(lobby,"stream"),"code",code)).equals("{\"closed\":true}"))
                throw new AssertionError(op);
        for (int i = 1; i < SEATS; i++) send(server, clients[i], READY, 1);
        State state = call(server, START, code, clients[0].token, "", 0, 0);
        for (int round = 1; round <= 3; round++) {
            String view = watch(web, clients);
            if (!view.contains("APK 4") || !view.contains("\"sizes\":[20,20,20,20,20]") ||
                    !field(view,"round").equals(String.valueOf(round))) throw new AssertionError(view);
            while (!state.game.over) {
                String token = clients[state.game.turn].token;
                state = call(server, POLL, code, token, "", 0, 0);
                List<Game.Move> options = state.game.moves();
                state = call(server, PLAY, code, token, "", state.revision,
                        options.isEmpty() ? -1 : options.indexOf(Game.hint(options)));
                view = watch(web, clients);
                if (!field(view,"revision").equals(String.valueOf(state.revision)) ||
                        !field(view,"turn").equals(String.valueOf(state.game.turn)) ||
                        !view.contains("\"groups\":" + Spectator.json(state.game.table.stream().map(Game.Group::label).toList())) ||
                        !view.contains("\"sizes\":" + Spectator.json(state.game.hands.stream().map(List::size).toList())))
                    throw new AssertionError(view);
            }
            if (!view.contains("\"result\":") || !view.contains("\"scores\":[[") ||
                    !field(view,"finished").equals(String.valueOf(round == 3))) throw new AssertionError(view);
            if (round < 3) {
                clock.addAndGet(16000);
                String still = watch(web, clients);
                if (!field(still, "revision").equals(field(view, "revision"))
                        || !field(still, "round").equals(String.valueOf(round)))
                    throw new AssertionError("Watcher dealt next round");
                state = call(server, POLL, code, clients[0].token, "", 0, 0);
            }
        }
    }

    private static String chatSend(WebServer web, String view, String text) throws Exception {
        return web.command(Map.of("op", "chat", "id", field(view, "id"),
                "revision", field(view, "revision"), "text", text));
    }

    private static void chat(WebServer web, java.util.concurrent.atomic.AtomicLong clock) throws Exception {
        clock.addAndGet(61_000);
        String host = web.command(Map.of("op","create","player","Feb"));
        String code = field(host, "code");
        String guest = web.command(Map.of("op","join","code",code,"player","Syahrul"));
        String sent = chatSend(web, host, "halo <b>semua</b>, pok dulu ya");
        if (!sent.contains("\"chats\"") || !sent.contains("Feb") ||
                !sent.contains("halo <b>semua</b>, pok dulu ya"))
            throw new AssertionError(sent);
        String seen = send(web, guest, "poll");
        if (!seen.contains("halo <b>semua</b>, pok dulu ya") || !seen.contains("\"seat\":0"))
            throw new AssertionError(seen);
        // Cooldown anti-spam per pemain.
        try {
            chatSend(web, sent, "lagi");
            throw new AssertionError("Chat cooldown tidak bekerja");
        } catch (Rejected expected) { }
        clock.addAndGet(1001);
        String reply = chatSend(web, seen, "siap, giliranmu feb");
        if (!send(web, sent, "poll").contains("siap, giliranmu feb"))
            throw new AssertionError("Balasan chat tidak sampai");
        // Ruang lain tidak boleh kebocoran chat.
        String other = web.command(Map.of("op","create","player","Lain"));
        if (send(web, other, "poll").contains("pok dulu"))
            throw new AssertionError("Chat bocor ke ruang lain");
        // Penonton tidak membaca chat.
        String watching = web.command(Map.of("op","watch","code",code));
        if (watching.contains("pok dulu") || watching.contains("\"chats\""))
            throw new AssertionError(watching);
        // Batas panjang dan pesan kosong ditolak server.
        clock.addAndGet(1001);
        try {
            chatSend(web, reply, "x".repeat(201));
            throw new AssertionError("Chat >200 diterima");
        } catch (Rejected expected) { }
        try {
            chatSend(web, reply, "   ");
            throw new AssertionError("Chat kosong diterima");
        } catch (Rejected expected) { }
        send(web, reply, "leave");
        send(web, other, "leave");
    }

    private static void extensionHints() {
        Game g = new Game(Game.NAMES, "test");
        g.opened[0] = true;
        g.hands.add(List.of(Game.JOKER));
        g.table.add(new Game.Group(List.of(17,18,19), true, -1));
        Set<String> choices = new HashSet<>();
        for (Game.Move move : g.moves()) choices.add(WebServer.jokerPlacement(g, move));
        if (!choices.equals(Set.of("4♥", "8♥"))) throw new AssertionError(choices);
        Game.Group run = new Game.Group(List.of(17,18,19,20,21), true, -1);
        Game.Group set = new Game.Group(List.of(4,17,30,43,4), false, -1);
        // Not full yet: stays open, never stacked. That includes a run
        // with an Ace at one end only, e.g. 9♥-10♥-J♥-Q♥-K♥-A♥.
        Game.Group aceEnd = new Game.Group(List.of(21,22,23,24,25,13), true, -1);
        if (WebServer.stackedRun(g, run) || WebServer.stackedRun(g, set)
                || WebServer.stackedRun(g, aceEnd))
            throw new AssertionError("Unfinished run incorrectly stacked");
        // Full is exactly 2..Ace or Ace..K, 13 ranks, locked and flipped
        // (BangBoss 28 Dec 2026: "penuh itu 2 - As , atau As - K").
        Game.Group fullHigh = new Game.Group(
                List.of(40,41,42,43,44,45,46,47,48,49,50,51,39), true, -1);
        Game.Group fullLow = new Game.Group(
                List.of(13,14,15,16,17,18,19,20,21,22,23,24,25), true, -1);
        if (!WebServer.stackedRun(g, fullHigh) || !WebServer.stackedRun(g, fullLow))
            throw new AssertionError("Full 2..Ace / Ace..K run not stacked");
        // The old 14-card Ace..Ace form is not a full run any more.
        Game.Group fourteen = new Game.Group(
                List.of(13,14,15,16,17,18,19,20,21,22,23,24,25,13), true, -1);
        if (WebServer.stackedRun(g, fourteen))
            throw new AssertionError("14-card run incorrectly stacked");
    }

    public static void main(String[] args) throws Exception {
        extensionHints();
        var clock = new java.util.concurrent.atomic.AtomicLong(100000);
        RoomServer rooms = new RoomServer(new InetSocketAddress("127.0.0.1", 0), clock::get);
        try {
            String server = "http://127.0.0.1:" + rooms.start();
            WebServer web = new WebServer(server + "/");
            solo(web);
            lobbyWeb(new WebServer(rooms), clock);
            reconnectWeb(new WebServer(rooms), clock);
            // Bundled mode is the Render deploy: chat without an HTTP hop.
            chat(new WebServer(rooms), clock);
            mixed(web, server);
            chat(web, clock);
            spectators(web, server, clock);
            System.out.println("WebTest OK");
        } finally {
            rooms.stop();
        }
    }
}
