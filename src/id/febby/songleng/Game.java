package id.febby.songleng;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.Random;
import java.util.Set;

final class Game implements Serializable {
    // Opening a new run drops at most five cards at once. Extending a run
    // already on the table has no five-card cap (BangBoss, 28 Dec 2026).
    // A run is full and locked at exactly thirteen ranks, in one of two
    // forms only: 2..Ace (Ace high) or Ace..K (Ace low). "penuh itu
    // 2 - As , atau As - K" (BangBoss, 28 Dec 2026 13:37 WIB). No second
    // Ace can be added at the other end, so a 14-card run never forms.
    // Spades are the exception (BangBoss, 29 Dec 2026 23:48 WIB):
    // "Deck seri kartu sekop cuma dari 2 - K saja, As Sekop sudah jadi
    // joker" — a spade run runs 2..K only, twelve cards, and that is
    // its full/locked/flipped form. A joker cannot stand for the Ace
    // of Spades in a run, so Q♠K♠★ is not a run and nothing extends
    // above K♠ or below 2♠. Other suits keep A-2-3 and Q-K-A.
    static final int MAX_OPEN_RUN = 5;
    static final int MAX_RUN_LENGTH = 13;
    // Pok (BangBoss, 29 Dec 2026 23:08 WIB): "inti untuk POK itu
    // angkanya harus sama minimal 3 kartu maksimal 5 kartu sekali
    // turun, kalo sudah turun bisa juga diisi sama kartu dengan angka
    // sama maksimal 2 kartu tiap 1 turun, kalo 3 kartu open pok dek
    // terpisah, jadi ada 2 POK dengan angka sama." Suits may repeat
    // (2♠+2♠+2♥ is a legal pok); a pok on the table is filled with
    // 1-2 same-rank cards per turn, with no artificial total cap; and
    // a second pok of the same rank may open separately beside it.
    // Joker in a pok is unlimited (BangBoss, 29 Dec 2026 23:13 WIB):
    // "kalo joker bebas mau turun berapa saja cuma tetap maksimal 1x
    // turun 5 kartu, 2-2-Joker-Joker-Joker boleh, 2-Joker-joker-
    // joker-joker pun boleh". Total stays 3-5 cards; an all-joker
    // pok is legal too. A new run is the same (BangBoss, 29 Dec 2026
    // 23:41 WIB): "5 - joker - joker - 8 , boleh / 5 - joker - joker
    // - joker - 9 , boleh" — jokers unlimited inside a legal sequence,
    // total still at most five at once. But a new run needs at least
    // two plain anchor cards (BangBoss, 29 Dec 2026 23:48 WIB): one
    // plain card plus jokers (5★★) is not a run, it falls to a Pok 5.
    // An all-joker selection is likewise a Pok ★, never a run.
    static final int MAX_OPEN_POK = 5;
    static final int MAX_POK_FILL = 2;
    // Printed jokers (BangBoss, 28 Dec 2026 14:24 WIB): the four
    // physical jokers are two JOKER WARNA (coloured) and two JOKER
    // HITAM (black), each with a real joker picture on its face, not
    // just a star. The variant is part of the physical card identity,
    // so a card never changes colour moving from hand to table; both
    // variants are wild and play identically.
    static final int JOKER = 52;        // JOKER WARNA
    // Zero is the A♠ face in a sequence. Both physical A♠ cards are wild.
    // The wild ace keeps its A♠★ face; it is not a printed joker.
    static final int WILD_ACE = 53;
    static final int JOKER_BLACK = 54;  // JOKER HITAM
    static final int MAX_CARD = JOKER_BLACK;

    static boolean isPrintedJoker(int card) {
        return card == JOKER || card == JOKER_BLACK;
    }

    static boolean isWild(int card) {
        return isPrintedJoker(card) || card == WILD_ACE;
    }
    static final String[] NAMES = {"Kamu", "Ayu", "Bima", "Citra", "Dewi"};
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
            Collections.addAll(jokers, JOKER, JOKER_BLACK, WILD_ACE);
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

    // PvP only (BangBoss, 28 Dec 2026): the next round is opened by the
    // player with the highest points in the previous round (smallest
    // minus / biggest plus). Ties are broken deterministically by
    // scanning seats starting from the previous round's first player,
    // so that player keeps the lead on a tie and otherwise the earliest
    // tied seat after them opens. Round 1 keeps seat 0 (the host).
    static int nextFirstPlayer(int[] previousScores, int previousFirst) {
        int best = previousFirst;
        for (int offset = 1; offset < PLAYERS; offset++) {
            int seat = (previousFirst + offset) % PLAYERS;
            if (previousScores[seat] > previousScores[best]) best = seat;
        }
        return best;
    }

    // First player of the round after the completed scores, replaying
    // the tie-break from round 1 (seat 0). Display clients use this to
    // name who opens next; the room server applies the same rule.
    static int nextFirstPlayer(int[][] completedScores) {
        int first = 0;
        for (int[] row : completedScores) first = nextFirstPlayer(row, first);
        return first;
    }

    static boolean hasJoker(List<Integer> cards) {
        return cards.contains(JOKER) || cards.contains(JOKER_BLACK)
                || cards.contains(WILD_ACE);
    }

    static String face(int card) {
        if (card == WILD_ACE) return "A♠★";
        if (card == JOKER) return "JOKER★";
        if (card == JOKER_BLACK) return "JOKER☆";
        return RANKS[card % 13] + SUITS.charAt(card / 13);
    }

    static final class Group implements Serializable {
        final List<Integer> faces;
        final boolean run;
        final Map<Integer, Integer> jokers = new LinkedHashMap<>();

        Group(List<Integer> faces, boolean run, int wildFace) {
            this(faces, run, wildFace, JOKER);
        }

        Group(List<Integer> faces, boolean run, int wildFace, int wildCard) {
            this.faces = new ArrayList<>(faces);
            this.run = run;
            if (wildFace >= 0) jokers.put(wildFace, wildCard);
        }

        // Joker positions are keyed by represented face. A joker standing
        // for the high Ace (2..Ace) uses face + 54 as its key, distinct
        // from a low Ace (Ace..K).
        static int jokerKey(int face, boolean highAce) {
            return highAce ? face + 54 : face;
        }

        int keyAt(int index) {
            int card = faces.get(index);
            boolean highAce = card % 13 == 0 && index == faces.size() - 1 && index > 0
                    && faces.get(index - 1) % 13 == 12;
            return jokerKey(card, highAce);
        }

        int physical(int face) {
            Integer joker = jokers.get(face);
            return joker == null ? face : joker;
        }

        int physicalAt(int index) {
            Integer joker = jokers.get(keyAt(index));
            return joker == null ? faces.get(index) : joker;
        }

        // Physical card behind each displayed face, so clients can draw
        // the real JOKER WARNA/HITAM picture (and A♠★) on the table
        // while the label keeps the represented value, e.g. ☆8♥.
        List<Integer> physicals() {
            List<Integer> cards = new ArrayList<>();
            for (int i = 0; i < faces.size(); i++) cards.add(physicalAt(i));
            return cards;
        }

        String label() {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < faces.size(); i++) {
                if (s.length() > 0) s.append("  ");
                Integer wild = jokers.get(keyAt(i));
                if (wild != null) s.append(wild == JOKER_BLACK ? "☆" : "★");
                s.append(face(faces.get(i)));
            }
            return s.toString();
        }

        // Full and locked: exactly 2..Ace or Ace..K, thirteen ranks;
        // spades 2..K, twelve ranks (no Ace of Spades in a run). The
        // display flips such a run into one stacked card.
        boolean fullRun() {
            if (!run) return false;
            int first = faces.get(0);
            int last = faces.get(faces.size() - 1);
            if (first / 13 == 0)
                return faces.size() == 12 && first % 13 == 1 && last % 13 == 12;
            if (faces.size() != MAX_RUN_LENGTH) return false;
            return (first % 13 == 1 && last % 13 == 0)
                    || (first % 13 == 0 && last % 13 == 12);
        }

        boolean accepts(int card) {
            return accepts(card, true);
        }

        boolean accepts(int card, boolean expanded) {
            if (fullRun()) return false;
            if (run && faces.size() >= MAX_RUN_LENGTH) return false;
            if (card >= JOKER) return expanded;
            if (!expanded && faces.contains(card)) return false;
            int first = faces.get(0);
            if (!run) {
                // All-joker pok has no rank yet: only jokers may fill it.
                int plain = -1;
                for (int face : faces) if (face < JOKER) { plain = face; break; }
                if (plain < 0) return false;
                return plain % 13 == card % 13 && (expanded || Collections.frequency(faces, card) < 2);
            }
            if (first / 13 != card / 13 || faces.size() >= MAX_RUN_LENGTH) return false;
            // Spade runs stop at K and start at 2: no Ace of Spades,
            // plain or represented, at either end.
            if (first / 13 == 0 && card % 13 == 0) return false;
            int low = first % 13;
            int next = low + faces.size();
            // Every face stays unique in a run: once 2..Ace or Ace..K is
            // complete (13 ranks) the run is full and locked, so the
            // other Ace never joins at the far end.
            if (faces.contains(card)) return false;
            return card % 13 == low - 1 || (next <= 13 && card % 13 == next % 13);
        }

        void runExtensions(List<Move> options, int target, List<Integer> hand) {
            int start = faces.get(0) % 13;
            int suit = faces.get(0) - start;
            // Spades: ranks 2..K only (1..12), twelve cards at most.
            int minRank = suit == 0 ? 1 : 0;
            int maxRank = suit == 0 ? 12 : 13;
            int maxLength = suit == 0 ? 12 : MAX_RUN_LENGTH;
            for (int count = 1; count <= 2 && faces.size() + count <= maxLength; count++) {
                // BangBoss 28 Dec 2026: a sambung goes to ONE end only.
                // Two cards must be a sequence at the same end (all below
                // or all above); one below + one above is not a move.
                for (int below = 0; below <= count; below += count) {
                    int low = start - below, high = low + faces.size() + count - 1;
                    if (low < minRank || high > maxRank) continue;
                    List<Integer> row = new ArrayList<>();
                    List<Integer> added = new ArrayList<>();
                    List<Integer> addedKeys = new ArrayList<>();
                    for (int rank = low; rank <= high; rank++) {
                        int card = suit + rank % 13;
                        row.add(card);
                        if (rank < start || rank >= start + faces.size()) {
                            added.add(card);
                            addedKeys.add(jokerKey(card, rank == 13));
                        }
                    }
                    Group result = new Group(row, true, -1);
                    for (Map.Entry<Integer, Integer> e : jokers.entrySet()) {
                        int key = e.getKey();
                        // A joker standing for the high Ace was keyed by the
                        // plain Ace face; move it to the high-Ace key before
                        // a low Ace can claim the plain key.
                        if (key < 54 && key % 13 == 0 && faces.get(0) % 13 != 0
                                && faces.get(faces.size() - 1) % 13 == 0) key += 54;
                        result.jokers.put(key, e.getValue());
                    }
                    chooseCards(options, target, hand, result, added, addedKeys,
                            new ArrayList<>());
                }
            }
        }

        // Keep the represented faces fixed while choosing physical cards for the new positions.
        private static void chooseCards(List<Move> options, int target, List<Integer> hand,
                                        Group result, List<Integer> added,
                                        List<Integer> addedKeys, List<Integer> played) {
            if (played.size() == added.size()) {
                Group row = new Group(result.faces, true, -1);
                row.jokers.putAll(result.jokers);
                options.add(new Move(target, row, played));
                return;
            }
            int face = added.get(played.size());
            int key = addedKeys.get(played.size());
            for (int card : new int[]{face, JOKER, JOKER_BLACK, WILD_ACE}) {
                if (Collections.frequency(hand, card) <= Collections.frequency(played, card)) continue;
                if (card != face) result.jokers.put(key, card);
                played.add(card);
                chooseCards(options, target, hand, result, added, addedKeys, played);
                played.remove(played.size() - 1);
                result.jokers.remove(key);
            }
        }

        String extensionGuide(List<Integer> hand, boolean expanded) {
            List<String> ends = new ArrayList<>();
            boolean full = true;
            for (int c = 0; c < JOKER; c++) {
                if (!accepts(c, expanded)) continue;
                full = false;
                if (hand.contains(c)) ends.add(face(c));
            }
            if (full) return "Kelompok penuh. Pilih kelompok lain.";
            int plain = -1;
            if (!run) for (int face : faces) if (face < JOKER) { plain = face; break; }
            if (expanded && hasJoker(hand))
                return run ? "Joker bisa mengisi ujung seri."
                        : plain < 0 ? "Isi Pok joker dengan 1–2 joker."
                        : "Isi Pok dengan 1–2 kartu bernilai " + RANKS[plain % 13] + " atau joker.";
            if (ends.isEmpty()) return "Tak ada kartu di tanganmu yang bisa menyambung.";
            if (!run) return plain < 0 ? "Pok joker hanya bisa diisi joker."
                    : expanded
                    ? "Isi Pok dengan 1–2 kartu bernilai " + RANKS[plain % 13] + "."
                    : "Sambung satu kartu bernilai " + RANKS[plain % 13] + ".";
            return "Sambung dengan " + ends.get(0) + (ends.size() == 2 ? " atau " + ends.get(1) : "") + ".";
        }
    }

    static final class Move {
        final Group group;
        final Group extended;
        final List<Group> groups;
        final int target;
        final List<Integer> cards = new ArrayList<>();

        Move(Group group) {
            this(Collections.singletonList(group));
        }

        Move(List<Group> groups) {
            extended = null;
            this.groups = groups;
            group = groups.get(0);
            target = -1;
            for (Group part : groups) {
                for (int i = 0; i < part.faces.size(); i++) cards.add(part.physicalAt(i));
            }
            Collections.sort(cards);
        }

        boolean openingSong() {
            return groups.size() > 1;
        }

        Move(int target, Group extended, List<Integer> played) {
            this.target = target;
            this.extended = extended;
            group = null;
            groups = Collections.emptyList();
            cards.addAll(played);
            Collections.sort(cards);
        }
    }

    private List<Move> newGroups(List<Integer> hand, boolean sets) {
        List<Move> moves = new ArrayList<>();
        if (expandedExtensions) {
            newRuns(hand, moves);
        } else {
            // Legacy protocol: opening run up to thirteen, one joker.
            boolean wild = hasJoker(hand);
            for (int suit = 0; suit < 4; suit++) {
                for (int start = suit == 0 ? 1 : 0; start <= 11; start++) {
                    List<Integer> run = new ArrayList<>();
                    int missing = -1;
                    for (int rank = start; rank <= (suit == 0 ? 12 : 13)
                            && run.size() < MAX_RUN_LENGTH; rank++) {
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
        }
        if (sets) {
            // Pok baru: 3-5 kartu sekali turun, lambang boleh dobel,
            // joker bebas berapa saja (29 Des 23:13 WIB): 2+2+3 joker,
            // 1 kartu + 4 joker, bahkan Pok semua joker sah. Total
            // kelompok tetap maksimal 5. Seri baru sama bebasnya.
            List<Integer> wildCards = new ArrayList<>();
            for (int card : hand) if (card >= JOKER) wildCards.add(card);
            List<List<Integer>> jokerSets = new ArrayList<>();
            pokSubsets(wildCards, 0, new ArrayList<>(), jokerSets, new HashSet<>());
            Set<List<Integer>> seenPok = new HashSet<>();
            for (int rank = 0; rank < 13; rank++) {
                List<Integer> same = new ArrayList<>();
                for (int card : hand) if (card < JOKER && card % 13 == rank) same.add(card);
                List<List<Integer>> subsets = new ArrayList<>();
                pokSubsets(same, 0, new ArrayList<>(), subsets, new HashSet<>());
                for (List<Integer> subset : subsets)
                    for (List<Integer> jokers : jokerSets) {
                        int total = subset.size() + jokers.size();
                        if (total < 3 || total > MAX_OPEN_POK) continue;
                        List<Integer> faces = new ArrayList<>(subset);
                        faces.addAll(jokers);
                        List<Integer> key = new ArrayList<>(faces);
                        Collections.sort(key);
                        if (seenPok.add(key))
                            moves.add(new Move(new Group(faces, false, -1)));
                    }
            }
        }
        return moves;
    }

    // New run (BangBoss, 29 Dec 2026 23:41 WIB): jokers unlimited
    // inside a legal sequence, total 3-5 cards at once — 5★★8 and
    // 5★★★9 are legal, joker values never shift. At least two plain
    // cards must anchor rank and suit (23:48 WIB): one plain card
    // plus jokers (5★★) is not a run, it falls to a Pok 5, and an
    // all-joker selection is a Pok ★. Spade runs span 2..K only, so
    // no joker ever stands for the Ace of Spades. Physical jokers
    // are assigned to positions
    // left to right in sorted order per chosen multiset, mirroring
    // pok generation; which variant stands where is cosmetic.
    private static void newRuns(List<Integer> hand, List<Move> moves) {
        List<Integer> wildCards = new ArrayList<>();
        for (int card : hand) if (card >= JOKER) wildCards.add(card);
        Collections.sort(wildCards);
        List<List<Integer>> jokerSets = new ArrayList<>();
        pokSubsets(wildCards, 0, new ArrayList<>(), jokerSets, new HashSet<>());
        List<List<List<Integer>>> jokersBySize = new ArrayList<>();
        for (int size = 0; size <= MAX_OPEN_RUN; size++) jokersBySize.add(new ArrayList<>());
        for (List<Integer> set : jokerSets) jokersBySize.get(set.size()).add(set);
        for (int suit = 0; suit < 4; suit++) {
            for (int length = 3; length <= MAX_OPEN_RUN; length++) {
                for (int start = suit == 0 ? 1 : 0;
                        start + length - 1 <= (suit == 0 ? 12 : 13); start++) {
                    List<Integer> faces = new ArrayList<>();
                    for (int rank = start; rank < start + length; rank++)
                        faces.add(suit * 13 + rank % 13);
                    // Choose which positions jokers stand in; every
                    // other position needs its plain card in hand.
                    // Face 0 (A♠) is never a plain card — both physical
                    // copies are wild — so it can only be a joker slot.
                    for (int mask = 0; mask < (1 << length); mask++) {
                        int jokerSlots = Integer.bitCount(mask);
                        if (length - jokerSlots < 2 || jokerSlots > wildCards.size()) continue;
                        boolean anchored = true;
                        for (int i = 0; i < length && anchored; i++) {
                            if ((mask & (1 << i)) != 0) continue;
                            int face = faces.get(i);
                            anchored = face != 0 && hand.contains(face);
                        }
                        if (!anchored) continue;
                        for (List<Integer> jokers : jokersBySize.get(jokerSlots)) {
                            Group group = new Group(faces, true, -1);
                            int next = 0;
                            for (int i = 0; i < length; i++) {
                                if ((mask & (1 << i)) == 0) continue;
                                int face = faces.get(i);
                                group.jokers.put(Group.jokerKey(face,
                                        face % 13 == 0 && i == length - 1 && start != 0),
                                        jokers.get(next++));
                            }
                            moves.add(new Move(group));
                        }
                    }
                }
            }
        }
    }

    // Every distinct multiset of 0..5 cards (same-rank plain cards, or
    // jokers). Suits may repeat, so identical faces from the two decks
    // collapse into one subset per multiset, not one per physical choice.
    private static void pokSubsets(List<Integer> same, int index,
                                   List<Integer> current, List<List<Integer>> out,
                                   Set<List<Integer>> seen) {
        if (seen.add(new ArrayList<>(current)))
            out.add(new ArrayList<>(current));
        if (current.size() == MAX_OPEN_POK) return;
        for (int i = index; i < same.size(); i++) {
            current.add(same.get(i));
            pokSubsets(same, i + 1, current, out, seen);
            current.remove(current.size() - 1);
        }
    }

    private static void addWildRuns(List<Move> moves, List<Integer> hand, List<Integer> run, int replacement) {
        int key = Group.jokerKey(replacement,
                replacement % 13 == 0 && run.get(0) != replacement);
        for (int joker : new int[]{JOKER, JOKER_BLACK, WILD_ACE})
            if (hand.contains(joker)) moves.add(new Move(new Group(run, true, key, joker)));
    }

    // Start with a run. Thereafter some group must cover the first remaining card.
    private static boolean partition(List<Integer> left, List<Move> candidates,
                                     List<Group> groups, Set<List<Integer>> failed) {
        if (left.isEmpty()) return true;
        if (left.size() < 3 || failed.contains(left)) return false;
        for (Move candidate : candidates) {
            if (groups.isEmpty() ? !candidate.group.run : !candidate.cards.contains(left.get(0))) continue;
            // Multiplicity matters: a pok may hold the same face twice
            // (two decks), so containsAll is not enough.
            boolean fits = true;
            for (int card : new HashSet<>(candidate.cards))
                fits &= Collections.frequency(left, card)
                        >= Collections.frequency(candidate.cards, card);
            if (!fits) continue;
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
                if (expandedExtensions && group.run) {
                    group.runExtensions(options, i, hand);
                    continue;
                }
                if (!group.run && expandedExtensions) {
                    // Isi Pok: 1-2 kartu angka sama (joker ikut
                    // mewakili angka itu) per satu kali turun. Pok
                    // kedua angka sama tetap bisa dibuka terpisah
                    // lewat newGroups di atas; pemain yang memilih.
                    int plain = -1;
                    for (int face : group.faces) if (face < JOKER) { plain = face; break; }
                    List<Integer> fillers = new ArrayList<>();
                    for (int card : hand)
                        if (card >= JOKER || (plain >= 0 && card % 13 == plain % 13))
                            fillers.add(card);
                    Set<List<Integer>> seen = new HashSet<>();
                    for (int a = 0; a < fillers.size(); a++) {
                        List<Integer> one = Collections.singletonList(fillers.get(a));
                        if (seen.add(one)) addPokFill(options, i, group, one);
                        for (int b = a + 1; b < fillers.size(); b++) {
                            List<Integer> two = Arrays.asList(fillers.get(a), fillers.get(b));
                            if (seen.add(two)) addPokFill(options, i, group, two);
                        }
                    }
                    continue;
                }
                for (int card : hand) {
                    if (!group.accepts(card, expandedExtensions)) continue;
                    List<Integer> row = new ArrayList<>(group.faces);
                    if (group.run && card == row.get(0) - 1) row.add(0, card);
                    else row.add(card);
                    Group extended = new Group(row, group.run, -1);
                    extended.jokers.putAll(group.jokers);
                    options.add(new Move(i, extended, Collections.singletonList(card)));
                }
            }
            // Pok priority (BangBoss, 28 Dec 2026 13:55 WIB): a single
            // card that can join a pok already on the table AND extend a
            // run goes to the pok automatically — the one-card run
            // extension is not offered, so no choice dialog appears.
            // Example: 5♠ alone with a pok 5♠5♥5♣ on the table enters
            // the pok; it may only sambung the run together with its
            // sequence partner (4♠+5♠ below, or 5♠+6♠ above). A lone
            // card with no matching pok may still extend a run. With
            // two poks of the same rank on the table the card keeps
            // both pok destinations and the picker asks which one.
            // Correction 28 Dec 2026 14:06 WIB: a lone JOKER is exempt —
            // "untuk 1 kartu joker, harusnya muncul semua pilihan seri,
            // karna joker bisa masuk kemana saja". Every legal run end
            // (including matikan kartu) and the pok stay on offer and
            // the player picks; auto-pok is ordinary cards only.
            Set<Integer> pokCards = new HashSet<>();
            for (Move move : options) {
                if (move.target >= 0 && !table.get(move.target).run
                        && move.cards.size() == 1
                        && move.cards.get(0) < JOKER) pokCards.add(move.cards.get(0));
            }
            if (!pokCards.isEmpty()) {
                options.removeIf(move -> move.target >= 0 && table.get(move.target).run
                        && move.cards.size() == 1 && pokCards.contains(move.cards.get(0)));
            }
        }
        return options;
    }

    private static void addPokFill(List<Move> options, int target, Group group,
                                   List<Integer> played) {
        List<Integer> row = new ArrayList<>(group.faces);
        row.addAll(played);
        Group extended = new Group(row, false, -1);
        extended.jokers.putAll(group.jokers);
        options.add(new Move(target, extended, played));
    }

    static Move hint(List<Move> options) {
        // Petunjuk must not spend a joker when the minimum seri/Pok is
        // already met without one (BangBoss, 28 Dec 2026 14:15 WIB):
        // A♣2♣3♣ is a legal run, so the hint is those three cards, not
        // A♣2♣3♣★4♣. A joker only enters the suggestion when it is
        // needed to complete the minimum (2 same-rank + joker Pok, or
        // a two-card run + joker). Manual play is unchanged: players
        // may still drop the joker if they choose it themselves. The
        // opening SONG (all 20 cards at once) always wins.
        Move best = null;
        boolean plainMove = false;
        for (Move m : options) {
            if (m.openingSong()) return m;
            if (!hasJoker(m.cards)) plainMove = true;
        }
        for (Move m : options) {
            if (plainMove && hasJoker(m.cards)) continue;
            if (best == null || hintScore(m) > hintScore(best)
                    || (hintScore(m) == hintScore(best)
                    && jokerCount(m.cards) < jokerCount(best.cards))) best = m;
        }
        return best;
    }

    private static int jokerCount(List<Integer> cards) {
        int count = 0;
        for (int card : cards) if (card >= JOKER) count++;
        return count;
    }

    // Excess jokers in a new group earn no hint credit: 2+2+3 joker
    // pok scores like the minimum 2+2+1 joker, and a run padded with
    // jokers past the three-card minimum likewise, so the tie-break
    // keeps the extra jokers in hand. Sambung keeps full credit, so
    // finishing with two jokers still beats spending one.
    private static int hintScore(Move move) {
        int score = move.cards.size();
        if (move.target < 0 && move.group != null) {
            int plain = score - jokerCount(move.cards);
            int needed = Math.max(0, 3 - plain);
            score -= Math.max(0, jokerCount(move.cards) - needed);
        }
        return score;
    }

    // Why a same-rank selection is not a pok (29 Dec 2026 rules):
    // fewer than 3 cards or more than 5 at once. Jokers are
    // unlimited inside a pok and duplicate suits are fine, so
    // neither is ever blamed.
    static String pokGuide(List<Integer> cards) {
        List<Integer> plain = new ArrayList<>();
        for (int card : cards) if (card < JOKER) plain.add(card);
        if (!plain.isEmpty()) {
            int rank = plain.get(0) % 13;
            for (int card : plain) if (card % 13 != rank) return "";
        }
        String rankLabel = plain.isEmpty() ? "" : RANKS[plain.get(0) % 13] + " ";
        if (cards.size() > MAX_OPEN_POK)
            return "Pok " + rankLabel + "maksimal 5 kartu sekali turun. "
                    + "Pilih 3–5 kartu saja, sisanya isi Pok di meja maksimal 2 kartu per giliran.";
        if (cards.size() < 3)
            return "Pok " + rankLabel + "perlu minimal 3 kartu sekali turun. "
                    + "Joker bebas berapa saja, mis. 2 kartu + 1 joker atau 1 kartu + 2 joker.";
        return "";
    }

    String guidance(List<Integer> cards, int target, List<Move> options) {
        if (target >= 0) {
            Group group = table.get(target);
            if (group.fullRun())
                return "Seri penuh (2–As atau As–K; sekop 2–K) sudah terkunci, tidak bisa disambung. Pilih kelompok lain.";
            if (cards.size() > 1 && !expandedExtensions) return "Meja versi lama: sambung satu kartu saja.";
            if (cards.size() > 2 && !group.run)
                return "Isi Pok maksimal 2 kartu sekali turun. Tiga kartu atau lebih bisa dibuka jadi Pok baru terpisah (3–5 kartu).";
            if (cards.size() > 2) return "Sambung maksimal dua kartu sekali giliran. Turunkan seri baru (maksimal 5 kartu) untuk tiga kartu atau lebih.";
            if (cards.size() == 2 && group.run) return "Pilih dua kartu urutan satu lambang di satu ujung seri saja: atas atau bawah, tidak bisa dibagi dua ujung.";
            return "No. " + (target + 1) + " · " + group.extensionGuide(hands.get(turn), expandedExtensions);
        }
        if (expandedExtensions && cards.size() > MAX_OPEN_RUN) {
            String pok = pokGuide(cards);
            return pok.isEmpty()
                    ? "Open kelompok baru maksimal 5 kartu sekali turun, seri maupun Pok. Pilih 3–5 kartu, atau ketuk kelompok di meja untuk menyambung selebihnya."
                    : pok;
        }
        if (cards.isEmpty()) return opened[turn] ? "Buat kelompok baru atau pilih baris untuk menyambung."
                : "Buka dengan 3+ kartu berurutan satu lambang.";
        // Screenshot 28 Dec 2026 14:04 WIB: 7♠ 7♠ 7♣ ★ A♠★ selected,
        // Turunkan dead with only generic guidance. Point at the legal
        // subset inside that selection instead of leaving a dead
        // button unexplained.
        boolean exact = false;
        for (Move move : options) exact |= move.cards.equals(cards);
        Move subset = null;
        for (Move move : options) {
            if (exact) break;
            if (move.openingSong() || move.cards.size() >= cards.size()) continue;
            List<Integer> rest = new ArrayList<>(cards);
            boolean inside = true;
            for (Integer card : move.cards) inside &= rest.remove(card);
            if (!inside) continue;
            if (subset == null || move.cards.size() > subset.cards.size()
                    || (move.cards.size() == subset.cards.size()
                        && subset.target >= 0 && move.target < 0)) subset = move;
        }
        if (subset != null) {
            if (subset.target < 0)
                return (subset.group.run ? "Seri" : "Pok") + " bisa turun: pilih "
                        + subset.group.label() + " saja, lepas kartu lain yang terpilih.";
            StringBuilder played = new StringBuilder();
            for (int card : subset.cards)
                played.append(played.length() == 0 ? "" : " ").append(face(card));
            return "Sambung kelompok " + (subset.target + 1) + " bisa: pilih "
                    + played + " saja, lepas kartu lain yang terpilih.";
        }
        if (!exact && cards.size() >= 3 && jokerCount(cards) == cards.size())
            return "Seri butuh minimal dua kartu biasa sebagai jangkar angka dan lambang. "
                    + "Joker semua hanya bisa jadi Pok ★ setelah kamu buka, atau sambung ke kelompok di meja.";
        // One plain card plus jokers (5★★) is not a run (23:48 WIB):
        // it falls to a Pok of that rank. Name that instead of a
        // generic ready line, whether or not the pok can drop yet.
        if (cards.size() >= 3 && cards.size() - jokerCount(cards) == 1) {
            int plain = -1;
            for (int card : cards) if (card < JOKER) plain = card;
            String anchor = "Seri butuh minimal 2 kartu biasa berjangkar, jadi "
                    + face(plain) + " + joker jatuhnya Pok " + RANKS[plain % 13] + ".";
            return opened[turn] && exact ? anchor + " Siap turun sebagai Pok."
                    : anchor + (opened[turn] ? "" : " Pok bisa dibuka sesudah seri pertamamu turun.");
        }
        // Lone joker (or any selection with several placements): name
        // every legal destination, never just the first (14:06 WIB).
        List<String> placements = new ArrayList<>();
        for (Move move : options) {
            if (!move.cards.equals(cards) || move.openingSong()) continue;
            String label = move.target < 0
                    ? (move.group.run ? "Seri baru " : "Pok baru ") + move.group.label()
                    : "Kelompok " + (move.target + 1) + " · " + move.extended.label();
            if (!placements.contains(label)) placements.add(label);
        }
        if (placements.size() > 1)
            return placements.size() + " pilihan: " + String.join(" · ", placements)
                    + ". Tekan Sambung/Turunkan untuk memilih.";
        Move closest = null;
        for (Move move : options) {
            if (move.group == null || move.openingSong()) continue;
            boolean inside = true;
            for (int card : new HashSet<>(cards))
                inside &= Collections.frequency(move.cards, card)
                        >= Collections.frequency(cards, card);
            if (!inside) continue;
            if (closest == null || move.cards.size() < closest.cards.size()
                    || (move.cards.size() == closest.cards.size() && hasJoker(closest.cards)
                    && !hasJoker(move.cards))) closest = move;
        }
        if (closest != null) return "Lengkapi menjadi " + closest.group.label();
        // Pok only opens after the first run, so before that the
        // opening guidance below wins over pok advice.
        String pok = opened[turn] ? pokGuide(cards) : "";
        if (!pok.isEmpty()) return pok;
        if (cards.size() == 1 && opened[turn])
            return hasJoker(cards) ? "Tidak ada posisi joker yang sesuai."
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
        if (!oneSuit && !sameRank) return "Angka campur tidak bisa jadi Pok. Pok itu 3–5 kartu angka sama sekali turun, lambang boleh dobel.";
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
                table.set(move.target, move.extended);
                last[turn] = move.cards.size() == 2 ? "+2 kartu" : "+" + face(move.cards.get(0));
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

    // Leftover points (BangBoss, 28 Dec 2026): printed jokers and the
    // wild Ace of Spades -50, a plain Ace -15, J/Q/K -10, pip cards face.
    private static int cardPoints(int card) {
        if (isWild(card)) return -50;
        int rank = card % 13 + 1;
        return rank == 1 ? -15 : rank >= 10 ? -10 : -rank;
    }

    boolean hasPoints(int player) {
        return !hands.get(player).contains(-1) && !(legacyServer && hands.get(player).isEmpty());
    }

    // Mati di awal (BangBoss, 31 Dec 2026 00:17 WIB): a player who
    // never dropped a card all round (opened stays false; any play,
    // including sambung/isi Pok, sets it) is charged at most -100
    // for the leftover cards. Players who dropped even once pay the
    // full leftover. Winner/LENG/SONG bonuses are unchanged.
    static final int DEAD_START_CAP = -100;

    private int rawPoints(int player) {
        int total = bonus[player];
        for (int card : hands.get(player)) total += cardPoints(card);
        return total;
    }

    boolean deadStartCapped(int player) {
        return !opened[player] && rawPoints(player) < DEAD_START_CAP;
    }

    int points(int player) {
        return deadStartCapped(player) ? DEAD_START_CAP : rawPoints(player);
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
        if (deadStartCapped(player))
            details.append(" · Sisa kartu ").append(rawPoints(player))
                    .append(", mati di awal dibatasi ").append(DEAD_START_CAP);
        return details.length() == 0 ? "Tidak ada kartu" : details.toString().replace('-', '−');
    }

    // Round winner is the highest points of the round (BangBoss,
    // 1 Jan 2027: "Pemenang ronde harus poin tertinggi"), after
    // LENG/SONG bonuses and the dead-start -100 cap in points().
    // Fewest leftover cards no longer decides it: on his screenshot
    // Febby had the fewest cards but -27 against Dewi's -25, so
    // Dewi wins the round. A shared highest score is a draw.
    String result() {
        int best = Integer.MIN_VALUE, winner = -1;
        for (int i = 0; i < PLAYERS; i++) {
            int score = points(i);
            if (score > best) {
                best = score;
                winner = i;
            } else if (score == best) winner = -1;
        }
        return winner < 0 ? "Seri!" : name(winner) + " menang!";
    }
}
