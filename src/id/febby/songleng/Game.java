package id.febby.songleng;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.Random;
import java.util.Set;

final class Game implements Serializable {
    static final int JOKER = 52;
    // Zero is the A♠ face in a sequence. Both physical A♠ cards are wild.
    static final int WILD_ACE = 53;
    static final String[] NAMES = {"Kamu", "Ayu", "Bima", "Citra", "Dian"};
    static final int PLAYERS = NAMES.length;
    static final int HAND_SIZE = 20;
    static final String[] RANKS = {"A","2","3","4","5","6","7","8","9","10","J","Q","K"};
    static final String SUITS = "♠♥♣♦";

    final String matchId;
    final List<List<Integer>> hands = new ArrayList<>();
    private final String[] names;
    final List<Group> table = new ArrayList<>();
    final boolean[] opened = new boolean[PLAYERS];
    final boolean[] passed = new boolean[PLAYERS];
    final int[] bonus = new int[PLAYERS];
    final String[] last = new String[PLAYERS];
    final List<Integer> reserve = new ArrayList<>();
    int turn, passes, round = 1;
    boolean over;
    boolean legacyServer;
    boolean expandedExtensions = true;

    Game(Random random) {
        this(random, NAMES);
    }

    static String nameError(String[] names, int index) {
        String name = names[index].trim();
        if (name.isEmpty() || name.matches("[\\p{Z}\\p{C}]+")) return "Nama wajib diisi.";
        for (int i = 0; i < index; i++) {
            if (names[i].trim().equalsIgnoreCase(name)) return "Gunakan nama yang berbeda.";
        }
        return null;
    }

    String name(int player) {
        return names[player];
    }

    Game(String[] players, String matchId) {
        this.matchId = matchId;
        if (players.length != PLAYERS) throw new IllegalArgumentException("Diperlukan lima nama.");
        names = players.clone();
        for (int i = 0; i < PLAYERS; i++) {
            String error = nameError(names, i);
            if (error != null) throw new IllegalArgumentException(error);
            names[i] = names[i].trim();
        }
        Arrays.fill(last, "");
    }

    Game(Random random, String[] players) {
        this(random, players, 1);
    }

    Game(Random random, String[] players, int roundNumber) {
        this(players, UUID.randomUUID().toString());
        if (roundNumber < 1) throw new IllegalArgumentException("Ronde dimulai dari 1.");
        List<Integer> deck = new ArrayList<>();
        List<Integer> jokers = new ArrayList<>();
        for (int pack = 0; pack < 2; pack++) {
            for (int card = 1; card < JOKER; card++) deck.add(card);
            Collections.addAll(jokers, JOKER, JOKER, WILD_ACE);
        }
        boolean first = roundNumber == 1;
        if (first) Collections.shuffle(jokers, random);
        else deck.addAll(jokers);
        int perPlayer = first ? HAND_SIZE - 1 : HAND_SIZE;
        // Only the opening deal guarantees a playable run. Never filter later shuffles.
        do {
            Collections.shuffle(deck, random);
            hands.clear();
            for (int p = 0; p < PLAYERS; p++) {
                List<Integer> cards = new ArrayList<>(deck.subList(p * perPlayer, (p + 1) * perPlayer));
                if (first) cards.add(jokers.get(p));
                Collections.sort(cards);
                if (first && newGroups(cards, false).isEmpty()) break;
                hands.add(cards);
            }
        } while (hands.size() < PLAYERS);
        reserve.addAll(deck.subList(PLAYERS * perPlayer, deck.size()));
        if (first) reserve.addAll(jokers.subList(PLAYERS, jokers.size()));
    }

    static boolean hasJoker(List<Integer> cards) {
        return cards.contains(JOKER) || cards.contains(WILD_ACE);
    }

    static String face(int card) {
        if (card == WILD_ACE) return "A♠★";
        return card == JOKER ? "★" : RANKS[card % 13] + SUITS.charAt(card / 13);
    }

    static final class Group implements Serializable {
        final List<Integer> faces;
        final boolean run;
        final int wildFace;
        final int wildCard;

        Group(List<Integer> faces, boolean run, int wildFace) {
            this(faces, run, wildFace, JOKER);
        }

        Group(List<Integer> faces, boolean run, int wildFace, int wildCard) {
            this.faces = new ArrayList<>(faces);
            this.run = run;
            this.wildFace = wildFace;
            this.wildCard = wildFace < 0 ? -1 : wildCard;
        }

        String label() {
            StringBuilder s = new StringBuilder();
            for (int card : faces) {
                if (s.length() > 0) s.append("  ");
                if (card == wildFace) s.append("★");
                s.append(face(card));
            }
            return s.toString();
        }

        boolean accepts(int card) {
            if (card >= JOKER) return false;
            int first = faces.get(0);
            if (!run) return first % 13 == card % 13 && Collections.frequency(faces, card) < 2;
            if (first / 13 != card / 13 || faces.size() == 13 || faces.contains(card)) return false;
            int low = first % 13;
            int next = low + faces.size();
            return card % 13 == low - 1 || (next <= 13 && card % 13 == next % 13);
        }

        void extend(int card) {
            if (run && card == faces.get(0) - 1) faces.add(0, card);
            else faces.add(card);
        }

        String extensionGuide(List<Integer> hand, boolean expanded) {
            List<String> ends = new ArrayList<>();
            boolean full = true;
            for (int c = 1; c < JOKER; c++) {
                if (!accepts(c) || (!expanded && faces.contains(c))) continue;
                full = false;
                if (hand.contains(c)) ends.add(face(c));
            }
            if (full) return "Kelompok penuh. Pilih kelompok lain.";
            if (ends.isEmpty()) return "Tak ada kartu di tanganmu yang bisa menyambung.";
            if (!run) return "Sambung satu kartu bernilai " + RANKS[faces.get(0) % 13] + ".";
            return "Sambung dengan " + ends.get(0) + (ends.size() == 2 ? " atau " + ends.get(1) : "") + ".";
        }
    }

    static final class Move {
        final Group group;
        final List<Group> groups;
        final int target;
        final List<Integer> cards = new ArrayList<>();

        Move(Group group) {
            this(Collections.singletonList(group));
        }

        Move(List<Group> groups) {
            this.groups = groups;
            group = groups.get(0);
            target = -1;
            for (Group part : groups) {
                for (int c : part.faces) cards.add(c == part.wildFace ? part.wildCard : c);
            }
            Collections.sort(cards);
        }

        boolean openingSong() {
            return groups.size() > 1;
        }

        Move(int target, int card) {
            this.target = target;
            group = null;
            groups = Collections.emptyList();
            cards.add(card);
        }

        Move(int target, int first, int second) {
            this(target, Math.min(first, second));
            cards.add(Math.max(first, second));
        }
    }

    private static List<Move> newGroups(List<Integer> hand, boolean sets) {
        List<Move> moves = new ArrayList<>();
        boolean wild = hasJoker(hand);
        for (int suit = 0; suit < 4; suit++) {
            for (int start = 0; start <= 11; start++) {
                List<Integer> run = new ArrayList<>();
                int missing = -1;
                for (int rank = start; rank <= 13 && run.size() < 13; rank++) {
                    int card = suit * 13 + rank % 13;
                    if (!hand.contains(card)) {
                        if (missing != -1 || !wild) break;
                        missing = card;
                    }
                    run.add(card);
                    if (run.size() < 3) continue;
                    if (missing == -1) moves.add(new Move(new Group(run, true, -1)));
                    else addWildRuns(moves, hand, run, missing);
                    if (missing == -1 && wild) {
                        for (int replacement : run)
                            addWildRuns(moves, hand, run, replacement);
                    }
                }
            }
        }
        if (sets) {
            for (int rank = 0; rank < 13; rank++) {
                for (int omit = -1; omit < 4; omit++) {
                    List<Integer> same = new ArrayList<>();
                    for (int suit = 0; suit < 4; suit++) {
                        if (suit == omit) continue;
                        int card = suit * 13 + rank;
                        if (hand.contains(card)) same.add(card);
                    }
                    if (same.size() == (omit == -1 ? 4 : 3))
                        moves.add(new Move(new Group(same, false, -1)));
                }
            }
        }
        return moves;
    }

    private static void addWildRuns(List<Move> moves, List<Integer> hand, List<Integer> run, int replacement) {
        if (hand.contains(JOKER)) moves.add(new Move(new Group(run, true, replacement, JOKER)));
        if (hand.contains(WILD_ACE)) moves.add(new Move(new Group(run, true, replacement, WILD_ACE)));
    }

    // Start with a run. Thereafter some group must cover the first remaining card.
    private static boolean partition(List<Integer> left, List<Move> candidates,
                                     List<Group> groups, Set<List<Integer>> failed) {
        if (left.isEmpty()) return true;
        if (left.size() < 3 || failed.contains(left)) return false;
        for (Move candidate : candidates) {
            if (groups.isEmpty() ? !candidate.group.run : !candidate.cards.contains(left.get(0))) continue;
            if (!left.containsAll(candidate.cards)) continue;
            List<Integer> rest = new ArrayList<>(left);
            for (Integer card : candidate.cards) rest.remove(card);
            groups.add(candidate.group);
            if (partition(rest, candidates, groups, failed)) return true;
            groups.remove(groups.size() - 1);
        }
        failed.add(left);
        return false;
    }

    List<Move> moves() {
        if (over) return Collections.emptyList();
        List<Integer> hand = hands.get(turn);
        boolean firstTurn = !opened[turn] && !passed[turn] && hand.size() == HAND_SIZE;
        List<Move> options = newGroups(hand, opened[turn] || firstTurn);
        if (firstTurn) {
            List<Group> groups = new ArrayList<>();
            boolean song = partition(hand, options, groups, new HashSet<>());
            List<Move> candidates = options;
            options = new ArrayList<>();
            for (Move move : candidates) if (move.group.run) options.add(move);
            if (song) options.add(new Move(groups));
        }
        if (opened[turn]) {
            for (int i = 0; i < table.size(); i++) {
                Group group = table.get(i);
                for (int card : hand) {
                    if (!group.accepts(card) || (!expandedExtensions && group.faces.contains(card))) continue;
                    options.add(new Move(i, card));
                    if (!expandedExtensions || !group.run) continue;
                    Group extended = new Group(group.faces, true, group.wildFace, group.wildCard);
                    extended.extend(card);
                    for (int second : hand) {
                        // Either end can be played first; offer a split pair only once.
                        if (extended.accepts(second) && (card < second || !group.accepts(second)))
                            options.add(new Move(i, card, second));
                    }
                }
            }
        }
        return options;
    }

    static Move hint(List<Move> options) {
        Move best = null;
        for (Move m : options) {
            if (best == null || m.cards.size() > best.cards.size()
                    || (m.cards.size() == best.cards.size() && hasJoker(best.cards)
                    && !hasJoker(m.cards))) best = m;
        }
        return best;
    }

    String guidance(List<Integer> cards, int target, List<Move> options) {
        if (target >= 0) {
            Group group = table.get(target);
            if (cards.size() > 1 && !group.run) return "Sambung satu kartu senilai saja.";
            if (cards.size() > 1 && !expandedExtensions) return "Meja versi lama: sambung satu kartu saja.";
            if (cards.size() > 2) return "Maksimal dua kartu. Turunkan seri baru untuk tiga kartu atau lebih.";
            if (cards.size() == 2) return "Pilih dua kartu satu lambang tanpa celah di ujung seri.";
            return "No. " + (target + 1) + " · " + group.extensionGuide(hands.get(turn), expandedExtensions);
        }
        if (cards.isEmpty()) return opened[turn] ? "Buat kelompok baru atau pilih baris untuk menyambung."
                : "Buka dengan 3+ kartu berurutan satu lambang.";
        if (Collections.frequency(cards, JOKER) + Collections.frequency(cards, WILD_ACE) > 1)
            return "Gunakan satu joker saja per seri.";
        for (int card : cards) {
            if (Collections.frequency(cards, card) > 1) return "Kartu sama persis. Pilih satu " + face(card) + " saja.";
        }
        Move closest = null;
        for (Move move : options) {
            if (move.group == null || move.openingSong() || !move.cards.containsAll(cards)) continue;
            if (closest == null || move.cards.size() < closest.cards.size()
                    || (move.cards.size() == closest.cards.size() && hasJoker(closest.cards)
                    && !hasJoker(move.cards))) closest = move;
        }
        if (closest != null) return "Lengkapi menjadi " + closest.group.label();
        if (cards.size() == 1 && opened[turn])
            return hasJoker(cards) ? "Joker hanya untuk seri baru, bukan sambungan."
                    : "Kartu ini tidak bisa disambung. Pilih kartu lain.";
        boolean oneSuit = true, sameRank = true;
        int first = -1;
        for (int c : cards) {
            if (c >= JOKER) continue;
            if (first == -1) first = c;
            oneSuit &= c / 13 == first / 13;
            sameRank &= c % 13 == first % 13;
        }
        if (!oneSuit && !opened[turn]) return "Pembuka harus berurutan dengan lambang sama.";
        if (!oneSuit && !sameRank) return "Lambang berbeda? Semua nilai harus sama.";
        if (!oneSuit && hasJoker(cards)) return "Joker tidak bisa dipakai untuk kartu senilai.";
        if (cards.size() < 3) return "Perlu 3 kartu. Pilihan ini tak bisa dilengkapi dari tanganmu.";
        return "Urutkan tanpa celah. As hanya di awal atau akhir.";
    }

    // Only use moves from the current turn. A pass is forced when none exist.
    void play(Move move) {
        if (over) return;
        List<Integer> hand = hands.get(turn);
        if (move == null) {
            passed[turn] = true;
            passes++;
            last[turn] = "Lewat";
        } else {
            opened[turn] = true;
            for (Integer card : move.cards) hand.remove(card);
            if (move.target < 0) {
                table.addAll(move.groups);
                last[turn] = "+" + move.cards.size() + " kartu";
            } else {
                Group g = table.get(move.target);
                int card = move.cards.get(0);
                if (move.cards.size() == 2) {
                    // Selections are sorted by face, not by distance from the run.
                    int first = g.accepts(card) ? 0 : 1;
                    g.extend(move.cards.get(first));
                    g.extend(move.cards.get(1 - first));
                    last[turn] = "+2 kartu";
                } else {
                    g.extend(card);
                    last[turn] = "+" + face(card);
                }
            }
        }
        over = hand.isEmpty() || passes == PLAYERS;
        if (move != null && hand.isEmpty()) {
            bonus[turn] = move.openingSong() ? 150 : move.target >= 0 ? 50 : 100;
        }
        if (!over) {
            do {
                turn = (turn + 1) % PLAYERS;
                if (turn == 0) round++;
            } while (passed[turn]);
        }
    }

    private static int cardPoints(int card) {
        if (card == JOKER || card == WILD_ACE) return -50;
        int rank = card % 13 + 1;
        return rank == 1 || rank >= 10 ? -10 : -rank;
    }

    boolean hasPoints(int player) {
        return !hands.get(player).contains(-1) && !(legacyServer && hands.get(player).isEmpty());
    }

    int points(int player) {
        int total = bonus[player];
        for (int card : hands.get(player)) total += cardPoints(card);
        return total;
    }

    String pointDetails(int player) {
        StringBuilder details = new StringBuilder();
        if (bonus[player] != 0) {
            details.append(bonus[player] == 150 ? "SONG awal" : bonus[player] == 50 ? "LENG" : "SONG")
                    .append(" (+").append(bonus[player]).append(')');
        }
        for (int card : hands.get(player)) {
            if (details.length() > 0) details.append(" + ");
            details.append(face(card)).append(" (").append(cardPoints(card)).append(')');
        }
        return details.length() == 0 ? "Tidak ada kartu" : details.toString().replace('-', '−');
    }

    String result() {
        int min = HAND_SIZE + 1, winner = -1;
        for (int i = 0; i < PLAYERS; i++) {
            int size = hands.get(i).size();
            if (size < min) {
                min = size;
                winner = i;
            } else if (size == min) winner = -1;
        }
        return winner < 0 ? "Seri!" : name(winner) + " menang!";
    }
}
