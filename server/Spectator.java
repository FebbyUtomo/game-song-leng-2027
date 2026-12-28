package id.febby.songleng;

import java.util.*;
import java.util.stream.Collectors;

/** The spectator wire format is an allowlist, never a filtered player response. */
final class Spectator {
    static final String PATH = "/song-leng/watch";

    static String snapshot(String code, String stream, int revision, String[] names,
                           int rounds, List<int[]> scores, Game game) {
        Map<String,Object> data = new LinkedHashMap<>();
        data.put("watching", true);
        data.put("code", code);
        data.put("stream", stream);
        data.put("revision", revision);
        data.put("names", Arrays.asList(names));
        data.put("rounds", rounds);
        data.put("started", game != null);
        if (game != null) {
            data.put("round", scores.size() + (game.over ? 0 : 1));
            data.put("turn", game.turn);
            data.put("over", game.over);
            data.put("finished", game.over && scores.size() == rounds);
            data.put("sizes", game.hands.stream().map(List::size).toList());
            data.put("last", Arrays.asList(game.last));
            data.put("groups", game.table.stream().map(Game.Group::label).toList());
            data.put("runs", game.table.stream().map(group -> group.run).toList());
            data.put("stackedRuns", game.table.stream()
                    .map(group -> group.run && group.faces.size() >= 2
                            && group.faces.get(0) % 13 == 0
                            && group.faces.get(group.faces.size() - 1) % 13 == 0)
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
