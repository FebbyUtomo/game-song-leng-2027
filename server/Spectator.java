package id.febby.songleng;

import java.util.*;
import java.util.stream.Collectors;

/** The spectator wire format is an allowlist, never a filtered player response. */
final class Spectator {
    static final String PATH = "/song-leng/watch";

    static String snapshot(String code, String stream, int revision, String[] names,
                           int rounds, List<int[]> scores, Game game) {
        return snapshot(code, stream, revision, names, rounds, scores, game,
                new boolean[names.length], new boolean[names.length], -1);
    }

    static String snapshot(String code, String stream, int revision, String[] names,
                           int rounds, List<int[]> scores, Game game,
                           boolean[] disconnected, boolean[] waiting, int turnSecondsLeft) {
        Map<String,Object> data = new LinkedHashMap<>();
        data.put("watching", true);
        data.put("code", code);
        data.put("stream", stream);
        data.put("revision", revision);
        data.put("names", Arrays.asList(names));
        data.put("rounds", rounds);
        data.put("started", game != null);
        List<Boolean> down = new ArrayList<>(), wait = new ArrayList<>();
        for (boolean value : disconnected) down.add(value);
        for (boolean value : waiting) wait.add(value);
        data.put("disconnected", down);
        data.put("waiting", wait);
        data.put("turnSecondsLeft", turnSecondsLeft);
        if (game != null) {
            data.put("round", scores.size() + (game.over ? 0 : 1));
            data.put("turn", game.turn);
            data.put("over", game.over);
            data.put("finished", game.over && scores.size() == rounds);
            data.put("sizes", game.hands.stream().map(List::size).toList());
            data.put("last", Arrays.asList(game.last));
            data.put("groups", game.table.stream().map(Game.Group::label).toList());
            data.put("groupCards", game.table.stream().map(Game.Group::physicals).toList());
            data.put("runs", game.table.stream().map(group -> group.run).toList());
            data.put("stackedRuns", game.table.stream()
                    .map(Game.Group::fullRun)
                    .toList());
            data.put("scores", scores.stream().map(row -> Arrays.stream(row).boxed().toList()).toList());
            if (game.over) data.put("result", game.result());
        }
        return json(data);
    }

    static String json(Object value) {
        if (value instanceof Map<?,?> map) return map.entrySet().stream()
                .map(e -> json(e.getKey()) + ":" + json(e.getValue())).collect(Collectors.joining(",", "{", "}"));
        if (value instanceof List<?> list) return list.stream().map(Spectator::json)
                .collect(Collectors.joining(",", "[", "]"));
        if (value instanceof String str) {
            StringBuilder b = new StringBuilder("\"");
            for (char c : str.toCharArray()) {
                if (c < 32 || c == '"' || c == '\\') b.append(String.format("\\u%04x", (int)c));
                else b.append(c);
            }
            return b.append('"').toString();
        }
        return String.valueOf(value);
    }
}
