package id.febby.songleng;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.URLEncoder;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.HttpURLConnection;
import java.net.URL;
import static id.febby.songleng.Spectator.json;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import static java.nio.charset.StandardCharsets.UTF_8;
import static id.febby.songleng.RoomApi.*;

public final class WebServer {
    private final String upstream;
    private final RoomServer rooms;
    private final Map<String, Table> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    WebServer(String upstream) {
        this.upstream = upstream.trim().replaceFirst("/+$", "");
        this.rooms = null;
    }

    // Bundled mode: web game and room server share one process (Render public deploy).
    WebServer(RoomServer rooms) {
        this.rooms = rooms;
        this.upstream = System.getenv().getOrDefault("PUBLIC_URL", "https://song-leng.onrender.com")
                .trim().replaceFirst("/+$", "");
    }

    private State callRoom(String address, int action, String code, String token, String name,
                           int revision, int move) throws IOException {
        return rooms != null ? rooms.localCall(address, action, code, token, name, revision, move)
                : call(upstream, action, code, token, name, revision, move);
    }

    private List<PublicRoom> publicRooms(String address) throws IOException {
        return rooms != null ? rooms.publicRooms(address) : RoomApi.publicRooms(upstream);
    }

    public static void main(String[] args) throws IOException {
        var app = new WebServer(System.getProperty("room.server", "https://song-leng.onrender.com"));
        var http = HttpServer.create(new InetSocketAddress("127.0.0.1", Integer.getInteger("web.port", 8170)), 32);
        http.createContext("/", app::handle);
        http.setExecutor(Executors.newFixedThreadPool(8));
        http.start();
    }

    void handle(HttpExchange request) throws IOException {
        try (request) {
            request.getResponseHeaders().set("Cache-Control", "no-store");
            request.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            String path = request.getRequestURI().getPath();
            byte[] data;
            if (path.equals("/game") && request.getRequestMethod().equals("POST")
                    && "1".equals(request.getRequestHeaders().getFirst("X-Song-Leng"))) {
                request.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
                byte[] raw = request.getRequestBody().readNBytes(1025);
                if (raw.length > 1024) {
                    request.sendResponseHeaders(413, -1);
                    return;
                }
                Map<String,String> fields = new HashMap<>();
                String reply;
                try {
                    for (String pair : new String(raw, UTF_8).split("&")) {
                        String[] parts = pair.split("=", 2);
                        if (parts.length == 2) fields.put(parts[0], URLDecoder.decode(parts[1], UTF_8));
                    }
                    reply = command(fields, clientAddress(request));
                } catch (Rejected e) {
                    reply = json(Map.of("error", e.getMessage()));
                } catch (IllegalArgumentException e) {
                    reply = json(Map.of("error", "Periksa nama, nomor ruang dan ronde."));
                } catch (IOException e) {
                    reply = json(Map.of("error", "Server online belum terhubung. Coba lagi sebentar."));
                }
                data = reply.getBytes(UTF_8);
            } else if (path.equals("/server")) {
                request.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                data = upstream.getBytes(UTF_8);
            } else {
                String type = switch (path) {
                    case "/" -> "text/html";
                    case "/game.js" -> "text/javascript";
                    case "/style.css" -> "text/css";
                    case "/manifest.webmanifest" -> "application/manifest+json";
                    case "/icon-192.png", "/icon-512.png" -> "image/png";
                    default -> null;
                };
                if (type == null) {
                    request.sendResponseHeaders(404, -1);
                    return;
                }
                request.getResponseHeaders().set("Content-Type", type.equals("image/png") ? type : type + "; charset=utf-8");
                data = Files.readAllBytes(Path.of(path.equals("/") ? "web/index.html" : "web" + path));
            }
            request.sendResponseHeaders(200, data.length);
            request.getResponseBody().write(data);
        }
    }

    private static String clientAddress(HttpExchange request) {
        String forwarded = request.getRequestHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddress().getAddress().getHostAddress();
    }

    String command(Map<String,String> input) throws IOException {
        return command(input, "127.0.0.1");
    }

    String command(Map<String,String> input, String address) throws IOException {
        long now = System.currentTimeMillis();
        sessions.values().removeIf(t -> now - t.lastSeen > 3600000);
        String op = input.getOrDefault("op", "");
        if (op.equals("rooms")) {
            List<Map<String,Object>> list = new ArrayList<>();
            for (PublicRoom room : publicRooms(address)) {
                Map<String,Object> row = new LinkedHashMap<>();
                row.put("code", room.code());
                row.put("host", room.host());
                row.put("players", room.players());
                row.put("rounds", room.rounds());
                list.add(row);
            }
            return json(Map.of("rooms", list));
        }
        if (op.equals("watch")) return watch(address, input.getOrDefault("code", "").trim());
        if (Set.of("solo", "create", "join").contains(op)) {
            if (sessions.size() >= 200) throw new Rejected("Meja penuh. Coba lagi nanti.");
            String player = name(input.getOrDefault("player", ""));
            int rounds = Integer.parseInt(input.getOrDefault("rounds", "5"));
            if (rounds < MIN_ROUNDS || rounds > MAX_ROUNDS) throw new Rejected("Pilih 3–10 ronde.");
            Table table = new Table();
            if (op.equals("solo")) {
                State s = table.state;
                s.rounds = rounds;
                s.code = "";
                s.names[0] = player;
                for (int i = 1; i < SEATS; i++) {
                    String bot = Game.NAMES[i];
                    s.names[i] = player.equalsIgnoreCase(bot) ? bot + " CPU" : bot;
                }
                table.deal();
            } else {
                String code = input.getOrDefault("code", "").trim();
                if (!(op.equals("create") && code.isEmpty()) && !code.matches("[0-9]{8}"))
                    throw new Rejected("Nomor ruang harus 8 digit.");
                int visibility = op.equals("create")
                        ? ("private".equals(input.getOrDefault("visibility", "public"))
                                ? VIS_PRIVATE : VIS_PUBLIC)
                        : 0;
                table.state = callRoom(address, op.equals("create") ? CREATE : JOIN, code, "", player,
                        visibility, rounds);
            }
            table.confirm();
            if (!table.state.code.isEmpty()) {
                try { table.fetchChat(null); } catch (IOException ignored) { }
            }
            sessions.put(table.id, table);
            return table.view();
        }
        if (op.equals("resume")) {
            // Reconnect with the seat session saved on the player's own
            // device (room code + seat token). The token only ever
            // travels in this POST body and back to its owner.
            String code = input.getOrDefault("code", "").trim();
            String token = input.getOrDefault("token", "");
            if (!code.matches("[0-9]{8}") || token.isEmpty() || token.length() > 64)
                throw new Rejected("Sesi berakhir.");
            if (sessions.size() >= 200) throw new Rejected("Meja penuh. Coba lagi nanti.");
            Table table = new Table();
            table.state = callRoom(address, POLL, code, token, "", -1, -1);
            if (table.state == null) throw new Rejected("Sesi berakhir.");
            table.confirm();
            try { table.fetchChat(null); } catch (IOException ignored) { }
            sessions.put(table.id, table);
            return table.view();
        }
        Table table = sessions.get(input.getOrDefault("id", ""));
        if (table == null) return json(Map.of("closed", true));
        synchronized (table) {
            table.lastSeen = now;
            State s = table.state;
            int rev = Integer.parseInt(input.getOrDefault("revision", "-1"));
            if (op.equals("chat")) {
                if (s.code.isEmpty()) throw new Rejected("Chat hanya untuk ruang online.");
                table.fetchChat(input.getOrDefault("text", ""));
                return table.view();
            }
            if (op.equals("leave")) {
                if (!s.code.isEmpty() && !s.finished()) callRoom(address, LEAVE, s.code, s.token, "", s.revision, -1);
                sessions.remove(table.id);
                return json(Map.of("closed", true));
            }
            if (!op.equals("poll") && rev != s.revision) throw new Rejected("Giliran telah berubah.");
            int chatBefore = table.chatRevision;
            String presenceBefore = table.presence();
            int move = Integer.parseInt(input.getOrDefault("move", "-1"));
            if (!s.code.isEmpty() && !s.finished()) {
                int action = switch (op) {
                    case "poll" -> POLL;
                    case "start" -> START;
                    case "play" -> PLAY;
                    case "ready" -> READY;
                    case "kick" -> KICK;
                    default -> throw new Rejected("Perintah tidak dikenal.");
                };
                try {
                    State update = callRoom(address, action, s.code, s.token, "", s.revision, move);
                    if (update != null) table.state = update;
                    table.confirm();
                } catch (Rejected e) {
                    if (action == POLL) table.broadcast = null;
                    if (e.getMessage() != null && e.getMessage().startsWith("Kamu dikeluarkan"))
                        sessions.remove(table.id);
                    throw e;
                }
            } else if (s.code.isEmpty() && !s.finished()) {
                if (op.equals("next") && s.game.over) table.deal();
                else if (op.equals("play") && !s.game.over) table.play(move);
                else if (!op.equals("poll")) throw new Rejected("Langkah tidak sah.");
            }
            if (!table.state.code.isEmpty()) {
                try { table.fetchChat(null); } catch (IOException ignored) { /* chat must not break play */ }
            }
            // Presence (putus/menunggu) changes without a revision bump;
            // the turn timer itself counts down on the client.
            return table.state.revision == rev && table.chatRevision == chatBefore
                    && table.presence().equals(presenceBefore) ? "{}" : table.view();
        }
    }

    private record Broadcast(String code, String stream, int revision, long confirmed, String body) {}

    private String watch(String address, String code) throws IOException {
        if (!code.matches("[0-9]{8}")) throw new Rejected("Nomor ruang harus 8 digit.");
        if (rooms != null) {
            String view;
            try {
                view = rooms.spectatorView(address, code);
            } catch (Rejected e) {
                throw new Rejected("Terlalu banyak percobaan. Coba lagi nanti.");
            }
            if (view == null) throw new Rejected("Ruang tidak ditemukan atau sudah ditutup.");
            return view;
        }
        HttpURLConnection http = (HttpURLConnection) new URL(upstream + Spectator.PATH).openConnection();
        http.setInstanceFollowRedirects(false);
        http.setConnectTimeout(6000);
        http.setReadTimeout(8000);
        http.setDoOutput(true);
        http.setRequestMethod("POST");
        http.setRequestProperty("Content-Type", "application/octet-stream");
        http.setFixedLengthStreamingMode(8);
        try {
            try (var out = http.getOutputStream()) {
                out.write(code.getBytes(UTF_8));
            }
            switch (http.getResponseCode()) {
                case 200:
                    if (!"application/json; charset=utf-8".equalsIgnoreCase(http.getContentType()))
                        throw new IOException();
                    try (var in = http.getInputStream()) {
                        return new String(in.readNBytes(32768), UTF_8);
                    }
                case 404:
                    // Unmodified room servers don't have the spectator endpoint.
                    long cutoff = System.currentTimeMillis() - 30000;
                    Broadcast latest = sessions.values().stream().map(t -> t.broadcast)
                            .filter(b -> b != null && code.equals(b.code) && b.confirmed >= cutoff)
                            .max(Comparator.comparingLong(Broadcast::confirmed)).orElse(null);
                    if (latest != null) return latest.body;
                    throw new Rejected("Server lama: Tonton perlu satu pemain aktif di web ini. Periksa nomor ruang.");
                case 410: throw new Rejected("Ruang tidak ditemukan atau sudah ditutup.");
                case 429: throw new Rejected("Terlalu banyak percobaan. Coba lagi nanti.");
                default: throw new IOException();
            }
        } finally {
            http.disconnect();
        }
    }

    // Display only: a run flips into a stack only once it is full and
    // locked, exactly 2..Ace or Ace..K (13 ranks). Anything else, however
    // long, stays open with every card visible.
    static boolean stackedRun(Game game, Game.Group group) {
        return group.fullRun();
    }

    static String jokerPlacement(Game game, Game.Move move) {
        if (move.target < 0 || !move.extended.run) return "";
        Game.Group original = game.table.get(move.target);
        return move.extended.jokers.keySet().stream()
                .filter(face -> !original.jokers.containsKey(face))
                .map(key -> Game.face(key % 54)).collect(Collectors.joining(" + "));
    }

    private final class Table {
        final String id = UUID.randomUUID().toString();
        volatile long lastSeen = System.currentTimeMillis();
        long startedAt, roundStartedAt, finishedAt;
        State state = new State();
        volatile Broadcast broadcast;
        int chatRevision;
        final List<Map<String,Object>> chats = new ArrayList<>();
        boolean chatUnavailable;

        // Chat is fetched with the player's own room token, which never
        // leaves this server. A null text only reads new messages.
        void fetchChat(String text) throws IOException {
            State s = state;
            RoomServer.ChatView view;
            if (rooms != null) {
                view = rooms.chat(s.code, s.token, text, chatRevision);
            } else {
                StringBuilder body = new StringBuilder("code=").append(URLEncoder.encode(s.code, UTF_8))
                        .append("&token=").append(URLEncoder.encode(s.token, UTF_8))
                        .append("&since=").append(chatRevision);
                if (text != null) body.append("&text=").append(URLEncoder.encode(text, UTF_8));
                HttpURLConnection http = (HttpURLConnection) new URL(upstream + "/song-leng/chat").openConnection();
                http.setInstanceFollowRedirects(false);
                http.setConnectTimeout(6000);
                http.setReadTimeout(8000);
                http.setDoOutput(true);
                http.setRequestMethod("POST");
                http.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                byte[] payload = body.toString().getBytes(UTF_8);
                http.setFixedLengthStreamingMode(payload.length);
                try {
                    try (var out = http.getOutputStream()) { out.write(payload); }
                    if (http.getResponseCode() == 404) {
                        chatUnavailable = true;
                        if (text != null) throw new Rejected("Chat perlu server baru. Perbarui server ruang.");
                        return;
                    }
                    if (http.getResponseCode() != 200) throw new IOException();
                    try (var in = new DataInputStream(new BufferedInputStream(http.getInputStream()))) {
                        String error = in.readUTF();
                        if (!error.isEmpty()) throw new Rejected(error);
                        int revision = in.readInt();
                        int count = in.readUnsignedByte();
                        List<RoomServer.ChatMsg> messages = new ArrayList<>();
                        for (int i = 0; i < count; i++)
                            messages.add(new RoomServer.ChatMsg(in.readInt(), in.readUnsignedByte(),
                                    in.readUTF(), in.readUTF()));
                        view = new RoomServer.ChatView(revision, messages);
                    }
                } finally {
                    http.disconnect();
                }
            }
            chatUnavailable = false;
            for (RoomServer.ChatMsg msg : view.messages()) {
                if (msg.seq() <= chatRevision) continue;
                Map<String,Object> row = new LinkedHashMap<>();
                row.put("seq", msg.seq());
                row.put("seat", msg.seat());
                row.put("name", msg.name());
                row.put("text", msg.text());
                chats.add(row);
            }
            while (chats.size() > 50) chats.remove(0);
            chatRevision = Math.max(chatRevision, view.revision());
        }

        String presence() {
            StringBuilder key = new StringBuilder();
            for (boolean down : state.disconnected) key.append(down ? '1' : '0');
            key.append('/');
            for (boolean wait : state.waiting) key.append(wait ? '1' : '0');
            return key.toString();
        }

        void confirm() {
            State s = state;
            if (s.code.isEmpty() || s.tableId == null) return;
            String body = Spectator.snapshot(s.code, s.tableId, s.revision, s.names, s.rounds,
                    Arrays.asList(s.scores), s.game, s.disconnected, s.waiting, s.turnSecondsLeft);
            broadcast = new Broadcast(s.code, s.tableId, s.revision, System.currentTimeMillis(), body);
        }

        void deal() {
            long now = System.currentTimeMillis();
            if (startedAt == 0) startedAt = now;
            roundStartedAt = now;
            finishedAt = 0;
            state.game = new Game(random, state.names, state.scores.length + 1);
            state.revision++;
        }

        void play(int index) throws Rejected {
            Game game = state.game;
            List<Game.Move> moves = game.moves();
            if (moves.isEmpty() ? index != -1 : index < 0 || index >= moves.size())
                throw new Rejected("Langkah tidak sah.");
            game.play(index == -1 ? null : moves.get(index));
            while (!game.over && game.turn != state.seat) game.play(Game.hint(game.moves()));
            if (game.over) {
                finishedAt = System.currentTimeMillis();
                int[] row = new int[SEATS];
                for (int i = 0; i < SEATS; i++) row[i] = game.points(i);
                state.scores = Arrays.copyOf(state.scores, state.scores.length + 1);
                state.scores[state.scores.length - 1] = row;
            }
            state.revision++;
        }

        String view() {
            State s = state;
            Game g = s.game;
            Map<String,Object> data = new HashMap<>();
            data.put("id", id);
            data.put("revision", s.revision);
            data.put("seat", s.seat);
            data.put("names", Arrays.asList(s.names));
            data.put("code", s.code);
            data.put("round", s.roundNumber());
            data.put("rounds", s.rounds);
            data.put("finished", s.finished());
            if (!s.code.isEmpty()) {
                data.put("publicRoom", s.publicRoom);
                List<Boolean> down = new ArrayList<>(), wait = new ArrayList<>();
                for (boolean value : s.disconnected) down.add(value);
                for (boolean value : s.waiting) wait.add(value);
                data.put("disconnected", down);
                data.put("waiting", wait);
                data.put("turnSecondsLeft", s.turnSecondsLeft);
                // Own seat session, returned only to its owner so the
                // browser can save it for reconnect. Never rendered.
                if (!s.finished()) data.put("resume", Map.of("code", s.code, "token", s.token));
                List<Boolean> ready = new ArrayList<>();
                for (boolean value : s.ready) ready.add(value);
                data.put("ready", ready);
            }
            // Result-image timing (epoch ms). PvP times come from the room
            // server; solo times are recorded here. 0 = old server.
            data.put("startedAt", s.code.isEmpty() ? startedAt : s.startedAt);
            data.put("roundStartedAt", s.code.isEmpty() ? roundStartedAt : s.roundStartedAt);
            data.put("finishedAt", s.code.isEmpty() ? finishedAt : s.finishedAt);
            if (!s.code.isEmpty()) {
                data.put("chats", chats);
                data.put("chatRevision", chatRevision);
                data.put("chatUnavailable", chatUnavailable);
            }
            if (g != null) {
                data.put("match", g.matchId);
                data.put("turn", g.turn);
                data.put("over", g.over);
                data.put("expanded", g.expandedExtensions);
                data.put("opened", g.opened[s.seat]);
                data.put("hand", g.hands.get(s.seat));
                data.put("sizes", g.hands.stream().map(List::size).toList());
                data.put("last", Arrays.asList(g.last));
                data.put("groups", g.table.stream().map(Game.Group::label).toList());
                data.put("groupCards", g.table.stream().map(Game.Group::physicals).toList());
                data.put("runs", g.table.stream().map(group -> group.run).toList());
                data.put("stackedRuns", g.table.stream().map(group -> stackedRun(g, group)).toList());
                if (g.over) {
                    List<String> details = new ArrayList<>();
                    for (int i = 0; i < SEATS; i++) details.add(g.hasPoints(i) ? g.pointDetails(i) : "Tidak tersedia");
                    data.put("details", details);
                    data.put("result", g.result());
                    int[][] scores = s.scores;
                    if (s.rounds == 1 && scores.length == 0) {
                        int[] row = new int[SEATS];
                        boolean complete = true;
                        for (int i = 0; i < SEATS; i++) {
                            if (!g.hasPoints(i)) complete = false;
                            else row[i] = g.points(i);
                        }
                        if (complete) scores = new int[][]{row};
                    }
                    data.put("scores", Arrays.stream(scores).map(row -> Arrays.stream(row).boxed().toList()).toList());
                } else if (g.turn == s.seat) {
                    List<Game.Move> options = g.moves();
                    data.put("hint", options.indexOf(Game.hint(options)));
                    data.put("moves", options.stream().map(m -> Map.of("cards", m.cards, "target", m.target,
                            "kind", m.target < 0 ? (m.group.run ? "seri" : "pok") : "sambung",
                            "joker", jokerPlacement(g, m), "label", m.target < 0 ? m.groups.stream().map(Game.Group::label)
                            .collect(Collectors.joining(" / ")) : m.extended.label())).toList());
                }
            }
            return json(data);
        }
    }
}
