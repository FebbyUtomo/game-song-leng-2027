package id.febby.songleng;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
import static id.febby.songleng.RoomApi.*;

public final class RoomServer {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final Map<String, Room> rooms = new HashMap<>();
    private record Creation(String address, long time) {}
    private final Deque<Creation> creations = new ArrayDeque<>();
    private record FailedJoin(String address, long time) {}
    private final Deque<FailedJoin> failedJoins = new ArrayDeque<>();
    private final Map<String, Long> nextJoin = new HashMap<>();
    private final Deque<Creation> listRequests = new ArrayDeque<>();
    private int waitingJoins;
    private final HttpServer server;
    private final LongSupplier clock;
    private final ExecutorService workers = new ThreadPoolExecutor(8, 8, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(128), new ThreadPoolExecutor.CallerRunsPolicy());

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        new RoomServer(new InetSocketAddress(port)).start();
    }

    RoomServer(InetSocketAddress address) throws IOException {
        this(address, () -> System.nanoTime() / 1_000_000L);
    }

    RoomServer(InetSocketAddress address, LongSupplier clock) throws IOException {
        this.clock = clock;
        server = HttpServer.create(address, 64);
        server.createContext(PATH, this::handle);
        server.createContext(Spectator.PATH, this::watch);
        server.createContext("/song-leng/chat", this::chat);
        server.createContext("/song-leng/rooms", this::roomsList);
        // Public web game on the same process/port: /, static assets, /game, /server.
        server.createContext("/", new WebServer(this)::handle);
        server.setExecutor(workers);
    }

    int start() {
        server.start();
        return server.getAddress().getPort();
    }

    void stop() {
        server.stop(0);
        workers.shutdownNow();
    }

    private void roomsList(HttpExchange exchange) throws IOException {
        try (exchange) {
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            if (!"/song-leng/rooms".equals(exchange.getRequestURI().getPath()) ||
                    !"POST".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            List<PublicRoom> list;
            try {
                list = publicRooms(clientAddress(exchange));
            } catch (Rejected e) {
                exchange.sendResponseHeaders(429, -1);
                return;
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(VERSION);
            out.writeByte(list.size());
            for (PublicRoom room : list) {
                out.writeUTF(room.code());
                out.writeUTF(room.host());
                out.writeByte(room.players());
                out.writeByte(room.rounds());
            }
            exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, bytes.size());
            bytes.writeTo(exchange.getResponseBody());
        }
    }

    // Public rooms waiting for players. Private, full, and started rooms
    // never appear; no token, card, or chat data leaves through here.
    synchronized List<PublicRoom> publicRooms(String address) throws Rejected {
        long now = clock.getAsLong();
        while (!listRequests.isEmpty() && now - listRequests.getFirst().time() >= 60000)
            listRequests.removeFirst();
        if (listRequests.stream().filter(c -> c.address().equals(address)).count() >= 120)
            throw new Rejected("Terlalu sering memuat daftar ruang.");
        listRequests.addLast(new Creation(address, now));
        sweepRooms(now);
        List<PublicRoom> list = new ArrayList<>();
        rooms.entrySet().stream()
                .filter(e -> e.getValue().publicRoom && e.getValue().game == null
                        && e.getValue().count() < SEATS)
                .sorted(Comparator.comparingLong(e -> e.getValue().createdAt))
                .limit(50)
                .forEach(e -> list.add(new PublicRoom(e.getKey(), e.getValue().names[0],
                        e.getValue().count(), e.getValue().rounds)));
        return list;
    }

    // Lobby hygiene, run before every room operation: guests whose
    // heartbeat stopped for 60s are auto-kicked, guests not ready within
    // 3 minutes are auto-kicked, and a host missing for 60s hands the
    // room to the oldest remaining player (dissolved when nobody is
    // left) so no zombie room stays in the public list.
    synchronized void sweepRooms(long now) {
        rooms.values().removeIf(room -> room.expired(now));
    }

    private void watch(HttpExchange exchange) throws IOException {
        try (exchange) {
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            if (!Spectator.PATH.equals(exchange.getRequestURI().getPath()) ||
                    !"POST".equals(exchange.getRequestMethod()) ||
                    !"application/octet-stream".equals(exchange.getRequestHeaders().getFirst("Content-Type"))) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            String code = new String(exchange.getRequestBody().readNBytes(9), java.nio.charset.StandardCharsets.UTF_8);
            if (!code.matches("[0-9]{8}")) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            String view;
            try {
                view = spectatorView(clientAddress(exchange), code);
            } catch (Rejected e) {
                exchange.sendResponseHeaders(429, -1);
                return;
            }
            if (view == null) {
                exchange.sendResponseHeaders(410, -1);
                return;
            }
            byte[] body = view.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
    }

    // Viewing must never refresh a player's presence, skip a turn or deal a round.
    synchronized String spectatorView(String address, String code) throws Rejected {
        checkJoin(address, clock.getAsLong());
        long now = clock.getAsLong();
        sweepRooms(now);
        Room room = rooms.get(code);
        if (room == null || room.timedOut(now)) {
            if (failedJoins.size() >= 4096) failedJoins.removeFirst();
            failedJoins.addLast(new FailedJoin(address, now));
            return null;
        }
        return Spectator.snapshot(code, room.tableId, room.revision, room.names, room.rounds,
                room.scores, room.game, room.disconnected(now), room.waiting,
                room.turnSecondsLeft(now));
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!"POST".equals(exchange.getRequestMethod()) ||
                    !"application/octet-stream".equals(exchange.getRequestHeaders().getFirst("Content-Type"))) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            byte[] body = exchange.getRequestBody().readNBytes(513);
            if (body.length > 512) {
                exchange.sendResponseHeaders(413, -1);
                return;
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(VERSION);
            try {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(body));
                if (in.readUnsignedByte() != VERSION) throw new Rejected("Versi aplikasi berbeda.");
                int action = in.readUnsignedByte();
                String code = in.readUTF(), token = in.readUTF(), input = in.readUTF();
                int revision = in.readInt(), move = in.readInt();
                boolean actionExtension = in.read() == 1;
                boolean expanded = in.read() == EXTENSION_RULES;
                boolean presenceAware = action == POLL && in.read() == 3;
                request(clientAddress(exchange), action, code, token, input,
                        revision, move, actionExtension, expanded, presenceAware, out);
            } catch (Rejected e) {
                out.writeUTF(e.getMessage());
            } catch (EOFException | UTFDataFormatException e) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, bytes.size());
            bytes.writeTo(exchange.getResponseBody());
        }
    }

    record ChatMsg(int seq, int seat, String name, String text) {}
    record ChatView(int revision, List<ChatMsg> messages) {}

    static final int MAX_CHAT = 200;
    static final long CHAT_COOLDOWN_MS = 1000;

    // Chat lives in the room, keyed by the seated player's token. Spectators
    // have no token and can never read or post. Chat has its own revision so
    // a message never invalidates a move another player is about to play.
    synchronized ChatView chat(String code, String token, String text, int since) throws Rejected {
        long now = clock.getAsLong();
        sweepRooms(now);
        Room room = rooms.get(code);
        int seat = room == null ? -1 : Arrays.asList(room.tokens).indexOf(token);
        if (seat < 0) throw new Rejected(room != null && room.kickedTokens.containsKey(token)
                ? room.kickedTokens.get(token) : "Sesi berakhir.");
        room.seen[seat] = now;
        if (text != null) {
            String clean = text.replaceAll("[\\p{Cc}\\p{Cf}]", " ").replaceAll("\\s+", " ").trim();
            if (clean.isEmpty()) throw new Rejected("Pesan kosong.");
            if (clean.codePointCount(0, clean.length()) > MAX_CHAT)
                throw new Rejected("Pesan maksimal " + MAX_CHAT + " karakter.");
            if (now - room.lastChatAt[seat] < CHAT_COOLDOWN_MS)
                throw new Rejected("Terlalu cepat. Tunggu sebentar sebelum chat lagi.");
            room.lastChatAt[seat] = now;
            room.chats.addLast(new ChatMsg(++room.chatRevision, seat, room.names[seat], clean));
            while (room.chats.size() > 50) room.chats.removeFirst();
        }
        List<ChatMsg> fresh = new ArrayList<>();
        for (ChatMsg msg : room.chats) if (msg.seq() > since) fresh.add(msg);
        return new ChatView(room.chatRevision, fresh);
    }

    private void chat(HttpExchange exchange) throws IOException {
        try (exchange) {
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            if (!"/song-leng/chat".equals(exchange.getRequestURI().getPath()) ||
                    !"POST".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            byte[] raw = exchange.getRequestBody().readNBytes(4097);
            if (raw.length > 4096) {
                exchange.sendResponseHeaders(413, -1);
                return;
            }
            Map<String, String> fields = new HashMap<>();
            for (String pair : new String(raw, java.nio.charset.StandardCharsets.UTF_8).split("&")) {
                String[] parts = pair.split("=", 2);
                if (parts.length == 2) fields.put(parts[0],
                        java.net.URLDecoder.decode(parts[1], java.nio.charset.StandardCharsets.UTF_8));
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            try {
                int since = Integer.parseInt(fields.getOrDefault("since", "0"));
                ChatView view = chat(fields.getOrDefault("code", ""), fields.getOrDefault("token", ""),
                        fields.containsKey("text") ? fields.get("text") : null, since);
                out.writeUTF("");
                out.writeInt(view.revision());
                out.writeByte(view.messages().size());
                for (ChatMsg msg : view.messages()) {
                    out.writeInt(msg.seq());
                    out.writeByte(msg.seat());
                    out.writeUTF(msg.name());
                    out.writeUTF(msg.text());
                }
            } catch (Rejected e) {
                out.writeUTF(e.getMessage());
            } catch (NumberFormatException e) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, bytes.size());
            bytes.writeTo(exchange.getResponseBody());
        }
    }

    // In-process equivalent of RoomApi.call for the bundled web game.
    State localCall(String address, int action, String code, String token, String input,
                    int revision, int move) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(VERSION);
        try {
            request(address, action, code.trim().toUpperCase(java.util.Locale.ROOT), token, input,
                    revision, move, action == JOIN || action == PLAY,
                    action == CREATE || action == JOIN || action == PLAY, true, out);
        } catch (Rejected e) {
            out.writeUTF(e.getMessage());
        }
        out.flush();
        return parse(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }

    private static String randomId(int length, String alphabet) {
        StringBuilder id = new StringBuilder();
        for (int i = 0; i < length; i++) id.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        return id.toString();
    }

    private static String clientAddress(HttpExchange exchange) {
        return exchange.getRemoteAddress().getAddress().getHostAddress();
    }

    private void checkCreation(String address, long now) throws Rejected {
        while (!creations.isEmpty() && now - creations.getFirst().time() >= 60000)
            creations.removeFirst();
        if (creations.size() >= 1000 ||
                creations.stream().filter(c -> c.address().equals(address)).count() >= 5)
            throw new Rejected("Terlalu sering membuat ruang. Coba lagi dalam satu menit.");
        if (rooms.values().stream().filter(r -> r.creator.equals(address)).count() >= 10)
            throw new Rejected("Terlalu banyak ruang aktif dari jaringan ini.");
        creations.addLast(new Creation(address, now));
    }

    private void checkJoin(String address, long now) throws Rejected {
        while (!failedJoins.isEmpty() && now - failedJoins.getFirst().time() >= 60_000)
            failedJoins.removeFirst();
        if (failedJoins.stream().filter(f -> f.address().equals(address)).limit(5).count() < 5) return;

        // Pace requests instead of locking out a shared Wi-Fi. Reserve workers for active games.
        long current = System.nanoTime();
        nextJoin.values().removeIf(deadline -> deadline - current <= 0);
        long slot = nextJoin.getOrDefault(address, current);
        if (slot > current && waitingJoins >= 4) throw new Rejected("Banyak yang bergabung. Coba lagi sebentar.");
        nextJoin.put(address, slot + TimeUnit.SECONDS.toNanos(1));
        if (slot == current) return;
        waitingJoins++;
        try {
            long remaining;
            while ((remaining = slot - System.nanoTime()) > 0)
                TimeUnit.NANOSECONDS.timedWait(this, remaining);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Rejected("Coba lagi sebentar.");
        } finally {
            waitingJoins--;
        }
    }

    synchronized void request(String address, int action, String code, String token, String input, int revision,
                              int move, boolean supportsActionExtension, boolean expandedExtensions,
                              boolean presenceAware, DataOutputStream out) throws IOException {
        if (action == JOIN) {
            input = name(input);
            checkJoin(address, clock.getAsLong());
        }
        long now = clock.getAsLong();
        sweepRooms(now);
        if (action == CREATE) {
            if (rooms.size() >= 500) throw new Rejected("Server penuh. Coba lagi nanti.");
            String host = name(input);
            // Older APKs send -1 (or 0) and stop polling after one deal.
            boolean singleDeal = move == -1 || move == 0;
            if (!singleDeal && (move < MIN_ROUNDS || move > MAX_ROUNDS))
                throw new Rejected("Pilih 3–10 ronde.");
            int rounds = singleDeal ? 1 : move;
            checkCreation(address, now);
            if (code.isEmpty()) {
                // APK 1.3 only accepts digits 2–9 in invitations.
                do { code = randomId(8, "23456789"); } while (rooms.containsKey(code));
            } else {
                if (!code.matches("[0-9]{8}")) throw new Rejected("Nomor ruang harus 8 digit.");
                if (rooms.containsKey(code)) throw new Rejected("Nomor ruang sudah dipakai. Pilih nomor lain.");
            }
            rooms.put(code, new Room(address, host, now, rounds, !singleDeal && expandedExtensions,
                    revision == VIS_PUBLIC));
        }
        Room room = rooms.get(code);
        int seat;
        if (action == JOIN) {
            try {
                if (room == null) throw new Rejected("Ruang tidak ditemukan atau sudah ditutup.");
                if (room.rounds > 1 && !supportsActionExtension)
                    throw new Rejected("Perbarui APK untuk masuk ke meja multironde.");
                if (room.expandedExtensions && !expandedExtensions)
                    throw new Rejected("Perbarui APK untuk memakai aturan sambung baru.");
                seat = room.join(input, now);
            } catch (Rejected failed) {
                if (failedJoins.size() >= 4096) failedJoins.removeFirst();
                failedJoins.addLast(new FailedJoin(address, now));
                throw failed;
            }
        } else if (action == CREATE) seat = 0;
        else {
            if (room == null) throw new Rejected("Sesi berakhir.");
            seat = Arrays.asList(room.tokens).indexOf(token);
            if (seat < 0) throw new Rejected(room.kickedTokens.containsKey(token)
                    ? room.kickedTokens.get(token) : "Sesi berakhir.");
            if (action == READY || action == KICK) room.seen[seat] = now;
            if (action == PLAY || action == POLL || action == START && room.game == null) {
                if (room.game != null && room.game.turn == seat) room.expireTurn(now);
                room.seen[seat] = now;
                if (action == POLL && room.betweenRounds() && now - room.finishedAt >= BREAK_SECONDS * 1000L)
                    room.deal(now);
                room.expireTurn(now);
            }
            if (action == LEAVE || (action == POLL && revision == room.revision && !presenceAware)) {
                if (room.game == null || !room.game.over || room.betweenRounds()) {
                    if (seat == 0 || room.game != null) rooms.remove(code);
                    else room.remove(seat);
                }
            } else if (action == READY) {
                if (room.game != null) throw new Rejected("Permainan sudah dimulai.");
                if (seat == 0) throw new Rejected("Pembuat ruang dianggap siap.");
                room.setReady(seat, move == 1, now);
            } else if (action == KICK) {
                if (seat != 0) throw new Rejected("Hanya pembuat ruang yang bisa mengeluarkan pemain.");
                if (room.game != null) throw new Rejected("Pemain hanya bisa dikeluarkan sebelum permainan dimulai.");
                if (move < 1 || move >= SEATS || room.tokens[move] == null)
                    throw new Rejected("Pemain itu sudah tidak ada di ruang.");
                room.kick(move, "Kamu dikeluarkan host dari ruang ini.", true);
            } else if (action == START) {
                if (seat != 0 || room.game != null || Arrays.asList(room.tokens).contains(null))
                    throw new Rejected("Hanya pembuat ruang dapat memulai saat lima pemain siap.");
                for (int i = 1; i < SEATS; i++)
                    if (!room.ready[i]) throw new Rejected("Tunggu semua pemain menekan Siap.");
                for (long last : room.seen)
                    if (now - last > 10000) throw new Rejected("Tunggu semua pemain terhubung.");
                room.deal(now);
            } else if (action == PLAY) {
                if (room.revision != revision || room.game == null || room.game.over ||
                        room.game.turn != seat) throw new Rejected("Giliran telah berubah.");
                if (room.expandedExtensions && !expandedExtensions)
                    throw new Rejected("Perbarui APK untuk memakai aturan sambung baru.");
                List<Game.Move> options = room.game.moves();
                // APK 1.5/1.6 index moves with only the wild ace when both jokers are held.
                if (!supportsActionExtension && room.game.hands.get(seat).contains(Game.WILD_ACE))
                    options.removeIf(option -> option.cards.contains(Game.JOKER)
                            || option.cards.contains(Game.JOKER_BLACK));
                if (options.isEmpty() ? move != -1 : move < 0 || move >= options.size())
                    throw new Rejected("Langkah tidak sah.");
                room.game.play(move == -1 ? null : options.get(move));
                room.revision++;
                room.turnStartedAt = now;
                if (room.game.over) room.finishRound(now);
            } else if (action != POLL) throw new Rejected("Perintah tidak dikenal.");
        }
        out.writeUTF("");
        if (action == LEAVE || (action == POLL && revision == room.revision && !presenceAware)) {
            out.writeBoolean(false);
            return;
        }
        out.writeBoolean(true);
        out.writeUTF(code);
        out.writeUTF(room.tokens[seat]);
        out.writeByte(seat);
        out.writeInt(room.revision);
        for (String player : room.names) out.writeUTF(player == null ? "" : player);
        out.writeBoolean(room.game != null);
        if (room.game != null) writeGame(out, room.game, seat);
        if (room.rounds > 1) {
            out.writeByte(room.rounds);
            out.writeUTF(room.tableId);
            out.writeByte(room.scores.size());
            for (int[] row : room.scores) for (int points : row) out.writeInt(points);
            out.writeByte(room.expandedExtensions ? EXTENSION_RULES : 0);
        }
        // Result-image timing (epoch ms): match start, round start, round
        // finish. Appended after every older field, so old clients that
        // stop reading earlier are unaffected; 0 means not started yet.
        out.writeByte(1);
        out.writeLong(room.startedAt);
        out.writeLong(room.roundStartedAt);
        out.writeLong(room.finishedAt);
        out.writeByte(2);
        out.writeBoolean(room.publicRoom);
        for (boolean ready : room.ready) out.writeBoolean(ready);
        // Presence + waiting + turn timer (marker 3), appended after
        // every older field. No token leaves through here: only a
        // disconnected flag per seat, whether the seat was auto-passed
        // and waits for the next round, and seconds left for the
        // player whose turn it is (-1 when no timer runs).
        out.writeByte(3);
        for (boolean down : room.disconnected(now)) out.writeBoolean(down);
        for (boolean wait : room.waiting) out.writeBoolean(wait);
        out.writeInt(room.turnSecondsLeft(now));
    }

    private static final class Room {
        final String creator;
        final String tableId = UUID.randomUUID().toString();
        final int rounds;
        final boolean expandedExtensions;
        final boolean publicRoom;
        final long createdAt;
        final boolean[] ready = new boolean[SEATS];
        final long[] joinedAt = new long[SEATS];
        final long[] notReadySince = new long[SEATS];
        final Set<String> blockedNames = new HashSet<>();
        final Map<String, String> kickedTokens = new HashMap<>();
        final List<int[]> scores = new ArrayList<>();
        final String[] names = new String[SEATS], tokens = new String[SEATS];
        final long[] seen = new long[SEATS];
        final Deque<ChatMsg> chats = new ArrayDeque<>();
        final long[] lastChatAt = new long[SEATS];
        int chatRevision;
        int firstPlayer;
        int revision = 1;
        long startedAt, roundStartedAt, finishedAt;
        long turnStartedAt;
        final boolean[] waiting = new boolean[SEATS];
        Game game;

        Room(String address, String host, long now, int rounds, boolean expandedExtensions,
             boolean publicRoom) {
            this.expandedExtensions = expandedExtensions;
            this.publicRoom = publicRoom;
            createdAt = now;
            creator = address;
            this.rounds = rounds;
            names[0] = host;
            tokens[0] = randomId(32, ALPHABET);
            seen[0] = joinedAt[0] = now;
            ready[0] = true;
            Arrays.fill(lastChatAt, now - CHAT_COOLDOWN_MS);
        }

        int join(String player, long now) throws Rejected {
            int seat = Arrays.asList(tokens).indexOf(null);
            if (game != null || seat < 0) throw new Rejected("Ruang penuh atau sudah bermain.");
            if (blockedNames.contains(player.toLowerCase(Locale.ROOT)))
                throw new Rejected("Kamu dikeluarkan host dari ruang ini.");
            for (String other : names)
                if (player.equalsIgnoreCase(other)) throw new Rejected("Nama sudah dipakai di ruang ini.");
            names[seat] = player;
            tokens[seat] = randomId(32, ALPHABET);
            seen[seat] = joinedAt[seat] = notReadySince[seat] = now;
            ready[seat] = false;
            revision++;
            return seat;
        }

        void remove(int seat) {
            tokens[seat] = names[seat] = null;
            ready[seat] = false;
            revision++;
        }

        int count() {
            int n = 0;
            for (String token : tokens) if (token != null) n++;
            return n;
        }

        void setReady(int seat, boolean value, long now) {
            if (ready[seat] == value) return;
            ready[seat] = value;
            if (!value) notReadySince[seat] = now;
            revision++;
        }

        // Manual host kick also blocks the name from rejoining this room;
        // auto-kick (heartbeat / not ready) only ends the seat session.
        void kick(int seat, String message, boolean blockName) {
            if (tokens[seat] == null) return;
            kickedTokens.put(tokens[seat], message);
            if (blockName) blockedNames.add(names[seat].toLowerCase(Locale.ROOT));
            remove(seat);
        }

        private void swapSeats(int a, int b) {
            String name = names[a]; names[a] = names[b]; names[b] = name;
            String token = tokens[a]; tokens[a] = tokens[b]; tokens[b] = token;
            long seenAt = seen[a]; seen[a] = seen[b]; seen[b] = seenAt;
            long joined = joinedAt[a]; joinedAt[a] = joinedAt[b]; joinedAt[b] = joined;
            long waiting = notReadySince[a]; notReadySince[a] = notReadySince[b]; notReadySince[b] = waiting;
            long chat = lastChatAt[a]; lastChatAt[a] = lastChatAt[b]; lastChatAt[b] = chat;
            boolean readyA = ready[a]; ready[a] = ready[b]; ready[b] = readyA;
        }

        private static final long TIMEOUT = 120_000L;

        void deal(long now) {
            // PvP: round 1 is opened by the host (seat 0); every later
            // round is opened by the previous round's highest scorer
            // (BangBoss, 28 Dec 2026). Solo/computer mode never reaches
            // this room server, so it keeps its current first player.
            if (!scores.isEmpty())
                firstPlayer = Game.nextFirstPlayer(scores.get(scores.size() - 1), firstPlayer);
            if (startedAt == 0) startedAt = now;
            roundStartedAt = now;
            finishedAt = 0;
            game = new Game(RANDOM, names, scores.size() + 1);
            game.turn = firstPlayer;
            turnStartedAt = now;
            Arrays.fill(waiting, false);
            game.expandedExtensions = expandedExtensions;
            revision++;
        }

        void finishRound(long now) {
            finishedAt = now;
            int[] row = new int[SEATS];
            for (int p = 0; p < SEATS; p++) row[p] = game.points(p);
            scores.add(row);
        }

        boolean betweenRounds() {
            return game != null && game.over && scores.size() < rounds;
        }

        static final long DISCONNECTED_MS = 10_000L;

        boolean[] disconnected(long now) {
            boolean[] down = new boolean[SEATS];
            for (int i = 0; i < SEATS; i++)
                down[i] = tokens[i] != null && now - seen[i] > DISCONNECTED_MS;
            return down;
        }

        // Only the player whose turn it is has a timer, and it only
        // appears after 60 seconds without a move (BangBoss, 31 Dec
        // 2026 18:30 WIB): -1 hides it for the first minute, then it
        // counts down the remaining 60 of the 120-second limit.
        // Any move ends the turn and resets this for the next player.
        static final long TIMER_SHOW_AFTER_MS = 60_000L;

        int turnSecondsLeft(long now) {
            if (game == null || game.over) return -1;
            if (now - turnStartedAt < TIMER_SHOW_AFTER_MS) return -1;
            long left = turnStartedAt + TIMEOUT - now;
            return (int) Math.max(0, Math.min(60, (left + 999) / 1000));
        }

        // Turn timer expiry: the player is auto-passed (PASS) and from
        // then on waits for the next round, even after reconnecting
        // (BangBoss, 31 Dec 2026 18:26 WIB). Their seat stays theirs;
        // Game.play already skips passed seats, so their later turns
        // never wait another 120 seconds. A player who returns before
        // the timer ends simply keeps playing this round.
        void expireTurn(long now) {
            if (game == null || game.over || now - turnStartedAt <= TIMEOUT) return;
            int player = game.turn;
            game.play(null);
            game.last[player] = "PASS";
            waiting[player] = true;
            revision++;
            turnStartedAt = now;
            if (game.over) finishRound(now);
        }

        long lastContact() {
            long last = seen[0];
            for (long time : seen) last = Math.max(last, time);
            return last;
        }

        boolean timedOut(long now) {
            if (game != null) return game.over && !betweenRounds() ? now - finishedAt > TIMEOUT
                    : now - lastContact() > 600_000L;
            return false; // lobby lifetime is governed by sweepLobby below
        }

        static final long HEARTBEAT_MS = 60_000L;
        static final long NOT_READY_MS = 180_000L;

        boolean expired(long now) {
            if (timedOut(now)) return true;
            if (game != null) return false;
            return sweepLobby(now);
        }

        // Returns true when the room should be dissolved.
        boolean sweepLobby(long now) {
            for (int i = 1; i < SEATS; i++) {
                if (tokens[i] == null) continue;
                if (now - seen[i] > HEARTBEAT_MS)
                    kick(i, "Kamu dikeluarkan karena tidak aktif di ruang ini.", false);
                else if (!ready[i] && now - notReadySince[i] > NOT_READY_MS)
                    kick(i, "Kamu dikeluarkan karena belum menekan Siap.", false);
            }
            if (now - seen[0] <= HEARTBEAT_MS) return false;
            int oldest = -1;
            for (int i = 1; i < SEATS; i++)
                if (tokens[i] != null && (oldest < 0 || joinedAt[i] < joinedAt[oldest])) oldest = i;
            if (oldest < 0) return true; // host gone, nobody left: dissolve
            // Host missing: oldest remaining player becomes host (seat 0).
            swapSeats(0, oldest);
            ready[0] = true;
            // Old host keeps a guest seat with a fresh grace period to
            // return and press Siap instead of being auto-kicked at once.
            seen[oldest] = notReadySince[oldest] = now;
            ready[oldest] = false;
            revision++;
            return false;
        }
    }
}
