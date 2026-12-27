package id.febby.songleng;

import java.util.*;
import static id.febby.songleng.Game.*;

public class GameTest {
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    private static Game deal(Integer... cards) {
        Game game = new Game(new Random(1));
        game.hands.set(0, new ArrayList<>(Arrays.asList(cards)));
        return game;
    }

    private static void combinations() {
        Game game = deal(4, 17, 30, 43);
        check(game.moves().isEmpty());
        game.opened[0] = true;
        check(game.moves().size() == 5);
        check(hint(game.moves()).cards.size() == 4);
        game.play(hint(game.moves()));
        check(game.over && game.result().equals("Kamu menang!"));
        check(deal(0, 1, 2).moves().size() == 1);
        check(deal(11, 12, 0).moves().size() == 1);
        check(deal(12, 0, 1).moves().isEmpty());
        check(deal(11, 12, 13).moves().isEmpty());
        check(deal(0, 1, 1).moves().isEmpty());
        check(deal(0, 2, JOKER).moves().get(0).group.wildFace == 1);
        Game spare = deal(4, 5, 6, JOKER);
        for (Move move : spare.moves()) {
            if (move.cards.equals(Arrays.asList(4, 6, JOKER))) {
                spare.play(move);
                break;
            }
        }
        check(spare.hands.get(0).equals(Collections.singletonList(5)));
        check(spare.table.get(0).wildFace == 5);
        Set<Integer> placements = new HashSet<>();
        for (Move move : deal(4, 5, JOKER).moves()) placements.add(move.group.wildFace);
        check(placements.equals(new HashSet<>(Arrays.asList(3, 6))));
        check(deal(0, JOKER, JOKER).moves().isEmpty());
        Group g = new Group(Arrays.asList(9,10,11), true, -1);
        check(g.accepts(8) && g.accepts(12) && !g.accepts(13) && !g.accepts(JOKER));
        Group high = new Group(Arrays.asList(11,12,0), true, -1);
        check(!high.accepts(1) && high.accepts(10));
        Group set = new Group(Arrays.asList(0,13,26), false, -1);
        check(set.accepts(39) && !set.accepts(0) && !set.accepts(40));
    }

    private static void scoring() {
        Game game = deal(JOKER, 12, 6);
        check(game.points(0) == -33);
        check(game.pointDetails(0).equals("★ (−50) + K♠ (10) + 7♠ (7)"));
        game.hands.set(1, Arrays.asList(WILD_ACE, 13, 23, 24, 25));
        check(game.points(1) == -10 && game.pointDetails(1).startsWith("A♠★ (−50)"));
        game.hands.set(2, Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 9));
        check(game.points(2) == 64);
        game.hands.set(3, Arrays.asList(39, 39, 26));
        check(game.points(3) == 30);
        game.over = true;
        game.passes = PLAYERS;
        check(game.result().equals("Seri!"));
        game.hands.set(4, Arrays.asList(10, 11));
        check(game.result().equals("Dian menang!"));
        game.hands.get(0).clear();
        check(game.points(0) == 0 && game.pointDetails(0).equals("Tidak ada kartu"));
    }

    private static void feedback() {
        Game game = deal(3, 4, 5, 5, 18, JOKER, JOKER);
        check(game.guidance(Arrays.asList(3, 4), -1, game.moves()).contains("6♠"));
        check(game.guidance(Arrays.asList(5, 5), -1, game.moves()).contains("sama persis"));
        check(game.guidance(Arrays.asList(5, 18), -1, game.moves()).contains("Pembuka"));
        check(game.guidance(Arrays.asList(JOKER, JOKER), -1, game.moves()).contains("satu joker"));
        game.opened[0] = true;
        game.table.add(new Group(Arrays.asList(11, 12, 0), true, -1));
        check(game.guidance(Arrays.asList(3), 0, game.moves()).contains("Tak ada kartu"));
        game.hands.get(0).add(10);
        check(game.guidance(Arrays.asList(3), 0, game.moves()).equals("No. 1 · Sambung dengan J♠."));
        game.table.add(new Group(Arrays.asList(2, 15, 28, 41), false, -1));
        check(game.guidance(Arrays.asList(3), 1, game.moves()).contains("penuh"));
    }

    private static void simulate(Random random) {
        Game game = new Game(random);
        check(game.hands.size() == 5 && game.reserve.size() == 8);
        int[] counts = new int[54];
        for (List<Integer> hand : game.hands) {
            check(hand.size() == 20);
            check(Collections.frequency(hand, JOKER) + Collections.frequency(hand, WILD_ACE) == 1);
            for (int card : hand) counts[card]++;
        }
        check(hasJoker(game.reserve));
        int[] deck = counts.clone();
        for (int card : game.reserve) deck[card]++;
        check(deck[0] == 0 && deck[WILD_ACE] == 2 && deck[JOKER] == 4);
        for (int c = 1; c < JOKER; c++) check(deck[c] == 2);
        int turns = 0;
        while (!game.over) {
            check(game.turn == turns % 5 && game.round == turns / 5 + 1);
            check(++turns <= 505);
            int turn = game.turn;
            List<Move> moves = game.moves();
            if (!game.opened[turn]) check(!moves.isEmpty());
            Move m = random.nextBoolean() || moves.isEmpty() ? hint(moves)
                    : moves.get(random.nextInt(moves.size()));
            if (m != null) {
                check(game.opened[turn] || (m.group != null && m.group.run));
                check(game.hands.get(turn).containsAll(m.cards));
            }
            game.play(m);
            int[] left = counts.clone();
            for (List<Integer> hand : game.hands) for (int card : hand) left[card]--;
            for (Group group : game.table) {
                check(new HashSet<>(group.faces).size() == group.faces.size());
                for (int i = 0; i < group.faces.size(); i++) {
                    int card = group.faces.get(i);
                    left[card == group.wildFace ? group.wildCard : card]--;
                    int first = group.faces.get(0);
                    if (group.run) {
                        check(first / 13 == card / 13);
                        check(first % 13 + i <= 13 && (first + i) % 13 == card % 13);
                    } else check(first % 13 == card % 13);
                }
            }
            check(Arrays.equals(left, new int[54]));
        }
        check(game.passes == 5 || game.hands.get(game.turn).isEmpty());
        check(game.moves().isEmpty());
    }

    public static void main(String[] args) {
        String[] names = {" Eka ", "Ayu", "Bima", "Citra", "Dian"};
        Game named = new Game(new Random(2), names);
        names[0] = "   ";
        check(named.name(0).equals("Eka") && Game.nameError(names, 0) != null);
        names[0] = "AYU";
        check(Game.nameError(names, 1) != null);
        named.hands.get(0).clear();
        check(named.result().equals("Eka menang!"));
        Game ace = deal(14, 16, WILD_ACE);
        ace.play(hint(ace.moves()));
        check(ace.over && ace.table.get(0).wildFace == 15);
        check(!ace.table.get(0).accepts(WILD_ACE));
        Game passes = deal(1, 2);
        for (int i = 0; i < PLAYERS; i++) {
            passes.hands.set(i, new ArrayList<>(i == 4 ? Arrays.asList(1) : Arrays.asList(1, 2)));
            check(!passes.over && passes.moves().isEmpty());
            passes.play(null);
        }
        check(passes.over && passes.result().equals("Dian menang!"));
        combinations();
        scoring();
        feedback();
        Random random = new Random(2027);
        for (int i = 0; i < 1000; i++) simulate(random);
        System.out.println("Aturan dan 1.000 simulasi lulus.");
    }
}
