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
        check(game.points(0) == 100 && game.pointDetails(0).equals("SONG (+100)"));
        check(deal(13, 14, 15).moves().size() == 1);
        check(deal(24, 25, 13).moves().size() == 1);
        check(deal(12, 0, 1).moves().isEmpty());
        check(deal(11, 12, 13).moves().isEmpty());
        check(deal(0, 1, 1).moves().isEmpty());
        check(deal(13, 15, JOKER).moves().stream().anyMatch(m -> m.group.physical(14) == JOKER));
        Game spare = deal(4, 5, 6, JOKER);
        for (Move move : spare.moves()) {
            if (move.cards.equals(Arrays.asList(4, 6, JOKER))) {
                spare.play(move);
                break;
            }
        }
        check(spare.hands.get(0).equals(Collections.singletonList(5)));
        check(spare.table.get(0).physical(5) == JOKER);
        Set<Integer> placements = new HashSet<>();
        for (Move move : deal(4, 5, JOKER).moves()) placements.addAll(move.group.jokers.keySet());
        check(placements.equals(new HashSet<>(Arrays.asList(3, 6))));
        check(deal(0, JOKER, JOKER).moves().isEmpty());
        Group g = new Group(Arrays.asList(9,10,11), true, -1);
        check(g.accepts(8) && g.accepts(12) && !g.accepts(13) && g.accepts(JOKER));
        Group high = new Group(Arrays.asList(24,25,13), true, -1);
        check(!high.accepts(14) && high.accepts(23));
        // Sekop berhenti di K: J♠Q♠K♠ tidak menerima As/joker di atas,
        // joker hanya bisa di bawah sebagai 10♠ (detail keputusan2348).
        Group spadeTop = new Group(Arrays.asList(10,11,12), true, -1);
        check(!spadeTop.accepts(0) && spadeTop.accepts(9));
        Group set = new Group(Arrays.asList(1,14,27), false, -1);
        check(set.accepts(40) && set.accepts(1) && !set.accepts(41));
    }

    private static Game onTable(boolean run, List<Integer> faces, Integer... cards) {
        Game game = deal(cards);
        game.opened[0] = true;
        game.table.add(new Group(faces, run, -1));
        return game;
    }

    private static void extensions() {
        List<Integer> middle = Arrays.asList(4, 5, 6);
        for (Game game : Arrays.asList(onTable(true, middle, 2, 3),
                onTable(true, middle, 7, 8),
                onTable(true, Arrays.asList(22, 23, 24), 13, 25))) {
            Move best = hint(game.moves());
            check(best.target == 0 && best.cards.size() == 2);
            check(game.table.get(0).faces.size() == 3);
            game.play(best);
            List<Integer> row = game.table.get(0).faces;
            check(game.over && game.points(0) == 50 && row.size() == 5);
            for (int i = 1; i < row.size(); i++)
                check(row.get(i) % 13 == (row.get(i - 1) + 1) % 13);
        }
        for (Game invalid : Arrays.asList(onTable(true, middle, 7, 9),
                onTable(true, middle, 3, 7),
                onTable(true, middle, 7, 7), onTable(true, middle, 7, 21),
                onTable(true, Arrays.asList(23, 24, 25), 13, 14)))
            for (Move m : invalid.moves()) check(m.target < 0 || m.cards.size() == 1);

        // Sambung has no five-card cap: a five-card run keeps growing.
        Game full = onTable(true, Arrays.asList(3, 4, 5, 6, 7), 2, 8, JOKER);
        check(full.table.get(0).accepts(JOKER));
        check(full.moves().stream().anyMatch(m -> m.target == 0 && m.extended.faces.size() == 6));
        check(full.moves().stream().anyMatch(m -> m.target == 0 && m.extended.faces.size() == 7));
        full.expandedExtensions = false;
        check(full.moves().size() == 2);
        Game four = onTable(true, Arrays.asList(3, 4, 5, 6), 7, 8);
        check(hint(four.moves()).cards.size() == 2
                && hint(four.moves()).extended.faces.size() == 6);
        for (Move m : deal(1, 2, 3, 4, 5, 6).moves()) check(m.cards.size() <= 5);
        for (int joker : new int[]{JOKER, WILD_ACE}) {
            Game either = onTable(true, middle, joker);
            List<Move> moves = either.moves();
            check(moves.size() == 2);
            check(moves.get(0).extended.physical(7) == joker && moves.get(1).extended.physical(3) == joker);
            Game kings = onTable(false, Arrays.asList(12, 25, 38), joker);
            kings.play(hint(kings.moves()));
            check(kings.points(0) == 50 && kings.table.get(0).faces.get(3) == joker);
            Game pair = onTable(true, middle, 8, joker);
            pair.play(hint(pair.moves()));
            check(pair.over && pair.table.get(0).physical(7) == joker);
        }
        Game wild = onTable(true, middle, JOKER, JOKER);
        wild.table.get(0).jokers.put(5, WILD_ACE);
        wild.play(hint(wild.moves()));
        check(wild.over && wild.table.get(0).jokers.size() == 3);
        Game three = onTable(true, middle, 7, 8, 9);
        for (Move m : three.moves()) check(m.target < 0 || m.cards.size() <= 2);
        three.play(hint(three.moves()));
        check(three.table.size() == 2 && three.points(0) == 100);

        // Screenshot 28 Dec 2026: A♥2♥3♥ on the table, 4♥ + A♠★ selected.
        Game shot = onTable(true, Arrays.asList(13, 14, 15), 16, WILD_ACE, 40);
        Move joined = null;
        for (Move m : shot.moves())
            if (m.target == 0 && m.cards.equals(Arrays.asList(16, WILD_ACE))) joined = m;
        check(joined != null && joined.extended.faces.equals(Arrays.asList(13, 14, 15, 16, 17))
                && joined.extended.physical(17) == WILD_ACE);
        shot.play(joined);
        check(shot.table.get(0).faces.size() == 5 && shot.hands.get(0).equals(Collections.singletonList(40)));
        Game one = onTable(true, Arrays.asList(13, 14, 15), 16, 40);
        check(one.moves().stream().anyMatch(m -> m.target == 0 && m.cards.equals(Collections.singletonList(16))));
        Game two = onTable(true, Arrays.asList(13, 14, 15), 16, 17, 40);
        check(two.moves().stream().anyMatch(m -> m.target == 0 && m.cards.equals(Arrays.asList(16, 17))));

        // Isi Pok maks 2 kartu sekali turun (29 Des 23:08 WIB): Pok 7
        // empat kartu + tangan 7♠7♥ -> isi 1 atau 2 kartu, tanpa batas
        // total Pok.
        Game set = onTable(false, Arrays.asList(6, 19, 32, 45), 6, 19);
        check(set.moves().size() == 3);
        set.play(hint(set.moves()));
        check(set.over && set.hands.get(0).isEmpty() && set.points(0) == 50);
        check(set.table.get(0).faces.size() == 6
                && set.table.get(0).accepts(6) && set.table.get(0).accepts(19));

        Game old = onTable(true, middle, 3, 7, 10);
        old.table.add(new Group(Arrays.asList(10, 23, 36), false, -1));
        old.expandedExtensions = false;
        check(old.moves().size() == 2 && hint(old.moves()).cards.size() == 1);
        old.opened[0] = false;
        old.expandedExtensions = true;
        check(old.moves().isEmpty());
    }

    // Feedback 28 Dec 2026: pok triple was rejected next to a long run, and
    // sambung sometimes failed. Engine rules (corrected same day): pok 3-4
    // same rank as a new group; opening a new run drops at most 5 cards at
    // once, but sambung has no five-card cap and a run keeps growing.
    private static void pokDanSambung() {
        // Screenshot: full run 6-7-8-9-10 spades on the table, pok 7-7-7 in hand.
        Game pok = onTable(true, Arrays.asList(5, 6, 7, 8, 9), 6, 19, 45, 40);
        Move triple = null;
        for (Move m : pok.moves())
            if (m.target < 0 && m.cards.equals(Arrays.asList(6, 19, 45))) triple = m;
        check(triple != null && !triple.group.run);
        pok.play(triple);
        check(pok.table.size() == 2 && pok.table.get(1).faces.size() == 3);
        // Pok empat kartu sama angka juga kelompok baru yang sah.
        Game pok4 = deal(6, 19, 32, 45, 40);
        pok4.opened[0] = true;
        check(pok4.moves().stream().anyMatch(m -> m.target < 0
                && m.cards.equals(Arrays.asList(6, 19, 32, 45))));
        // Sambung sah: seri 3 kartu + 1 atau 2 kartu.
        Game one = onTable(true, Arrays.asList(3, 4, 5), 6, 40);
        check(one.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.equals(Collections.singletonList(6))));
        Game two = onTable(true, Arrays.asList(3, 4, 5), 6, 7, 40);
        Move joined = null;
        for (Move m : two.moves())
            if (m.target == 0 && m.cards.equals(Arrays.asList(6, 7))) joined = m;
        check(joined != null && joined.extended.faces.size() == 5);
        two.play(joined);
        check(two.table.get(0).faces.size() == 5);
        // Sambung melewati lima sah: seri 4 -> 6, seri 5 -> 6 -> 7.
        Game four = onTable(true, Arrays.asList(3, 4, 5, 6), 7, 8, 40);
        check(four.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.equals(Arrays.asList(7, 8)) && m.extended.faces.size() == 6));
        Game five = onTable(true, Arrays.asList(5, 6, 7, 8, 9), 4, 10, 40);
        Move toSix = null;
        for (Move m : five.moves())
            if (m.target == 0 && m.cards.equals(Collections.singletonList(10))) toSix = m;
        check(toSix != null && toSix.extended.faces.size() == 6);
        five.play(toSix);
        check(five.table.get(0).faces.size() == 6);
        Game six = onTable(true, Arrays.asList(4, 5, 6, 7, 8, 9), 10, 40);
        check(six.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.equals(Collections.singletonList(10))
                && m.extended.faces.size() == 7));
        check(!five.guidance(Collections.singletonList(10), 0, five.moves())
                .contains("maksimal lima"));
        // Open seri baru: 5 kartu sekali turun sah, 6 kartu ditolak.
        Game open5 = deal(1, 2, 3, 4, 5, 40);
        open5.opened[0] = true;
        check(open5.moves().stream().anyMatch(m -> m.target < 0 && m.group.run
                && m.cards.equals(Arrays.asList(1, 2, 3, 4, 5))));
        Game open6 = deal(1, 2, 3, 4, 5, 6, 40);
        open6.opened[0] = true;
        for (Move m : open6.moves())
            check(m.target >= 0 || !m.group.run || m.group.faces.size() <= MAX_OPEN_RUN);
        check(open6.guidance(Arrays.asList(1, 2, 3, 4, 5, 6), -1, open6.moves())
                .contains("Open kelompok baru maksimal 5 kartu"));
        // Seri penuh = 2..As atau As..K, 13 kartu, terkunci (detail di
        // seriPenuh()). Dari 2♥..K♥ satu As melengkapinya jadi 13; tidak
        // ada kartu ke-14 dan As kedua tidak bisa masuk di ujung lain.
        // Sekop beda: 2♠..K♠ 12 kartu sudah penuh (keputusan2348).
        Game hampirPenuh = onTable(true,
                Arrays.asList(14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25), 13, 13, 40);
        Set<List<Integer>> lengkap = new HashSet<>();
        for (Move m : hampirPenuh.moves()) {
            check(m.target < 0 || m.extended.faces.size() <= MAX_RUN_LENGTH);
            if (m.target == 0) {
                check(m.cards.size() == 1 && m.extended.faces.size() == 13
                        && m.extended.fullRun());
                lengkap.add(m.extended.faces);
            }
        }
        check(lengkap.equals(new HashSet<>(Arrays.asList(
                Arrays.asList(13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25),
                Arrays.asList(14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 13)))));
        // Aturan Song (BangBoss 28 Des 2026): seri dipasang kecil ke besar.
        // Setiap seri baru dan hasil sambung harus tetap berurutan naik;
        // sambung hanya memperpanjang urutan itu, tanpa batas lima.
        Game naik = deal(7, 5, 6, 40);
        naik.opened[0] = true;
        Move seri = null;
        for (Move m : naik.moves())
            if (m.target < 0 && m.cards.equals(Arrays.asList(5, 6, 7))) seri = m;
        check(seri != null && seri.group.faces.equals(Arrays.asList(5, 6, 7)));
        Game sambung = onTable(true, Arrays.asList(5, 6, 7), 4, 8, 40);
        for (Move m : sambung.moves()) {
            if (m.target < 0) continue;
            List<Integer> faces = m.extended.faces;
            check(faces.size() <= MAX_RUN_LENGTH);
            for (int i = 1; i < faces.size(); i++)
                check(faces.get(i) == faces.get(i - 1) + 1);
        }
        // Urutan terbalik besar ke kecil bukan seri yang ditawarkan.
        Game terbalik = deal(12, 11, 10, 40);
        terbalik.opened[0] = true;
        for (Move m : terbalik.moves())
            if (m.target < 0 && m.group.run)
                check(m.group.faces.equals(Arrays.asList(10, 11, 12)));
    }

    private static Game onTableJoker(List<Integer> faces, int jokerFace, int jokerCard,
                                     Integer... cards) {
        Game game = deal(cards);
        game.opened[0] = true;
        game.table.add(new Group(faces, true, jokerFace, jokerCard));
        return game;
    }

    private static Move extension(Game game, List<Integer> cards) {
        for (Move m : game.moves())
            if (m.target == 0 && m.cards.equals(cards)) return m;
        return null;
    }

    // BangBoss 28 Des 2026 13:20 WIB: "dua2nya boleh atas dan bawah,
    // maksimal 2 kartu yg turun. begitu juga kalo ada JOKER, sambungan nya
    // tetap nilai kartu setelahnya", dikoreksi 13:33 WIB: "pilihannya
    // cuma 1, kartu atas atau kartu bawah, tidak bisa dua2nya, kecuali
    // 2 kartunya urutan". Jadi satu sambung hanya di satu ujung; dua
    // kartu harus urutan berurutan di ujung yang sama.
    // Kartu sekop: 4=5♠, 5=6♠, 6=7♠, dst.
    private static void sambungDuaUjungDanJoker() {
        // (a) Sambung 1 kartu boleh ujung bawah atau ujung atas, tetapi
        // 4♠+8♠ dibagi ke kedua ujung sekaligus tidak ditawarkan.
        Game dua = onTable(true, Arrays.asList(4, 5, 6), 3, 7, 40);
        check(extension(dua, Collections.singletonList(3)) != null);
        check(extension(dua, Collections.singletonList(7)) != null);
        check(extension(dua, Arrays.asList(3, 7)) == null);
        check(dua.guidance(Arrays.asList(3, 7), 0, dua.moves())
                .contains("satu ujung seri saja"));
        // Screenshot BangBoss: seri 3♦..Q♦ (41..50), tangan 2♦=40 dan
        // K♦=51. Pilihan cuma 2♦ saja atau K♦ saja, bukan dua-duanya.
        Game shot = onTable(true,
                Arrays.asList(41, 42, 43, 44, 45, 46, 47, 48, 49, 50), 40, 51, 26);
        check(extension(shot, Arrays.asList(40, 51)) == null);
        check(extension(shot, Collections.singletonList(40)) != null);
        check(extension(shot, Collections.singletonList(51)) != null);
        // Dua kartu urutan di ujung yang sama tetap sah, termasuk bila
        // salah satunya joker: 8♠+JOKER(9♠) dan JOKER(8♠)+9♠ di atas
        // 5♠-6♠-7♠; yang dilarang hanya membagi ke dua ujung.
        for (int joker : new int[]{JOKER, WILD_ACE}) {
            Game jokerAtas = onTable(true, Arrays.asList(4, 5, 6), 7, joker, 40);
            Move urutAtas = extension(jokerAtas, Arrays.asList(7, joker));
            check(urutAtas != null
                    && urutAtas.extended.faces.equals(Arrays.asList(4, 5, 6, 7, 8))
                    && urutAtas.extended.physical(8) == joker);
            Game jokerDulu = onTable(true, Arrays.asList(4, 5, 6), 8, joker, 40);
            Move urutDulu = extension(jokerDulu, Arrays.asList(8, joker));
            check(urutDulu != null
                    && urutDulu.extended.faces.equals(Arrays.asList(4, 5, 6, 7, 8))
                    && urutDulu.extended.physical(7) == joker
                    && urutDulu.extended.physical(8) == 8);
            Game jokerBawah = onTable(true, Arrays.asList(4, 5, 6), 3, joker, 40);
            check(jokerBawah.moves().stream().noneMatch(m -> m.target == 0
                    && m.cards.equals(Arrays.asList(3, joker))
                    && m.extended.faces.equals(Arrays.asList(3, 4, 5, 6, 7))));
        }
        Game bawah2 = onTable(true, Arrays.asList(4, 5, 6), 2, 3, 40);
        check(extension(bawah2, Arrays.asList(2, 3)).extended.faces
                .equals(Arrays.asList(2, 3, 4, 5, 6)));
        Game atas2 = onTable(true, Arrays.asList(4, 5, 6), 7, 8, 40);
        check(extension(atas2, Arrays.asList(7, 8)).extended.faces
                .equals(Arrays.asList(4, 5, 6, 7, 8)));

        // (b) Sekali sambung maksimal 2 kartu: 3 kartu berurutan di ujung
        // atas, ujung bawah, maupun campuran kedua ujung tidak ditawarkan.
        for (Game tiga : Arrays.asList(
                onTable(true, Arrays.asList(4, 5, 6), 7, 8, 9, 40),
                onTable(true, Arrays.asList(4, 5, 6), 1, 2, 3, 40),
                onTable(true, Arrays.asList(4, 5, 6), 3, 7, 8, 40))) {
            for (Move m : tiga.moves()) check(m.target < 0 || m.cards.size() <= 2);
        }
        Game tigaAtas = onTable(true, Arrays.asList(4, 5, 6), 7, 8, 9, 40);
        check(extension(tigaAtas, Arrays.asList(7, 8, 9)) == null);
        check(tigaAtas.guidance(Arrays.asList(7, 8, 9), 0, tigaAtas.moves())
                .contains("maksimal dua kartu"));

        for (int joker : new int[]{JOKER, WILD_ACE}) {
            // (c) Joker di ujung atas: 5♠-6♠-★(7♠). Sambungan berikutnya
            // tetap 8♠ (bukan 9♠), posisi joker tidak bergeser walau
            // disambung 2 kartu ke atas atau 1 kartu ke bawah.
            Game atas = onTableJoker(Arrays.asList(4, 5, 6), 6, joker, 3, 7, 8, 40);
            check(atas.table.get(0).accepts(7) && !atas.table.get(0).accepts(8)
                    && atas.table.get(0).accepts(3));
            check(extension(atas, Collections.singletonList(8)) == null);
            Move ke8 = extension(atas, Collections.singletonList(7));
            check(ke8 != null && ke8.extended.faces.equals(Arrays.asList(4, 5, 6, 7))
                    && ke8.extended.physical(6) == joker && ke8.extended.physical(7) == 7);
            Move ke9 = extension(atas, Arrays.asList(7, 8));
            check(ke9 != null && ke9.extended.faces.equals(Arrays.asList(4, 5, 6, 7, 8))
                    && ke9.extended.physical(6) == joker);
            Move keBawah = extension(atas, Collections.singletonList(3));
            check(keBawah != null && keBawah.extended.faces.equals(Arrays.asList(3, 4, 5, 6))
                    && keBawah.extended.physical(6) == joker);
            // Sesudah 8♠ turun, giliran berikutnya sambungannya 9♠.
            atas.play(ke8);
            atas.turn = 0;
            atas.hands.set(0, new ArrayList<>(Arrays.asList(8, 40)));
            Move lanjut = extension(atas, Collections.singletonList(8));
            check(lanjut != null && lanjut.extended.faces.equals(Arrays.asList(4, 5, 6, 7, 8))
                    && lanjut.extended.physical(6) == joker);

            // (c) Joker di ujung bawah: ★(5♠)-6♠-7♠. Sambungan bawah
            // berikutnya tetap 4♠ (bukan 3♠), joker tetap mewakili 5♠.
            Game bawah = onTableJoker(Arrays.asList(4, 5, 6), 4, joker, 2, 3, 7, 40);
            check(bawah.table.get(0).accepts(3) && !bawah.table.get(0).accepts(2)
                    && bawah.table.get(0).accepts(7) && !bawah.table.get(0).accepts(8));
            check(extension(bawah, Collections.singletonList(2)) == null);
            Move ke4 = extension(bawah, Collections.singletonList(3));
            check(ke4 != null && ke4.extended.faces.equals(Arrays.asList(3, 4, 5, 6))
                    && ke4.extended.physical(4) == joker && ke4.extended.physical(3) == 3);
            Move ke3 = extension(bawah, Arrays.asList(2, 3));
            check(ke3 != null && ke3.extended.faces.equals(Arrays.asList(2, 3, 4, 5, 6))
                    && ke3.extended.physical(4) == joker);
            Move keAtas = extension(bawah, Collections.singletonList(7));
            check(keAtas != null && keAtas.extended.faces.equals(Arrays.asList(4, 5, 6, 7))
                    && keAtas.extended.physical(4) == joker);
            // Sesudah 4♠ turun, sambungan bawah berikutnya 3♠.
            bawah.play(ke4);
            bawah.turn = 0;
            bawah.hands.set(0, new ArrayList<>(Arrays.asList(2, 40)));
            Move lanjutBawah = extension(bawah, Collections.singletonList(2));
            check(lanjutBawah != null
                    && lanjutBawah.extended.faces.equals(Arrays.asList(2, 3, 4, 5, 6))
                    && lanjutBawah.extended.physical(4) == joker);

            // (c) Joker di tengah: 5♠-★(6♠)-7♠ tetap di tengah; sambung
            // 1 kartu di salah satu ujung boleh, tetapi 4♠+8♠ dibagi ke
            // kedua ujung sekaligus tidak ditawarkan.
            Game tengah = onTableJoker(Arrays.asList(4, 5, 6), 5, joker, 3, 7, 40);
            check(tengah.table.get(0).accepts(3) && tengah.table.get(0).accepts(7)
                    && !tengah.table.get(0).accepts(2) && !tengah.table.get(0).accepts(8));
            check(extension(tengah, Arrays.asList(3, 7)) == null);
            Move satuUjung = extension(tengah, Collections.singletonList(7));
            check(satuUjung != null
                    && satuUjung.extended.faces.equals(Arrays.asList(4, 5, 6, 7))
                    && satuUjung.extended.physical(5) == joker);
        }
    }

    // BangBoss 28 Des 2026 14:24 WIB: "khusus untuk Joker asli, selain
    // bintang kartu nya harus beneran gambar JOKER, 2 JOKER WARNA,
    // 2 JOKER HITAM". Varian adalah identitas fisik kartu: tidak berubah
    // warna dari tangan ke meja, aturan mainnya sama-sama wild, dan
    // A♠★ tetap As sekop berbintang, bukan gambar joker.
    private static void jokerWarnaHitam() {
        check(face(JOKER).equals("JOKER★") && face(JOKER_BLACK).equals("JOKER☆")
                && face(WILD_ACE).equals("A♠★")
                && isPrintedJoker(JOKER) && isPrintedJoker(JOKER_BLACK)
                && !isPrintedJoker(WILD_ACE));
        // Deck 108: tepat 2 warna + 2 hitam + 2 As sekop wild.
        for (int round = 1; round <= 3; round++) {
            Game game = new Game(new Random(40 + round), NAMES, round);
            int[] counts = new int[MAX_CARD + 1];
            int total = 0;
            for (List<Integer> hand : game.hands)
                for (int card : hand) { counts[card]++; total++; }
            for (int card : game.reserve) { counts[card]++; total++; }
            check(total == 108 && counts[JOKER] == 2 && counts[JOKER_BLACK] == 2
                    && counts[WILD_ACE] == 2);
        }
        // Kedua varian sama-sama wild: seri, pok, dan sambung meja,
        // fisiknya tetap varian yang sama di label dan physicals.
        for (int joker : new int[]{JOKER, JOKER_BLACK}) {
            Game seri = deal(1, 2, joker, 40);
            check(seri.moves().stream().anyMatch(m -> m.target < 0 && m.group.run
                    && m.cards.contains(joker)
                    && m.group.physicals().contains(joker)
                    && m.group.label().contains(joker == JOKER_BLACK ? "☆" : "★")));
            Game pok = deal(6, 19, joker, 40);
            pok.opened[0] = true;
            check(pok.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                    && m.cards.equals(Arrays.asList(6, 19, joker))
                    && m.group.label().contains(face(joker))));
            Game meja = deal(joker, 40);
            meja.opened[0] = true;
            meja.table.add(new Group(Arrays.asList(4, 5, 6), true, -1));
            check(meja.moves().stream().anyMatch(m -> m.target == 0
                    && m.cards.equals(Collections.singletonList(joker))
                    && m.extended.physicals().contains(joker)));
            check(meja.points(0) == -52);
        }
        // Seri baru joker bebas juga (29 Des 23:41 WIB): dua varian
        // joker bisa satu seri, fisiknya tetap masing-masing.
        check(deal(1, 2, JOKER, JOKER_BLACK).moves().stream()
                .anyMatch(m -> m.target < 0 && m.group.run
                        && m.cards.contains(JOKER) && m.cards.contains(JOKER_BLACK)
                        && m.group.physicals().contains(JOKER)
                        && m.group.physicals().contains(JOKER_BLACK)));
    }

    // BangBoss 28 Des 2026 13:21 WIB: "Kartu AS, selain AS Sekop adalah
    // As normal, khusus As Sekop = JOKER". A♥=13, A♣=26, A♦=39 normal;
    // A♠ fisik hanya ada sebagai WILD_ACE=53 (face 0 hanya nilai wakil).
    private static void asSekopJoker() {
        check(face(13).equals("A♥") && face(26).equals("A♣") && face(39).equals("A♦")
                && face(WILD_ACE).equals("A♠★"));
        // Jumlah deck saat ini (108): A♠ biasa 0, A♠★ wild 2, joker cetak
        // 2 JOKER WARNA + 2 JOKER HITAM, As suit lain masing-masing 2.
        Game deckGame = new Game(new Random(7));
        int[] counts = new int[MAX_CARD + 1];
        for (List<Integer> hand : deckGame.hands) for (int card : hand) counts[card]++;
        for (int card : deckGame.reserve) counts[card]++;
        check(counts[0] == 0 && counts[WILD_ACE] == 2 && counts[JOKER] == 2
                && counts[JOKER_BLACK] == 2
                && counts[13] == 2 && counts[26] == 2 && counts[39] == 2);
        // As normal dalam seri: A♥-2♥-3♥ tanpa joker; A♥ tidak bisa
        // mengisi celah 3♥-4♥ seolah wild.
        Game seriAs = deal(13, 14, 15, 40);
        check(seriAs.moves().stream().anyMatch(m -> m.target < 0 && m.group.run
                && m.group.faces.equals(Arrays.asList(13, 14, 15))
                && m.group.jokers.isEmpty()));
        check(deal(13, 15, 16).moves().isEmpty());
        check(deal(39, 41, 42).moves().isEmpty());
        // As normal dalam pok: A♥-A♣-A♦ kelompok senilai yang sah.
        Game pokAs = deal(13, 26, 39, 40);
        pokAs.opened[0] = true;
        check(pokAs.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(13, 26, 39))));
        // A♠★ bukan As biasa, tetapi sebagai joker ia melengkapi pok As:
        // A♥-A♣-A♠★, fisiknya tetap WILD_ACE (lihat pokJoker()).
        Game pokWild = deal(13, 26, WILD_ACE, 40);
        pokWild.opened[0] = true;
        check(pokWild.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(13, 26, WILD_ACE))
                && m.group.faces.equals(Arrays.asList(13, 26, WILD_ACE))
                && !m.group.faces.contains(0)));
        // Sambung seri dengan As normal: A♥ menutup ujung bawah 2♥-3♥-4♥.
        Game sambungAs = onTable(true, Arrays.asList(14, 15, 16), 13, 40);
        Move asBawah = extension(sambungAs, Collections.singletonList(13));
        check(asBawah != null && asBawah.extended.faces.equals(Arrays.asList(13, 14, 15, 16))
                && asBawah.extended.jokers.isEmpty());
        // Sambung seri sekop dengan A♠★: wild mewakili 5♠ di ujung atas
        // 2♠-3♠-4♠, tetapi TIDAK bisa mewakili As Sekop di bawah 2♠ —
        // seri sekop cuma 2-K (BangBoss 29 Des 23:48 WIB).
        Game sambungWild = onTable(true, Arrays.asList(1, 2, 3), WILD_ACE, 40);
        boolean wakilAs = false, wakilLima = false;
        for (Move m : sambungWild.moves()) {
            if (m.target != 0 || !m.cards.equals(Collections.singletonList(WILD_ACE))) continue;
            wakilAs |= m.extended.faces.equals(Arrays.asList(0, 1, 2, 3));
            wakilLima |= m.extended.faces.equals(Arrays.asList(1, 2, 3, 4))
                    && m.extended.physical(4) == WILD_ACE;
        }
        check(!wakilAs && wakilLima);
        // Sambung pok As dengan A♠★ masuk sebagai wild (face 53), bukan
        // sebagai face A♠ biasa (0).
        Game pokSambung = onTable(false, Arrays.asList(13, 26, 39), WILD_ACE, 40);
        Move wildKePok = extension(pokSambung, Collections.singletonList(WILD_ACE));
        check(wildKePok != null && wildKePok.extended.faces.contains(WILD_ACE)
                && !wildKePok.extended.faces.contains(0));
    }

    // BangBoss 28 Des 2026 13:22 WIB: "Joker/Kartu As Sekop juga bisa
    // POK, melengkapi 2 kartu lainnya." 7♠=6, 7♥=19; joker tampil
    // sebagai kartu fisiknya (★/A♠★), tidak terikat satu lambang wakil.
    private static void pokJoker() {
        for (int joker : new int[]{JOKER, WILD_ACE}) {
            Game pok = deal(6, 19, joker, 40);
            pok.opened[0] = true;
            Move move = null;
            for (Move m : pok.moves())
                if (m.target < 0 && !m.group.run
                        && m.cards.equals(Arrays.asList(6, 19, joker))) move = m;
            check(move != null && move.group.faces.equals(Arrays.asList(6, 19, joker))
                    && move.group.physicalAt(2) == joker
                    && move.group.label().contains("★"));
            check(!pok.guidance(Arrays.asList(6, 19, joker), -1, pok.moves())
                    .contains("tidak bisa dipakai untuk kartu senilai"));
            pok.play(move);
            check(pok.table.size() == 1 && pok.table.get(0).faces.size() == 3
                    && pok.hands.get(0).equals(Collections.singletonList(40)));
            // Habis dengan pok joker tetap SONG +100.
            Game song = deal(6, 19, joker);
            song.opened[0] = true;
            song.play(hint(song.moves()));
            check(song.over && song.points(0) == 100);
            // Dua kartu sama persis + joker sekarang sah jadi pok
            // (lambang boleh dobel, 29 Des 23:08 WIB); angka campur
            // + joker tetap bukan pok.
            Game dobel = deal(6, 6, joker, 40);
            dobel.opened[0] = true;
            check(dobel.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                    && m.cards.equals(Arrays.asList(6, 6, joker))));
            Game invalid = deal(6, 20, joker, 40);
            invalid.opened[0] = true;
            for (Move m : invalid.moves())
                check(m.target >= 0 || m.group.run || !m.cards.contains(joker));
        }
    }

    // BangBoss 28 Des 2026 13:23 WIB: "5♠-6♠-7♠, joker ditaruh menimpa
    // salah satu kartunya kalo dipasang diatas 7, kartu 8 mati, artinya
    // cuma bisa masuk kartu 9, begitu juga kalo dibawahnya". Joker di
    // ujung menempati nilai berikutnya; kartu asli nilai itu mati dan
    // tidak bisa masuk/menggantikan joker, sambungan lanjut sesudahnya.
    // Sekop: 3♠=2, 4♠=3, 5♠=4, 6♠=5, 7♠=6, 8♠=7, 9♠=8, 10♠=9.
    private static void matikanKartu() {
        for (int joker : new int[]{JOKER, WILD_ACE}) {
            // Pilihan pemain: joker disambung ke 5♠-6♠-7♠ boleh di atas
            // (menempati 8♠) atau di bawah (menempati 4♠).
            Game pilih = onTable(true, Arrays.asList(4, 5, 6), joker, 40);
            boolean atas = false, bawah = false;
            for (Move m : pilih.moves()) {
                if (m.target != 0 || !m.cards.equals(Collections.singletonList(joker))) continue;
                atas |= m.extended.faces.equals(Arrays.asList(4, 5, 6, 7))
                        && m.extended.physical(7) == joker;
                bawah |= m.extended.faces.equals(Arrays.asList(3, 4, 5, 6))
                        && m.extended.physical(3) == joker;
            }
            check(atas && bawah);
            // Di atas 7: 5♠-6♠-7♠-★(8♠). Kartu 8♠ mati, cuma 9♠ masuk.
            Game top = onTableJoker(Arrays.asList(4, 5, 6, 7), 7, joker, 7, 8, 9, 40);
            check(top.table.get(0).label().contains("★8♠"));
            check(!top.table.get(0).accepts(7) && top.table.get(0).accepts(8));
            check(extension(top, Collections.singletonList(7)) == null);
            check(extension(top, Arrays.asList(7, 8)) == null);
            Move ke9 = extension(top, Collections.singletonList(8));
            check(ke9 != null && ke9.extended.faces.equals(Arrays.asList(4, 5, 6, 7, 8))
                    && ke9.extended.physical(7) == joker);
            check(extension(top, Arrays.asList(8, 9)) != null);
            check(top.guidance(Collections.singletonList(7), 0, top.moves())
                    .contains("9♠"));
            // Di bawah 5: ★(4♠)-5♠-6♠-7♠. Kartu 4♠ mati, cuma 3♠ masuk.
            Game bottom = onTableJoker(Arrays.asList(3, 4, 5, 6), 3, joker, 1, 2, 3, 40);
            check(bottom.table.get(0).label().contains("★4♠"));
            check(!bottom.table.get(0).accepts(3) && bottom.table.get(0).accepts(2));
            check(extension(bottom, Collections.singletonList(3)) == null);
            check(extension(bottom, Arrays.asList(2, 3)) == null);
            Move ke3 = extension(bottom, Collections.singletonList(2));
            check(ke3 != null && ke3.extended.faces.equals(Arrays.asList(2, 3, 4, 5, 6))
                    && ke3.extended.physical(3) == joker);
            check(extension(bottom, Arrays.asList(1, 2)) != null);
            check(bottom.guidance(Collections.singletonList(3), 0, bottom.moves())
                    .contains("3♠"));
        }
    }


    // BangBoss 28 Des 2026 13:55 WIB, screenshot dialog "Pilih posisi
    // joker": 5♠ tunggal ditawari sambung seri kelompok 5
    // (6♠7♠8♠9♠★10♠J♠) atau masuk Pok kelompok 6 (5♠5♥5♣).
    // "kartu 5 tidak bisa sambung kalo cuma 1, kecuali ada kartu 4
    // dibawahnya, begitu juga kalo posisinya keatas. kalo hanya 1,
    // kartu 5 nya auto masuk ke kartu Pok" + "1 kartu boleh, khusus
    // kasus ini saja": sambung seri 1 kartu tetap boleh umumnya, tapi
    // kartu tunggal yang bisa masuk Pok auto ke Pok.
    private static void prioritasPok() {
        // Screenshot persis: seri 6♠..J♠ (★10♠), Pok 5, tangan 5♠.
        Game shot = onTable(true, Arrays.asList(5, 6, 7, 8, 9, 10), 4, 40);
        shot.table.get(0).jokers.put(9, JOKER);
        shot.table.add(new Group(Arrays.asList(4, 17, 30), false, -1));
        List<Move> single = new ArrayList<>();
        for (Move m : shot.moves())
            if (m.cards.equals(Collections.singletonList(4))) single.add(m);
        check(single.size() == 1 && single.get(0).target == 1
                && single.get(0).extended.faces.equals(Arrays.asList(4, 17, 30, 4)));
        // Ditemani 4♠ di bawahnya: sambung seri 4♠+5♠ ditawarkan lagi.
        Game pair = onTable(true, Arrays.asList(5, 6, 7, 8, 9, 10), 3, 4, 40);
        pair.table.get(0).jokers.put(9, JOKER);
        pair.table.add(new Group(Arrays.asList(4, 17, 30), false, -1));
        Move below = extension(pair, Arrays.asList(3, 4));
        check(below != null && below.target == 0
                && below.extended.faces.equals(Arrays.asList(3, 4, 5, 6, 7, 8, 9, 10)));
        // Posisi ke atas: seri berakhir 4♠, Pok 5 di meja. 5♠ tunggal
        // auto Pok; 5♠+6♠ urutan ke atas boleh sambung seri.
        Game up = onTable(true, Arrays.asList(1, 2, 3), 4, 5, 40);
        up.table.add(new Group(Arrays.asList(4, 17, 30), false, -1));
        check(up.moves().stream().noneMatch(m -> m.target == 0
                && m.cards.equals(Collections.singletonList(4))));
        check(up.moves().stream().anyMatch(m -> m.target == 1
                && m.cards.equals(Collections.singletonList(4))));
        Move above = extension(up, Arrays.asList(4, 5));
        check(above != null && above.target == 0
                && above.extended.faces.equals(Arrays.asList(1, 2, 3, 4, 5)));
        // Tanpa Pok 5 di meja, 5♠ tunggal tetap boleh sambung seri.
        Game noPok = onTable(true, Arrays.asList(5, 6, 7, 8, 9, 10), 4, 40);
        noPok.table.get(0).jokers.put(9, JOKER);
        Move lone = extension(noPok, Collections.singletonList(4));
        check(lone != null && lone.target == 0
                && lone.extended.faces.equals(Arrays.asList(4, 5, 6, 7, 8, 9, 10)));
        // Koreksi 14:06 WIB: joker tunggal BUKAN auto Pok. Ada Pok di
        // meja pun semua pilihan seri (matikan) + Pok tetap ditawarkan.
        for (int joker : new int[]{JOKER, WILD_ACE}) {
            Game wild = onTable(true, Arrays.asList(4, 5, 6), joker, 40);
            wild.table.add(new Group(Arrays.asList(8, 21, 34), false, -1));
            check(wild.moves().stream().filter(m -> m.target == 0
                    && m.cards.equals(Collections.singletonList(joker))).count() == 2);
            check(wild.moves().stream().anyMatch(m -> m.target == 1
                    && m.cards.equals(Collections.singletonList(joker))));
            Game wildNoPok = onTable(true, Arrays.asList(4, 5, 6), joker, 40);
            check(wildNoPok.moves().stream().filter(m -> m.target == 0
                    && m.cards.equals(Collections.singletonList(joker))).count() == 2);
        }
    }

    // BangBoss 28 Des 2026 13:36-13:37 WIB, screenshot kelompok 1 =
    // 2♦..A♦: "untuk deck 1 itu sudah penuh, harusnya di flip tutup
    // kartunya" + "Sudah terkunci, tidak bisa disambung" + "penuh itu
    // 2 - As , atau As - K". Tepat dua bentuk itu saja, 13 kartu.
    private static void seriPenuh() {
        // Screenshot persis: 2♦=40 .. K♦=51, A♦=39. Penuh, terkunci,
        // ter-flip (fullRun), As lain/joker tidak bisa masuk lagi.
        List<Integer> wajik = Arrays.asList(40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 39);
        Game shot = onTable(true, wajik, 39, JOKER, WILD_ACE, 26);
        Group penuhWajik = shot.table.get(0);
        check(penuhWajik.fullRun() && penuhWajik.faces.size() == 13);
        check(penuhWajik.label().startsWith("2♦") && penuhWajik.label().endsWith("A♦"));
        check(!penuhWajik.accepts(39) && !penuhWajik.accepts(JOKER)
                && !penuhWajik.accepts(WILD_ACE));
        check(shot.moves().stream().noneMatch(m -> m.target == 0));
        check(shot.guidance(Collections.singletonList(39), 0, shot.moves())
                .contains("terkunci"));
        // Simetris As..K: A♥=13 .. K♥=25 juga penuh terkunci.
        List<Integer> hati = Arrays.asList(13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25);
        Game simetris = onTable(true, hati, 13, JOKER, 26);
        check(simetris.table.get(0).fullRun());
        check(simetris.table.get(0).label().startsWith("A♥")
                && simetris.table.get(0).label().endsWith("K♥"));
        check(!simetris.table.get(0).accepts(13)
                && !simetris.table.get(0).accepts(JOKER));
        check(simetris.moves().stream().noneMatch(m -> m.target == 0));
        // Joker melengkapi rank ke-13 juga penuh terkunci ter-flip:
        // mewakili As di atas K (2..K + joker), mewakili 2 di bawah 3
        // pada 3♦..A♦, dan mewakili K di atas Q pada A♥..Q♥.
        for (int joker : new int[]{JOKER, WILD_ACE}) {
            Game jokerAs = onTable(true,
                    Arrays.asList(14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25), joker, 40);
            Move lengkapAs = extension(jokerAs, Collections.singletonList(joker));
            // Dua penempatan sah dari 2..K: joker sebagai As bawah
            // (As..K) atau As atas (2..As); keduanya penuh 13.
            boolean bawah = false, atas = false;
            for (Move m : jokerAs.moves()) {
                if (m.target != 0 || !m.cards.equals(Collections.singletonList(joker))) continue;
                check(m.extended.faces.size() == 13 && m.extended.fullRun());
                bawah |= m.extended.faces.get(0) == 13 && m.extended.physical(13) == joker;
                atas |= m.extended.faces.get(12) == 13
                        && m.extended.physicalAt(12) == joker;
            }
            check(lengkapAs != null && bawah && atas);
            Game jokerDua = onTable(true,
                    Arrays.asList(41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 39), joker, 26);
            Move lengkapDua = extension(jokerDua, Collections.singletonList(joker));
            check(lengkapDua != null && lengkapDua.extended.faces.equals(wajik)
                    && lengkapDua.extended.fullRun()
                    && lengkapDua.extended.physical(40) == joker
                    && lengkapDua.extended.label().startsWith("★2♦"));
            check(!lengkapDua.extended.accepts(40)
                    && !lengkapDua.extended.accepts(JOKER));
            Game jokerK = onTable(true,
                    Arrays.asList(13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24), joker, 26);
            Move lengkapK = extension(jokerK, Collections.singletonList(joker));
            check(lengkapK != null && lengkapK.extended.faces.equals(hati)
                    && lengkapK.extended.fullRun()
                    && lengkapK.extended.physical(25) == joker
                    && lengkapK.extended.label().endsWith("★K♥"));
        }
        // Belum lengkap tetap open (tidak fullRun), walau satu ujungnya
        // As: 9♥-10♥-J♥-★Q♥-K♥-A♥ dan A♥-2♥-3♥-4♥-★5♥ dari screenshot.
        Game ujungAs = onTableJoker(Arrays.asList(21, 22, 23, 24, 25, 13), 24, JOKER, 20, 26);
        check(!ujungAs.table.get(0).fullRun() && ujungAs.table.get(0).accepts(20));
        check(extension(ujungAs, Collections.singletonList(20)) != null);
        Game awalAs = onTableJoker(Arrays.asList(13, 14, 15, 16, 17), 17, JOKER, 18, 26);
        check(!awalAs.table.get(0).fullRun() && awalAs.table.get(0).accepts(18));
        check(extension(awalAs, Collections.singletonList(18)) != null);
        // Bentuk lain bukan penuh: 12 kartu 2♦..K♦ belum terkunci, dan
        // seri 14 kartu As..As tidak pernah ditawarkan mesin. Khusus
        // sekop 2♠..K♠ 12 kartu justru penuh (keputusan2348).
        Game duaBelas = onTable(true,
                Arrays.asList(40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51), 39, 26);
        check(!duaBelas.table.get(0).fullRun() && duaBelas.table.get(0).accepts(39));
        for (Move m : duaBelas.moves())
            check(m.target < 0 || m.extended.faces.size() <= 13);
    }

    // BangBoss 28 Des 2026 13:41 WIB: "untuk yg turun pertama khusus
    // PvP harus pemain dengan angka - terkecil atau + terbesar pada
    // ronde sebelumnya", contoh Ayu -26 tertinggi di antara Febby -33,
    // Citra -38, Bima -60, Dewi -67. Seri dipecah urutan kursi mulai
    // dari penurun pertama ronde sebelumnya.
    private static void penurunPertamaPvp() {
        // Kursi: 0 Febby -33, 1 Ayu -26, 2 Bima -60, 3 Citra -38, 4 Dewi -67.
        check(nextFirstPlayer(new int[]{-33, -26, -60, -38, -67}, 0) == 1);
        check(nextFirstPlayer(new int[][]{{-33, -26, -60, -38, -67}}) == 1);
        // Plus terbesar menang atas minus terkecil.
        check(nextFirstPlayer(new int[]{-5, 20, 100, 30, 0}, 0) == 2);
        check(nextFirstPlayer(new int[]{150, -1, -2, -3, -4}, 3) == 0);
        // Seri: penurun pertama sebelumnya mempertahankannya bila ikut
        // tertinggi; bila tidak, kursi seri pertama sesudahnya yang buka.
        check(nextFirstPlayer(new int[]{50, 50, 10, 50, 0}, 1) == 1);
        check(nextFirstPlayer(new int[]{50, 50, 10, 50, 0}, 2) == 3);
        check(nextFirstPlayer(new int[]{-26, -26, -60, -38, -67}, 4) == 0);
        // Berantai antar-ronde: pemecah seri memakai penurun pertama
        // ronde yang baru selesai, bukan selalu kursi 0.
        check(nextFirstPlayer(new int[][]{
                {-33, -26, -60, -38, -67},
                {50, 10, 50, 0, -5}}) == 2);
    }

    private static void finishingBonuses() {
        Game leng = deal(4);
        leng.opened[0] = true;
        leng.table.add(new Group(Arrays.asList(1, 2, 3), true, -1));
        leng.play(hint(leng.moves()));
        check(leng.over && leng.points(0) == 50 && leng.pointDetails(0).equals("LENG (+50)"));

        for (Game song : Arrays.asList(deal(1, 2, JOKER), deal(5, 18, 31))) {
            song.opened[0] = true;
            song.play(hint(song.moves()));
            check(song.over && song.points(0) == 100 && song.pointDetails(0).equals("SONG (+100)"));
        }

        Game opening = deal(1, 2, 3, 4, 1, 2, 3, 4, 14, 15, 16, 27, 28, 29, 9, 22, 35, 40, 42, JOKER);
        opening.turn = 3;
        Collections.swap(opening.hands, 0, 3);
        Move all = hint(opening.moves());
        check(all.openingSong() && all.group.run && all.cards.size() == HAND_SIZE);
        opening.play(all);
        check(opening.over && opening.hands.get(3).isEmpty() && opening.points(3) == 150);
        check(opening.pointDetails(3).equals("SONG awal (+150)"));
        check(opening.table.size() == all.groups.size());
        check(opening.points(0) < 0);

        Game setsOnly = deal(1,14,27,40, 3,16,29,42, 5,18,31,44, 7,20,33,46, 9,22,35,48);
        check(setsOnly.moves().isEmpty());
        Game leftover = deal(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 51);
        check(!hint(leftover.moves()).openingSong());
    }

    private static void scoring() {
        Game game = deal(JOKER, 12, 6);
        check(game.points(0) == -67);
        check(game.pointDetails(0).equals("JOKER★ (−50) + K♠ (−10) + 7♠ (−7)"));
        game.hands.set(1, Arrays.asList(WILD_ACE, 13, 23, 24, 25));
        check(game.points(1) == -95 && game.pointDetails(1).startsWith("A♠★ (−50)"));
        // As biasa sisa -15, As Joker tetap -50 (BangBoss, 28 Des 2026).
        game.hands.set(1, Arrays.asList(13, 26, 39));
        check(game.points(1) == -45 && game.pointDetails(1)
                .equals("A♥ (−15) + A♣ (−15) + A♦ (−15)"));
        game.hands.set(1, Arrays.asList(JOKER, JOKER_BLACK, WILD_ACE));
        game.opened[1] = true;
        check(game.points(1) == -150);
        game.hands.set(1, Arrays.asList(10, 11, 12));
        check(game.points(1) == -30);
        game.hands.set(2, Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 9));
        check(game.points(2) == -64);
        game.hands.set(3, Arrays.asList(39, 39, 26));
        check(game.points(3) == -45);
        game.over = true;
        game.passes = PLAYERS;
        // Winner is highest points (Ayu -30), not fewest cards.
        check(game.result().equals("Ayu menang!"));
        game.hands.set(4, Arrays.asList(10, 11));
        check(game.result().equals("Dewi menang!"));
        game.hands.get(0).clear();
        check(game.points(0) == 0 && game.pointDetails(0).equals("Tidak ada kartu"));
    }


    // Pemenang ronde = poin tertinggi (BangBoss, 1 Jan 2027).
    // Screenshot: Dewi -25, Febby -27, Bima -35, Citra -38, Ayu -54,
    // Febby sisa kartu paling sedikit tapi peringkat 2 -> Dewi menang.
    private static void pemenangPoinTertinggi() {
        Game game = new Game(new Random(7),
                new String[]{"Febby", "Ayu", "Bima", "Citra", "Dewi"});
        // Febby -27 (3 kartu, paling sedikit), Ayu -54, Bima -35,
        // Citra -38, Dewi -25.
        game.hands.set(0, new ArrayList<>(Arrays.asList(12, 8, 7)));
        game.hands.set(1, new ArrayList<>(Arrays.asList(12, 25, 38, 8, 21, 5)));
        game.hands.set(2, new ArrayList<>(Arrays.asList(12, 25, 8, 5)));
        game.hands.set(3, new ArrayList<>(Arrays.asList(12, 25, 8, 21)));
        game.hands.set(4, new ArrayList<>(Arrays.asList(9, 8, 3, 1)));
        for (int i = 0; i < PLAYERS; i++) game.opened[i] = true;
        game.over = true;
        check(game.points(0) == -27 && game.points(1) == -54
                && game.points(2) == -35 && game.points(3) == -38
                && game.points(4) == -25);
        check(game.hands.get(0).size() < game.hands.get(4).size());
        check(game.result().equals("Dewi menang!"));
        // Seri poin tertinggi.
        game.hands.set(0, new ArrayList<>(Arrays.asList(9, 8, 3, 1)));
        check(game.points(0) == -25 && game.result().equals("Seri!"));
        // LENG +50 tetap menang atas semua minus.
        game.hands.get(0).clear();
        game.bonus[0] = 50;
        check(game.points(0) == 50 && game.result().equals("Febby menang!"));
        // Cap mati di awal -100 ikut dihitung: Ayu sisa mentah -137
        // dibatasi -100, tetap kalah dari Dewi -25; dan bila semua
        // lain di bawah -100, pemain tercap yang menang.
        game.bonus[0] = 0;
        game.hands.set(0, new ArrayList<>(Arrays.asList(JOKER, JOKER_BLACK, 9, 22)));
        game.hands.set(1, new ArrayList<>(Arrays.asList(JOKER, JOKER_BLACK, 9, 22, 35, 6)));
        game.opened[1] = false;
        check(game.points(1) == -100 && game.result().equals("Dewi menang!"));
        for (int i : new int[]{0, 2, 3, 4}) {
            game.hands.set(i, new ArrayList<>(Arrays.asList(JOKER, JOKER_BLACK, 9, 22, 35, 6)));
            game.opened[i] = true;
        }
        check(game.points(0) == -137 && game.result().equals("Ayu menang!"));
    }

    // Mati di awal cap -100 (BangBoss, 31 Dec 2026 00:17 WIB).
    private static void matiDiAwal() {
        // Sisa -137, never dropped: capped to -100, detail says so.
        Game dead = deal(JOKER, JOKER_BLACK, 9, 22, 35, 6);
        check(dead.points(0) == -100 && dead.deadStartCapped(0));
        check(dead.pointDetails(0).endsWith("Sisa kartu −137, mati di awal dibatasi −100"));
        // Sisa -80, never dropped: under the cap, unchanged, no label.
        Game under = deal(JOKER, 9, 22, 35);
        check(under.points(0) == -80 && !under.deadStartCapped(0));
        check(!under.pointDetails(0).contains("mati di awal"));
        // Dropped once (opened), sisa -137: full charge.
        Game played = deal(JOKER, JOKER_BLACK, 9, 22, 35, 6);
        played.opened[0] = true;
        check(played.points(0) == -137 && !played.deadStartCapped(0));
        // Bot lawan komputer (Ayu, seat 1) mati di awal: same cap.
        Game bot = new Game(new Random(3));
        bot.hands.set(1, new ArrayList<>(Arrays.asList(JOKER, JOKER_BLACK, 9, 22, 35, 6)));
        bot.over = true;
        check(bot.points(1) == -100);
        check(bot.pointDetails(1).contains("mati di awal dibatasi −100"));
    }

    private static void feedback() {
        Game game = deal(3, 4, 5, 5, 18, JOKER, JOKER);
        check(game.guidance(Arrays.asList(3, 4), -1, game.moves()).contains("6♠"));
        check(game.guidance(Arrays.asList(5, 5), -1, game.moves()).contains("Perlu 3 kartu"));
        check(game.guidance(Arrays.asList(5, 18), -1, game.moves()).contains("Pembuka"));
        check(game.guidance(Arrays.asList(JOKER, JOKER, JOKER), -1, game.moves()).contains("jangkar"));
        game.hands.get(0).removeAll(Collections.singleton(JOKER));
        game.opened[0] = true;
        game.table.add(new Group(Arrays.asList(24, 25, 13), true, -1));
        check(game.guidance(Arrays.asList(3), 0, game.moves()).contains("Tak ada kartu"));
        game.hands.get(0).add(23);
        check(game.guidance(Arrays.asList(3), 0, game.moves()).equals("No. 1 · Sambung dengan J♥."));
        game.table.add(new Group(Arrays.asList(2, 15, 28, 41), false, -1));
        check(game.guidance(Arrays.asList(3), 1, game.moves()).contains("Tak ada kartu"));
        game.hands.get(0).add(15);
        check(game.guidance(Collections.emptyList(), 1, game.moves()).contains("bernilai 3"));
    }

    private static void skipPassedPlayers() {
        Game game = deal(4);
        game.opened[0] = true;
        game.hands.set(1, new ArrayList<>(Arrays.asList(1, 2, 3, 9)));
        check(game.moves().isEmpty());
        game.play(null);
        game.play(hint(game.moves()));
        check(game.passes == 1 && game.passed[0] && game.table.get(0).accepts(4));
        for (int i = 2; i < PLAYERS; i++) game.play(null);
        check(game.round == 2 && game.turn == 1 && game.passes == 4);
        game.play(null);
        check(game.over && game.passes == PLAYERS && game.result().equals("Kamu menang!"));
        check(game.points(0) == -5 && game.points(1) == -10);
    }

    private static void laterDeals() {
        Game mixed = deal(1, 2, JOKER, WILD_ACE);
        for (int joker : new int[]{JOKER, WILD_ACE}) {
            check(mixed.moves().stream().anyMatch(m -> m.cards.equals(Arrays.asList(1, 2, joker))));
        }
        Random random = new Random(2028);
        Set<String> deals = new HashSet<>();
        boolean none = false, one = false, multiple = false;
        for (int i = 0; i < 100000; i++) {
            Game game = new Game(random, NAMES, 2 + i % 9);
            check(deals.add(game.hands.toString()));
            for (List<Integer> hand : game.hands) {
                int count = Collections.frequency(hand, JOKER) + Collections.frequency(hand, JOKER_BLACK)
                        + Collections.frequency(hand, WILD_ACE);
                none |= count == 0;
                one |= count == 1;
                multiple |= count > 1;
            }
        }
        check(none && one && multiple);
    }

    private static void simulate(Random random, int roundNumber) {
        Game game = new Game(random, NAMES, roundNumber);
        check(game.hands.size() == 5 && game.reserve.size() == 8);
        int[] counts = new int[MAX_CARD + 1];
        for (List<Integer> hand : game.hands) {
            check(hand.size() == 20);
            if (roundNumber == 1)
                check(Collections.frequency(hand, JOKER) + Collections.frequency(hand, JOKER_BLACK)
                        + Collections.frequency(hand, WILD_ACE) == 1);
            for (int card : hand) counts[card]++;
        }
        if (roundNumber == 1) check(hasJoker(game.reserve));
        int[] deck = counts.clone();
        for (int card : game.reserve) deck[card]++;
        check(deck[0] == 0 && deck[WILD_ACE] == 2 && deck[JOKER] == 2 && deck[JOKER_BLACK] == 2);
        for (int c = 1; c < JOKER; c++) check(deck[c] == 2);
        int turns = 0;
        while (!game.over) {
            check(!game.passed[game.turn]);
            check(++turns <= PLAYERS * (HAND_SIZE + 1));
            int turn = game.turn;
            int round = game.round;
            List<Move> moves = game.moves();
            if (roundNumber == 1 && !game.opened[turn]) check(!moves.isEmpty());
            Move m = random.nextBoolean() || moves.isEmpty() ? hint(moves)
                    : moves.get(random.nextInt(moves.size()));
            if (m != null) {
                check(game.opened[turn] || (m.group != null && m.group.run));
                check(game.hands.get(turn).containsAll(m.cards));
            }
            game.play(m);
            check(game.passed[turn] == (m == null));
            if (!game.over) {
                int next = (turn + 1) % PLAYERS;
                while (game.passed[next]) next = (next + 1) % PLAYERS;
                check(game.turn == next && game.round == round + (next <= turn ? 1 : 0));
            }
            int[] left = counts.clone();
            for (List<Integer> hand : game.hands) for (int card : hand) left[card]--;
            for (Group group : game.table) {
                if (group.run) check(group.faces.size() <= MAX_RUN_LENGTH
                        && new HashSet<>(group.faces).size() == group.faces.size());
                for (int i = 0; i < group.faces.size(); i++) {
                    int card = group.faces.get(i);
                    left[group.physicalAt(i)]--;
                    int first = group.faces.get(0);
                    if (group.run) {
                        check(first / 13 == card / 13);
                        check(first % 13 + i <= 13 && (first + i) % 13 == card % 13);
                    } else check(card >= JOKER || first % 13 == card % 13);
                }
            }
            check(Arrays.equals(left, new int[MAX_CARD + 1]));
        }
        check(game.passes == 5 || game.hands.get(game.turn).isEmpty());
        check(game.moves().isEmpty());
    }


    // BangBoss 28 Dec 2026 14:04 WIB, Lawan komputer Ronde 2/3:
    // "kartu 7 harusnya bisa POK tapi ga bisa turun". Meja: 5♥6♥7♥,
    // J♥Q♥K♥, A♥2♥3♥4♥5♥, ★7♠8♠9♠10♠, 3♠4♠★5♠6♠. Tangan 17 kartu
    // termasuk 7♠ 7♠ 7♣ ★ A♠★ yang terpilih semua (5 kartu), tombol
    // Turunkan mati. Guidance wajib menunjuk subset pok sah di dalam
    // pilihan itu.
    private static void pokScreenshot1404() {
        Game game = deal(27, 40, 41, 4, 43, 6, 6, 32, 33, 46, 9, 10, 49, 38, 51, JOKER, WILD_ACE);
        game.opened[0] = true;
        game.table.add(new Group(Arrays.asList(17, 18, 19), true, -1));
        game.table.add(new Group(Arrays.asList(23, 24, 25), true, -1));
        game.table.add(new Group(Arrays.asList(13, 14, 15, 16, 17), true, -1));
        Group jokerRun = new Group(Arrays.asList(6, 7, 8, 9), true, -1);
        jokerRun.jokers.put(6, JOKER);
        game.table.add(jokerRun);
        Group jokerRun2 = new Group(Arrays.asList(2, 3, 4, 5), true, -1);
        jokerRun2.jokers.put(4, JOKER);
        game.table.add(jokerRun2);
        Move pok = null;
        for (Move m : game.moves()) {
            if (m.target < 0 && !m.group.run && m.cards.equals(Arrays.asList(6, 32, JOKER))) pok = m;
        }
        // Lambang dobel sekarang sah: 7♠ 7♠ 7♣ juga pok yang bisa turun.
        check(game.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(6, 6, 32))));
        check(pok != null);
        check(game.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(6, 32, WILD_ACE))));
        // Seleksi screenshot 14:04 (7♠ 7♠ 7♣ ★ A♠★) sekarang sah utuh
        // sebagai Pok 5 kartu: lambang dobel boleh (23:08) dan joker
        // Pok bebas (23:13). Panduan tidak lagi menyuruh melepas kartu.
        check(game.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(6, 6, 32, JOKER, WILD_ACE))));
        String guide = game.guidance(Arrays.asList(6, 6, 32, JOKER, WILD_ACE), -1, game.moves());
        check(!guide.contains("lepas kartu lain"));
        game.play(pok);
        check(game.table.size() == 6 && !game.table.get(5).run
                && game.hands.get(0).size() == 14);
    }


    // BangBoss 29 Dec 2026 23:08 WIB: "inti untuk POK itu angkanya
    // harus sama minimal 3 kartu maksimal 5 kartu sekali turun, kalo
    // sudah turun bisa juga diisi sama kartu dengan angka sama
    // maksimal 2 kartu tiap 1 turun, kalo 3 kartu open pok dek
    // terpisah, jadi ada 2 POK dengan angka sama."
    private static void pokAturanBaru2308() {
        // Screenshot 23:05 WIB persis: 2♠ 2♠ 2♥ 7♣ 10♣ Q♠. Lambang
        // dobel sekarang sah, tiga 2 itu bisa open Pok baru.
        Game shot = deal(1, 1, 14, 32, 35, 11);
        shot.opened[0] = true;
        Move open = null;
        for (Move m : shot.moves())
            if (m.target < 0 && !m.group.run && m.cards.equals(Arrays.asList(1, 1, 14))) open = m;
        check(open != null);
        shot.play(open);
        check(shot.table.size() == 1 && shot.table.get(0).faces.equals(Arrays.asList(1, 1, 14)));
        // Pok 5 kartu sekali turun sah; 6 kartu ditolak + panduan benar.
        Game pok5 = deal(1, 1, 14, 27, 40, 11);
        pok5.opened[0] = true;
        check(pok5.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(1, 1, 14, 27, 40))));
        Game pok6 = deal(1, 1, 14, 14, 27, 40, 11);
        pok6.opened[0] = true;
        check(pok6.moves().stream().noneMatch(m -> m.target < 0 && !m.group.run
                && m.cards.size() > MAX_OPEN_POK));
        check(pok6.guidance(Arrays.asList(1, 1, 14, 14, 27, 40), -1, pok6.moves())
                .contains("Pok 2 maksimal 5 kartu sekali turun"));
        // Kurang dari 3: panduan menyebut minimalnya, bukan lambang.
        check(pokGuide(Arrays.asList(1, 1)).contains("perlu minimal 3 kartu"));
        check(pokGuide(Arrays.asList(1, 1, 14)).isEmpty());
        // Isi Pok yang sudah turun: 1 dan 2 kartu sah, 3 sekaligus tidak.
        Game fill = onTable(false, Arrays.asList(1, 14, 27), 1, 40, 14, 11);
        check(fill.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.equals(Collections.singletonList(1))));
        Move two = null;
        for (Move m : fill.moves())
            if (m.target == 0 && m.cards.equals(Arrays.asList(1, 40))) two = m;
        check(two != null && two.extended.faces.size() == 5);
        check(fill.moves().stream().noneMatch(m -> m.target == 0 && m.cards.size() > MAX_POK_FILL));
        check(fill.guidance(Arrays.asList(1, 14, 40), 0, fill.moves())
                .contains("Isi Pok maksimal 2 kartu sekali turun"));
        fill.play(two);
        check(fill.table.get(0).faces.size() == 5);
        // Open Pok kedua angka sama terpisah sah berdampingan dengan
        // Pok lama, dan opsi isi Pok lama tetap ditawarkan juga.
        Game second = onTable(false, Arrays.asList(1, 14, 27), 1, 1, 14, 11);
        check(second.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(1, 1, 14))));
        check(second.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.equals(Arrays.asList(1, 1))));
        Move separate = null;
        for (Move m : second.moves())
            if (m.target < 0 && m.cards.equals(Arrays.asList(1, 1, 14))) separate = m;
        second.play(separate);
        check(second.table.size() == 2 && !second.table.get(0).run && !second.table.get(1).run);
        // Kartu tunggal menghadapi dua Pok angka sama: dua tujuan Pok
        // ditawarkan (picker), seri tidak ikut (prioritas Pok tetap).
        Game twoPoks = onTable(true, Arrays.asList(5, 6, 7, 8, 9, 10), 4, 40);
        twoPoks.table.get(0).jokers.put(9, JOKER);
        twoPoks.table.add(new Group(Arrays.asList(4, 17, 30), false, -1));
        twoPoks.table.add(new Group(Arrays.asList(4, 17, 43), false, -1));
        List<Move> single = new ArrayList<>();
        for (Move m : twoPoks.moves())
            if (m.cards.equals(Collections.singletonList(4))) single.add(m);
        check(single.size() == 2 && single.get(0).target == 1 && single.get(1).target == 2);
        check(twoPoks.guidance(Collections.singletonList(4), -1, twoPoks.moves())
                .startsWith("2 pilihan:"));
        // Joker Pok tetap sah, termasuk melengkapi lambang dobel.
        for (int joker : new int[]{JOKER, JOKER_BLACK, WILD_ACE}) {
            Game pok = deal(1, 1, joker, 11);
            pok.opened[0] = true;
            check(pok.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                    && m.cards.equals(Arrays.asList(1, 1, joker))));
        }
    }


    // BangBoss 29 Dec 2026 23:13 WIB: "ini kalo joker bebas mau turun
    // berapa saja cuma tetap maksimal 1x turun 5 kartu, 2-2-Joker-
    // Joker-Joker boleh, 2-Joker-joker-joker-joker pun boleh".
    // 2♠=1. Joker bebas di Pok, total 3-5; seri baru tetap maks 1.
    private static void pokJokerBebas2313() {
        // Contoh persis 1: 2-2-Joker-Joker-Joker (5 kartu) sah turun.
        Game ex1 = deal(1, 1, JOKER, JOKER_BLACK, WILD_ACE, 11);
        ex1.opened[0] = true;
        Move m1 = null;
        for (Move m : ex1.moves())
            if (m.target < 0 && !m.group.run
                    && m.cards.equals(Arrays.asList(1, 1, JOKER, WILD_ACE, JOKER_BLACK))) m1 = m;
        check(m1 != null);
        ex1.play(m1);
        check(ex1.table.size() == 1 && ex1.table.get(0).faces.size() == 5);
        // Contoh persis 2: 2-Joker-joker-joker-joker (1 kartu + 4 joker).
        Game ex2 = deal(1, JOKER, JOKER, JOKER_BLACK, WILD_ACE, 11);
        ex2.opened[0] = true;
        check(ex2.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(1, JOKER, JOKER, WILD_ACE, JOKER_BLACK))));
        // Interpretasi: Pok semua joker 3-5 juga sah, tanpa angka.
        Game allJoker = deal(JOKER, JOKER_BLACK, WILD_ACE, 11);
        allJoker.opened[0] = true;
        Move aj = null;
        for (Move m : allJoker.moves())
            if (m.target < 0 && !m.group.run && m.cards.size() == 3) aj = m;
        check(aj != null);
        allJoker.play(aj);
        check(allJoker.table.size() == 1 && !allJoker.table.get(0).run);
        // Pok 6 kartu dengan joker tetap ditolak + panduan benar.
        Game pok6 = deal(1, 1, 14, JOKER, JOKER_BLACK, WILD_ACE, 11);
        pok6.opened[0] = true;
        check(pok6.moves().stream().noneMatch(m -> m.target < 0 && !m.group.run
                && m.cards.size() > MAX_OPEN_POK));
        check(pok6.guidance(Arrays.asList(1, 1, 14, JOKER, WILD_ACE, JOKER_BLACK),
                -1, pok6.moves()).contains("Pok 2 maksimal 5 kartu sekali turun"));
        check(pokGuide(Arrays.asList(1, JOKER, JOKER_BLACK, WILD_ACE)).isEmpty());
        check(pokGuide(Arrays.asList(JOKER, JOKER_BLACK, WILD_ACE)).isEmpty());
        // Isi Pok di meja: dua joker sekaligus sah (maks 2 sekali turun).
        Game fill = onTable(false, Arrays.asList(1, 14, 27), JOKER, JOKER_BLACK, 11);
        Move fillMove = null;
        for (Move m : fill.moves())
            if (m.target == 0 && m.cards.equals(Arrays.asList(JOKER, JOKER_BLACK))) fillMove = m;
        check(fillMove != null && fillMove.extended.faces.size() == 5);
        fill.play(fillMove);
        check(fill.table.get(0).faces.size() == 5);
        // Pok semua joker hanya bisa diisi joker, bukan kartu biasa.
        Game fillAj = deal(JOKER, 11, 40);
        fillAj.opened[0] = true;
        fillAj.table.add(new Group(Arrays.asList(JOKER, JOKER_BLACK, WILD_ACE), false, -1));
        check(fillAj.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.equals(Collections.singletonList(JOKER))));
        check(fillAj.moves().stream().noneMatch(m -> m.target == 0
                && m.cards.contains(11)));
        check(!fillAj.table.get(0).accepts(13));
        // Petunjuk hemat joker: minimum Pok terpenuhi 2+2+1 joker,
        // saran tidak membuang 3 joker sekaligus.
        Game hintGame = deal(1, 1, JOKER, JOKER_BLACK, WILD_ACE, 11);
        hintGame.opened[0] = true;
        Move suggested = hint(hintGame.moves());
        check(!suggested.group.run && suggested.cards.size() == 3
                && suggested.cards.contains(1));
        // Seri baru joker bebas juga (detail di seriJokerBebas2341).
        Game run = deal(1, 2, JOKER, JOKER_BLACK, 11);
        check(run.moves().stream().anyMatch(m -> m.target < 0 && m.group.run
                && m.cards.contains(JOKER) && m.cards.contains(JOKER_BLACK)));
    }


    // BangBoss 29 Des 2026 23:41 WIB: "5 - joker - joker - 8 , boleh
    // / 5 - joker - joker - joker - 9 , boleh". Seri baru joker bebas
    // selama urutan sah, total maks 5 sekali turun. 5♠=4, 8♠=7, 9♠=8.
    private static void seriJokerBebas2341() {
        // Contoh persis 1: 5♠ ★ ★ 8♠ (joker = 6♠, 7♠).
        Game ex1 = deal(4, 7, JOKER, JOKER_BLACK, 40);
        Move m1 = null;
        for (Move m : ex1.moves())
            if (m.target < 0 && m.group.run
                    && m.cards.equals(Arrays.asList(4, 7, JOKER, JOKER_BLACK))) m1 = m;
        check(m1 != null && m1.group.faces.equals(Arrays.asList(4, 5, 6, 7))
                && m1.group.jokers.keySet().equals(new HashSet<>(Arrays.asList(5, 6))));
        ex1.play(m1);
        check(ex1.table.size() == 1 && ex1.table.get(0).faces.size() == 4);
        // Contoh persis 2: 5♠ ★ ★ ★ 9♠ (joker = 6♠, 7♠, 8♠).
        Game ex2 = deal(4, 8, JOKER, JOKER_BLACK, WILD_ACE, 40);
        check(ex2.moves().stream().anyMatch(m -> m.target < 0 && m.group.run
                && m.cards.equals(Arrays.asList(4, 8, JOKER, WILD_ACE, JOKER_BLACK))
                && m.group.faces.equals(Arrays.asList(4, 5, 6, 7, 8))
                && m.group.jokers.keySet().equals(new HashSet<>(Arrays.asList(5, 6, 7)))));
        // Seri 6 kartu ditolak walau urutan sah: open maks 5 tetap.
        Game six = deal(4, 5, 6, 7, 8, 9, 40);
        check(six.moves().stream().noneMatch(m -> m.target < 0 && m.cards.size() > 5));
        Game sixJoker = deal(4, 9, JOKER, JOKER_BLACK, WILD_ACE, JOKER, 40);
        check(sixJoker.moves().stream().noneMatch(m -> m.target < 0 && m.group.run
                && m.cards.size() > 5));
        // Semua joker bukan seri (tanpa jangkar): hanya Pok ★.
        Game allJoker = deal(JOKER, JOKER_BLACK, WILD_ACE, 40);
        allJoker.opened[0] = true;
        check(allJoker.moves().stream().noneMatch(m -> m.target < 0 && m.group.run
                && m.cards.stream().allMatch(c -> c >= JOKER)));
        check(allJoker.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.size() == 3));
        check(allJoker.guidance(Arrays.asList(JOKER, WILD_ACE, JOKER_BLACK),
                -1, allJoker.moves()).contains("Pok")
                || allJoker.moves().stream().anyMatch(m -> m.cards.size() == 3));
        // Satu kartu + joker-joker BUKAN seri (keputusan 23:48 WIB,
        // detail di keputusan2348): 5♠ ★ ★ jatuhnya Pok 5 saja, tidak
        // ada penempatan seri 3-4-5/4-5-6/5-6-7.
        Game anchor = deal(4, JOKER, JOKER_BLACK, 40);
        anchor.opened[0] = true;
        check(anchor.moves().stream().noneMatch(m -> m.target < 0 && m.group.run
                && m.cards.equals(Arrays.asList(4, JOKER, JOKER_BLACK))));
        check(anchor.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(4, JOKER, JOKER_BLACK))));
        check(anchor.guidance(Arrays.asList(4, JOKER, JOKER_BLACK),
                -1, anchor.moves()).contains("jatuhnya Pok 5"));
        // Sambung seri maks 2 kartu tetap, boleh 2 joker.
        Game sambung = onTable(true, Arrays.asList(4, 5, 6), JOKER, JOKER_BLACK, 40);
        check(sambung.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.equals(Arrays.asList(JOKER, JOKER_BLACK))));
        check(sambung.moves().stream().noneMatch(m -> m.target == 0
                && m.cards.size() > 2));
        // Petunjuk hemat joker: seri plain ada, joker tidak disarankan;
        // tanpa seri plain, saran tidak membuang joker berlebih.
        Game hintPlain = deal(4, 5, 6, JOKER, JOKER_BLACK, 40);
        check(hint(hintPlain.moves()).cards.equals(Arrays.asList(4, 5, 6)));
        Game hintJoker = deal(4, 5, JOKER, JOKER_BLACK, WILD_ACE, 40);
        Move suggested = hint(hintJoker.moves());
        check(suggested.group.run && suggested.cards.size() == 3);
    }


    // BangBoss 29 Des 2026 23:48 WIB, keputusan daftar ambiguitas:
    // 1 Pok semua joker bebas sesuka pemain. 2 Seri satu jangkar
    // 5-joker-joker tidak boleh, jatuhnya Pok-5; sambung seri di meja
    // maks 2. 3 Isi Pok dua joker sudah sesuai. 4 Pok bebas total
    // selama kartu sejenis ada, turun 3+ bisa Pok baru terpisah.
    // 5 Kartu tunggal auto Pok, 6 joker tunggal semua pilihan
    // (detail di prioritasPok/jokerTunggalSemuaPilihan). 7 Seri sekop
    // cuma 2-K, As Sekop sudah jadi joker. 8 Seri penuh terkunci.
    private static void keputusan2348() {
        // 1. Pok semua joker bebas: 3, 4, dan 5 joker sah turun.
        for (int n = 3; n <= 5; n++) {
            Integer[] cards = new Integer[n + 1];
            int[] pool = {JOKER, JOKER_BLACK, WILD_ACE, JOKER, JOKER_BLACK};
            for (int i = 0; i < n; i++) cards[i] = pool[i];
            cards[n] = 40;
            Game g = deal(cards);
            g.opened[0] = true;
            int size = n;
            check(g.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                    && m.cards.size() == size
                    && m.cards.stream().allMatch(c -> c >= JOKER)));
        }
        // 2. 5♠ ★ ★ bukan seri, hanya Pok 5; panduan menyebutnya.
        Game anchor = deal(4, JOKER, JOKER_BLACK, 40);
        anchor.opened[0] = true;
        check(anchor.moves().stream().noneMatch(m -> m.target < 0 && m.group.run
                && m.cards.equals(Arrays.asList(4, JOKER, JOKER_BLACK))));
        check(anchor.moves().stream().filter(m -> m.target < 0
                && m.cards.equals(Arrays.asList(4, JOKER, JOKER_BLACK)))
                .allMatch(m -> !m.group.run));
        check(anchor.guidance(Arrays.asList(4, JOKER, JOKER_BLACK),
                -1, anchor.moves()).contains("jatuhnya Pok 5"));
        // Belum buka: 5★★ tidak bisa turun sama sekali (Pok sesudah seri).
        Game belumBuka = deal(4, JOKER, JOKER_BLACK, 40);
        check(belumBuka.moves().stream().noneMatch(m -> m.target < 0
                && m.cards.equals(Arrays.asList(4, JOKER, JOKER_BLACK))));
        check(belumBuka.guidance(Arrays.asList(4, JOKER, JOKER_BLACK),
                -1, belumBuka.moves()).contains("jatuhnya Pok 5"));
        // Dua jangkar tetap sah: 5-★-★-8 dan 5-★-★-★-9 (seriJokerBebas2341),
        // dan 2 kartu + 1 joker seri biasa tetap sah.
        check(deal(4, 5, JOKER, 40).moves().stream().anyMatch(m -> m.target < 0
                && m.group.run && m.cards.equals(Arrays.asList(4, 5, JOKER))));
        // Sambung seri di meja tetap maks 2 kartu, termasuk 2 joker.
        Game sambung = onTable(true, Arrays.asList(4, 5, 6),
                JOKER, JOKER_BLACK, WILD_ACE, 40);
        check(sambung.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.equals(Arrays.asList(JOKER, JOKER_BLACK))));
        check(sambung.moves().stream().noneMatch(m -> m.target == 0
                && m.cards.size() > 2));
        // 3. Isi Pok dengan dua joker sekaligus tetap sah.
        Game fill = onTable(false, Arrays.asList(1, 14, 27), JOKER, JOKER_BLACK, 11);
        check(fill.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.equals(Arrays.asList(JOKER, JOKER_BLACK))));
        // 4. Pok tumbuh melewati 5 lewat isi 2+2, tanpa batas total;
        // turun 3+ tetap bisa open Pok baru terpisah angka sama.
        Game grow = onTable(false, Arrays.asList(1, 1, 14, 27, 40),
                1, 14, 27, 40, JOKER, 11);
        Move fill2 = null;
        for (Move m : grow.moves())
            if (m.target == 0 && m.cards.equals(Arrays.asList(1, 14))) fill2 = m;
        check(fill2 != null && fill2.extended.faces.size() == 7);
        grow.play(fill2);
        check(grow.table.get(0).faces.size() == 7);
        Game separate = onTable(false, Arrays.asList(1, 14, 27), 1, 14, 40, 11);
        check(separate.moves().stream().anyMatch(m -> m.target < 0 && !m.group.run
                && m.cards.equals(Arrays.asList(1, 14, 40))));
        check(separate.moves().stream().anyMatch(m -> m.target == 0
                && m.cards.size() == 2));
        // 7. Seri sekop cuma 2-K: Q♠K♠★ bukan seri, ★Q♠K♠ sah (joker=J♠),
        // A♠ tidak pernah jadi jangkar seri sekop.
        Game qk = deal(11, 12, JOKER, 40);
        check(qk.moves().stream().noneMatch(m -> m.target < 0 && m.group.run
                && m.group.faces.contains(0)));
        check(qk.moves().stream().anyMatch(m -> m.target < 0 && m.group.run
                && m.group.faces.equals(Arrays.asList(10, 11, 12))
                && m.group.jokers.containsKey(10)));
        // Sambung di atas K♠ tidak ada; di bawah J♠ tetap bisa.
        Game topSpade = onTable(true, Arrays.asList(10, 11, 12), JOKER, 9, 40);
        check(topSpade.moves().stream().filter(m -> m.target == 0)
                .allMatch(m -> m.extended.faces.get(m.extended.faces.size() - 1) == 12));
        check(extension(topSpade, Collections.singletonList(9)) != null);
        // Di bawah 2♠ tidak ada: joker cuma bisa ke atas 5♠.
        Game lowSpade = onTable(true, Arrays.asList(1, 2, 3), JOKER, 40);
        check(lowSpade.moves().stream().filter(m -> m.target == 0
                && m.cards.equals(Collections.singletonList(JOKER)))
                .allMatch(m -> m.extended.faces.equals(Arrays.asList(1, 2, 3, 4))));
        // Lambang lain tetap A-2-3 dan Q-K-A.
        check(deal(13, 14, 15, 40).moves().stream().anyMatch(m -> m.target < 0
                && m.group.run && m.group.faces.equals(Arrays.asList(13, 14, 15))));
        check(deal(24, 25, 13, 40).moves().stream().anyMatch(m -> m.target < 0
                && m.group.run && m.group.faces.equals(Arrays.asList(24, 25, 13))));
        // 7+8. Penuhnya sekop 2♠..K♠ 12 kartu: terkunci + flip (fullRun),
        // joker/As tidak bisa masuk, panduan menyebut terkunci.
        List<Integer> spadeFull = Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
        Game full = onTable(true, spadeFull, JOKER, WILD_ACE, 40);
        check(full.table.get(0).fullRun() && full.table.get(0).faces.size() == 12);
        check(full.table.get(0).label().startsWith("2♠")
                && full.table.get(0).label().endsWith("K♠"));
        check(!full.table.get(0).accepts(JOKER) && !full.table.get(0).accepts(0));
        check(full.moves().stream().noneMatch(m -> m.target == 0));
        check(full.guidance(Collections.singletonList(JOKER), 0, full.moves())
                .contains("terkunci"));
        // Joker melengkapi 2♠..Q♠ jadi penuh ×12 (joker = K♠).
        Game almost = onTable(true,
                Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), JOKER, 40);
        Move complete = extension(almost, Collections.singletonList(JOKER));
        check(complete != null && complete.extended.faces.equals(spadeFull)
                && complete.extended.fullRun()
                && complete.extended.label().endsWith("★K♠"));
        // 11 kartu sekop belum penuh tetap open.
        check(!almost.table.get(0).fullRun());
    }

    // BangBoss 28 Dec 2026 14:06 WIB, meja sama seperti bug Pok 7:
    // "untuk 1 kartu joker, harusnya muncul semua pilihan seri, karna
    // joker bisa masuk kemana saja". Joker tunggal -> 9 pilihan seri:
    // kelompok 1 ★4♥/★8♥, 2 ★10♥/★A♥, 3 ★6♥, 4 ★6♠/★J♠, 5 ★2♠/★7♠.
    private static void jokerTunggalSemuaPilihan() {
        for (int joker : new int[]{JOKER, WILD_ACE}) {
            Game game = deal(27, 40, 41, 4, 43, 6, 6, 32, 33, 46, 9, 10, 49, 38, 51, JOKER, WILD_ACE);
            game.opened[0] = true;
            game.table.add(new Group(Arrays.asList(17, 18, 19), true, -1));
            game.table.add(new Group(Arrays.asList(23, 24, 25), true, -1));
            game.table.add(new Group(Arrays.asList(13, 14, 15, 16, 17), true, -1));
            Group g4 = new Group(Arrays.asList(6, 7, 8, 9), true, -1);
            g4.jokers.put(6, JOKER);
            game.table.add(g4);
            Group g5 = new Group(Arrays.asList(2, 3, 4, 5), true, -1);
            g5.jokers.put(4, JOKER);
            game.table.add(g5);
            List<String> labels = new ArrayList<>();
            for (Move m : game.moves())
                if (m.target >= 0 && m.cards.equals(Collections.singletonList(joker)))
                    labels.add("Kelompok " + (m.target + 1) + " · " + m.extended.label());
            check(labels.size() == 9);
            String all = String.join(" · ", labels);
            for (String want : new String[]{"★4♥", "★8♥", "★10♥", "★A♥", "★6♥",
                    "★6♠", "★J♠", "★2♠", "★7♠"})
                check(all.contains(want));
            String guide = game.guidance(Collections.singletonList(joker), -1, game.moves());
            check(guide.startsWith("9 pilihan:") && guide.contains("★8♥")
                    && guide.contains("★2♠"));
            // Dua joker sekaligus: sambung 2 urutan satu ujung, semua
            // kelompok yang sah tetap ditawarkan (bukan satu pilihan).
            long pairChoices = game.moves().stream()
                    .filter(m -> m.target >= 0
                            && m.cards.equals(Arrays.asList(JOKER, WILD_ACE))).count();
            check(pairChoices >= 5);
        }
    }

    // BangBoss 28 Dec 2026 14:15 WIB, screenshot Ronde 3/3 meja kosong,
    // terpilih A♣2♣3♣A♠★, guidance "Siap: A♣ 2♣ 3♣ ★4♣": "untuk menu
    // petunjuk. harusnya joker tidak usah dimasukkan kalo sudah
    // terpenuhi minimal seri atau POK nya". Petunjuk menyarankan
    // kombinasi minimal tanpa joker; joker hanya masuk saran bila
    // dibutuhkan melengkapi minimal. Langkah manual tetap sah.
    private static void petunjukJoker() {
        for (int joker : new int[]{JOKER, WILD_ACE}) {
            Game shot = deal(26, 27, 28, joker, 40);
            Move suggested = hint(shot.moves());
            check(suggested.group.run
                    && suggested.cards.equals(Arrays.asList(26, 27, 28)));
            // Manual: A♣2♣3♣★4♣ tetap langkah sah pilihan pemain sendiri.
            check(shot.moves().stream().anyMatch(m -> m.cards.size() == 4
                    && m.cards.contains(joker)));
            // Pok minimal tanpa joker: 7♠7♥7♦ disarankan, joker disimpan.
            Game pok = deal(6, 19, 45, joker, 40);
            pok.opened[0] = true;
            Move pokHint = hint(pok.moves());
            check(!pokHint.group.run
                    && pokHint.cards.equals(Arrays.asList(6, 19, 45)));
            // Joker memang dibutuhkan: Pok 2 kartu + joker.
            Game needPok = deal(6, 19, joker, 40);
            needPok.opened[0] = true;
            Move needPokHint = hint(needPok.moves());
            check(!needPokHint.group.run && needPokHint.cards.size() == 3
                    && needPokHint.cards.contains(joker));
            // Joker memang dibutuhkan: seri A♣3♣ + joker jadi A♣★2♣3♣.
            Game needRun = deal(26, 28, joker, 40);
            Move needRunHint = hint(needRun.moves());
            check(needRunHint.group.run && needRunHint.cards.size() == 3
                    && needRunHint.cards.contains(joker));
        }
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
        check(ace.over && ace.table.get(0).physical(15) == WILD_ACE);
        check(ace.table.get(0).accepts(WILD_ACE));
        Game passes = deal(1, 2);
        for (int i = 0; i < PLAYERS; i++) {
            passes.hands.set(i, new ArrayList<>(i == 4 ? Arrays.asList(1) : Arrays.asList(1, 2)));
            check(!passes.over && passes.moves().isEmpty());
            passes.play(null);
        }
        check(passes.over && passes.result().equals("Dewi menang!"));
        combinations();
        extensions();
        pokDanSambung();
        sambungDuaUjungDanJoker();
        asSekopJoker();
        jokerWarnaHitam();
        pokJoker();
        matikanKartu();
        prioritasPok();
        pokScreenshot1404();
        pokAturanBaru2308();
        pokJokerBebas2313();
        seriJokerBebas2341();
        keputusan2348();
        jokerTunggalSemuaPilihan();
        petunjukJoker();
        seriPenuh();
        penurunPertamaPvp();
        scoring();
        pemenangPoinTertinggi();
        matiDiAwal();
        finishingBonuses();
        skipPassedPlayers();
        feedback();
        Random random = new Random(2027);
        laterDeals();
        for (int i = 0; i < 1000; i++) {
            simulate(random, 1);
            simulate(random, 2 + i % 9);
        }
        System.out.println("Aturan, 100.000 kocokan lanjutan dan 2.000 simulasi lulus.");
    }
}
