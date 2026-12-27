package id.febby.songleng;

import java.net.InetSocketAddress;
import java.util.*;
import java.util.regex.*;
import static id.febby.songleng.RoomApi.*;

public final class WebTest {
    private static String field(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\":\"?([-0-9a-z]+)").matcher(json);
        if (!m.find()) throw new AssertionError("Missing " + key);
        return m.group(1);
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
        if (!view.contains("\"result\":") || !view.contains("\"scores\":[["))
            throw new AssertionError("Missing round result or cumulative scores");
        try {
            send(web, first, "play");
            throw new AssertionError("Accepted stale move");
        } catch (Rejected expected) { }
    }

    private static void mixed(WebServer web, String server) throws Exception {
        String lobby = web.command(Map.of("op","create","player","Web"));
        String code = field(lobby, "code");
        State[] android = new State[SEATS];
        for (int i = 1; i < SEATS; i++)
            android[i] = call(server, JOIN, code, "", "Android " + i, 0, 0);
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
        if (!WebServer.fullRun(g, run) || WebServer.fullRun(g, set))
            throw new AssertionError("Incorrect run limit");
        g.expandedExtensions = false;
        if (WebServer.fullRun(g, run)) throw new AssertionError("Legacy run incorrectly capped");
    }

    public static void main(String[] args) throws Exception {
        extensionHints();
        RoomServer rooms = new RoomServer(new InetSocketAddress("127.0.0.1", 0));
        try {
            String server = "http://127.0.0.1:" + rooms.start();
            WebServer web = new WebServer(server + "/");
            solo(web);
            mixed(web, server);
            System.out.println("WebTest OK");
        } finally {
            rooms.stop();
        }
    }
}
