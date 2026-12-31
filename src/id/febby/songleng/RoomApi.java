package id.febby.songleng;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

final class RoomApi {
    static final int CREATE = 1, JOIN = 2, POLL = 3, START = 4, PLAY = 5, LEAVE = 6, READY = 7, KICK = 8;
    // CREATE carries visibility in the revision field: 1 = Umum (listed),
    // 2 = Private, 0 = old client (treated Private, the safe default).
    static final int VIS_PUBLIC = 1, VIS_PRIVATE = 2;
    static final int SEATS = Game.PLAYERS;
    static final int MIN_ROUNDS = 3, DEFAULT_ROUNDS = 5, MAX_ROUNDS = 10;
    static final int BREAK_SECONDS = 15;
    static final int VERSION = 1;
    static final int EXTENSION_RULES = 2;
    static final String PATH = "/song-leng/room";

    static final class Rejected extends IOException {
        Rejected(String message) { super(message); }
    }

    static String name(String input) throws Rejected {
        String value = input.trim().replaceAll("[\\p{Z} ]+", " ").trim();
        if (!value.matches("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N} ._'’-]{0,13}"))
            throw new Rejected("Nama wajib diisi, 1–14 karakter. Awali dengan huruf atau angka.");
        return value;
    }

    static final class State implements Serializable {
        String code, token;
        int seat, revision;
        final String[] names = new String[SEATS];
        Game game;
        String tableId;
        int rounds = 1;
        int[][] scores = new int[0][SEATS];
        long startedAt, roundStartedAt, finishedAt; // epoch ms, 0 = server lama
        boolean publicRoom;
        final boolean[] ready = new boolean[SEATS];
        // Reconnect presence (marker 3): per-seat disconnected flag
        // (no contact for over 10s) and seconds left on the current
        // turn only, shown after 60s without a move; -1 while hidden
        // (first minute, lobby, round over, or an older server).
        final boolean[] disconnected = new boolean[SEATS];
        // Seats auto-passed this round: back in the room, but waiting
        // for the next round instead of playing this one.
        final boolean[] waiting = new boolean[SEATS];
        int turnSecondsLeft = -1;

        boolean finished() {
            return game != null && game.over && (rounds == 1 || scores.length == rounds);
        }

        int roundNumber() {
            return scores.length + (game != null && game.over && rounds > 1 ? 0 : 1);
        }

        int count() {
            int n = 0;
            for (String name : names) if (!name.isEmpty()) n++;
            return n;
        }
    }

    static State call(String server, int action, String code, String token, String name,
                      int revision, int move) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(body);
        out.writeByte(VERSION);
        out.writeByte(action);
        out.writeUTF(code.trim().toUpperCase(Locale.ROOT));
        out.writeUTF(token);
        out.writeUTF(name);
        out.writeInt(revision);
        out.writeInt(move);
        if (action == JOIN) out.writeBoolean(true); // Can continue after a completed deal.
        if (action == PLAY) out.writeBoolean(true); // Can choose either type of joker.
        if (action == CREATE || action == JOIN || action == PLAY) {
            if (action == CREATE) out.writeBoolean(false); // Reserved action flag.
            out.writeByte(EXTENSION_RULES);
        }
        // Presence-aware poll: always return state so putus/menunggu
        // flags stay fresh. Older clients omit this byte and keep the
        // revision shortcut (null when nothing changed).
        if (action == POLL) out.writeByte(3);

        HttpURLConnection http = (HttpURLConnection) new URL(server + PATH).openConnection();
        http.setInstanceFollowRedirects(false);
        http.setConnectTimeout(6000);
        http.setReadTimeout(8000);
        http.setRequestMethod("POST");
        http.setDoOutput(true);
        http.setRequestProperty("Content-Type", "application/octet-stream");
        http.setFixedLengthStreamingMode(body.size());
        try {
            try (OutputStream stream = http.getOutputStream()) {
                body.writeTo(stream);
            }
            if (http.getResponseCode() != 200) throw new IOException();
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(http.getInputStream()))) {
                return parse(in);
            }
        } finally {
            http.disconnect();
        }
    }

    static final class PublicRoom {
        private final String code, host;
        private final int players, rounds;
        PublicRoom(String code, String host, int players, int rounds) {
            this.code = code; this.host = host; this.players = players; this.rounds = rounds;
        }
        String code() { return code; }
        String host() { return host; }
        int players() { return players; }
        int rounds() { return rounds; }
    }

    // Public lobby list: code, host name, seats taken, rounds. Never a
    // seat token, hand card, or chat content.
    static List<PublicRoom> publicRooms(String server) throws IOException {
        HttpURLConnection http = (HttpURLConnection) new URL(server + "/song-leng/rooms").openConnection();
        http.setInstanceFollowRedirects(false);
        http.setConnectTimeout(6000);
        http.setReadTimeout(8000);
        http.setRequestMethod("POST");
        http.setDoOutput(true);
        http.setRequestProperty("Content-Type", "application/octet-stream");
        http.setFixedLengthStreamingMode(0);
        try {
            try (OutputStream stream = http.getOutputStream()) { }
            if (http.getResponseCode() == 429) throw new Rejected("Terlalu sering memuat daftar ruang. Coba lagi sebentar.");
            if (http.getResponseCode() != 200) throw new IOException();
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(http.getInputStream()))) {
                if (in.readUnsignedByte() != VERSION) throw new IOException();
                int count = in.readUnsignedByte();
                List<PublicRoom> rooms = new ArrayList<>();
                for (int i = 0; i < count; i++)
                    rooms.add(new PublicRoom(in.readUTF(), in.readUTF(),
                            in.readUnsignedByte(), in.readUnsignedByte()));
                return rooms;
            }
        } finally {
            http.disconnect();
        }
    }

    static State parse(DataInputStream in) throws IOException {
        if (in.readUnsignedByte() != VERSION) throw new IOException();
        String error = in.readUTF();
        if (!error.isEmpty()) throw new Rejected(error);
        if (!in.readBoolean()) return null;
        State state = new State();
        state.code = in.readUTF();
        state.token = in.readUTF();
        state.seat = index(in, SEATS);
        state.revision = in.readInt();
        for (int i = 0; i < SEATS; i++) state.names[i] = in.readUTF();
        if (in.readBoolean()) state.game = readGame(in, state);
        in.mark(1);
        int rounds = in.read();
        if (rounds == 1) { in.reset(); rounds = -1; } // timing marker, 1-round room
        if (rounds != -1) {
            if (rounds < MIN_ROUNDS || rounds > MAX_ROUNDS) throw new IOException();
            state.rounds = rounds;
            state.tableId = in.readUTF();
            int completed = index(in, rounds + 1);
            if (state.game == null ? completed != 0 :
                    state.game.over ? completed == 0 : completed == rounds) throw new IOException();
            state.scores = new int[completed][SEATS];
            for (int[] row : state.scores)
                for (int i = 0; i < SEATS; i++) row[i] = in.readInt();
        }
        // Older servers end the response after scores. Move indices must
        // agree. The expanded-rules byte (0 or 2) is present whenever the
        // rounds block is, lobby included; peek so a timing marker (1)
        // from a server without it is not consumed.
        if (rounds != -1) {
            in.mark(1);
            int expanded = in.read();
            if (expanded == 0 || expanded == EXTENSION_RULES) {
                if (state.game != null)
                    state.game.expandedExtensions = expanded == EXTENSION_RULES;
            } else in.reset();
        }
        // Result-image timing appended by newer servers (marker byte 1).
        in.mark(1);
        if (in.read() == 1) {
            state.startedAt = in.readLong();
            state.roundStartedAt = in.readLong();
            state.finishedAt = in.readLong();
        } else in.reset();
        // Lobby info appended by newer servers (marker byte 2): visibility
        // plus per-seat ready flags. Old servers simply end the response.
        if (in.read() == 2) {
            state.publicRoom = in.readBoolean();
            for (int i = 0; i < SEATS; i++) state.ready[i] = in.readBoolean();
        }
        // Presence + turn timer appended by newer servers (marker 3).
        // Older clients stop reading before this and are unaffected.
        if (in.read() == 3) {
            for (int i = 0; i < SEATS; i++) state.disconnected[i] = in.readBoolean();
            for (int i = 0; i < SEATS; i++) state.waiting[i] = in.readBoolean();
            state.turnSecondsLeft = in.readInt();
        }
        return state;
    }

    private static int index(DataInputStream in, int limit) throws IOException {
        int value = in.readUnsignedByte();
        if (value >= limit) throw new IOException();
        return value;
    }

    // During play only opponents' hand sizes are visible.
    static void writeGame(DataOutputStream out, Game game, int seat) throws IOException {
        out.writeUTF(game.matchId);
        out.writeByte(game.turn);
        out.writeInt(game.round);
        out.writeByte(game.passes);
        out.writeBoolean(game.over);
        for (int i = 0; i < SEATS; i++) {
            out.writeBoolean(game.opened[i]);
            out.writeUTF(game.last[i]);
            List<Integer> cards = game.hands.get(i);
            out.writeByte(cards.size());
            if (i == seat) for (int card : cards) out.writeByte(card);
        }
        out.writeByte(game.table.size());
        for (Game.Group group : game.table) {
            out.writeBoolean(group.run);
            // Keep the original face/card pair for old rooms. Only new rooms allow multiple jokers.
            if (group.jokers.isEmpty()) {
                out.writeByte(-1);
                out.writeByte(-1);
            } else {
                if (group.jokers.size() > 1) {
                    out.writeByte(-2);
                    out.writeByte(group.jokers.size());
                }
                for (int key : group.jokers.keySet()) {
                    out.writeByte(key);
                    out.writeByte(group.jokers.get(key));
                }
            }
            out.writeByte(group.faces.size());
            for (int face : group.faces) out.writeByte(face);
        }
        // Version 1.3 clients stop reading after the table.
        out.writeByte(SEATS);
        for (boolean passed : game.passed) out.writeBoolean(passed);
        if (game.over) {
            for (int i = 0; i < SEATS; i++) {
                out.writeInt(game.bonus[i]);
                if (i != seat) for (int card : game.hands.get(i)) out.writeByte(card);
            }
        }
    }

    static Game readGame(DataInputStream in, State state) throws IOException {
        Game game = new Game(state.names, in.readUTF());
        game.turn = index(in, SEATS);
        game.round = in.readInt();
        game.passes = index(in, SEATS + 1);
        game.over = in.readBoolean();
        for (int i = 0; i < SEATS; i++) {
            game.opened[i] = in.readBoolean();
            game.last[i] = in.readUTF();
            int size = index(in, Game.HAND_SIZE + 1);
            if (i == state.seat) {
                List<Integer> cards = new ArrayList<>();
                for (int j = 0; j < size; j++) cards.add(index(in, Game.MAX_CARD + 1));
                game.hands.add(cards);
            } else game.hands.add(Collections.nCopies(size, -1));
        }
        int groups = index(in, 34);
        for (int i = 0; i < groups; i++) {
            boolean run = in.readBoolean();
            int wild = in.readByte();
            int wildCard = in.readByte();
            Game.Group group = new Game.Group(Collections.emptyList(), run, wild, wildCard);
            if (wild == -2) {
                if (!run || wildCard < 2 || wildCard > 6) throw new IOException();
                for (int j = 0; j < wildCard; j++) {
                    int face = index(in, Game.JOKER + 15);
                    int joker = index(in, Game.MAX_CARD + 1);
                    if (joker < Game.JOKER || group.jokers.put(face, joker) != null) throw new IOException();
                }
            }
            List<Integer> faces = group.faces;
            int count = index(in, run ? 14 : 15);
            if (count < 3) throw new IOException();
            for (int j = 0; j < count; j++) faces.add(index(in, run ? Game.JOKER : Game.MAX_CARD + 1));
            for (int key : group.jokers.keySet())
                if (!faces.contains(key % 54)) throw new IOException();
            game.table.add(group);
        }
        int seats = in.read();
        if (seats == -1) {
            game.legacyServer = true;
            return game;
        }
        if (seats != SEATS) throw new IOException();
        for (int i = 0; i < SEATS; i++) game.passed[i] = in.readBoolean();
        if (game.over) {
            for (int i = 0; i < SEATS; i++) {
                game.bonus[i] = in.readInt();
                if (i == state.seat) continue;
                int size = game.hands.get(i).size();
                List<Integer> cards = new ArrayList<>(size);
                for (int j = 0; j < size; j++) cards.add(index(in, Game.MAX_CARD + 1));
                game.hands.set(i, cards);
            }
        }
        return game;
    }
}
