package id.febby.songleng;

import android.view.View;
import android.view.ViewGroup;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

final class CardMotion {
    private final Map<Integer, View> raised = new LinkedHashMap<>();
    private final Set<Integer> previous = new HashSet<>();
    private String match;
    private int count;
    private boolean dealing;

    void restore(Game game) {
        match = game == null ? null : game.matchId;
    }

    void beforeRender(ViewGroup root, View table, Game game, int size) {
        boolean sameRound = game != null && game.matchId.equals(match);
        dealing = !sameRound && size == Game.HAND_SIZE;
        previous.clear();
        if (sameRound && size == count) previous.addAll(raised.keySet());
        // Online moves only leave the hand once the server confirms them.
        if (sameRound && table != null && count - size == raised.size() && !raised.isEmpty()) {
            slideToTable(root, table);
        }
        raised.clear();
        restore(game);
        count = size;
    }

    void show(View card, int index, int slot, boolean chosen, int lift, boolean landscape) {
        if (chosen) raised.put(index, card);
        float end = chosen ? -lift : 0;
        if (dealing) {
            card.setAlpha(0);
            card.setScaleX(.65f);
            card.setScaleY(.65f);
            card.setRotation(-10);
            card.setTranslationX(landscape ? -lift * 14 : (4.5f - slot % 10) * lift * 2);
            card.setTranslationY(-lift * (landscape ? 3 : 12));
            card.animate().alpha(1).scaleX(1).scaleY(1).rotation(0)
                    .translationX(0).translationY(end).setStartDelay(slot * 22L).setDuration(260);
        } else if (previous.contains(index) != chosen) {
            card.setTranslationY(chosen ? 0 : -lift);
            card.animate().translationY(end).setDuration(170);
        } else {
            card.setTranslationY(end);
        }
    }

    private void slideToTable(ViewGroup root, View table) {
        int[] origin = new int[2], destination = new int[2];
        root.getLocationInWindow(origin);
        table.getLocationInWindow(destination);
        float x = destination[0] - origin[0] + table.getWidth() / 2f;
        float y = destination[1] - origin[1] + table.getHeight() / 2f;
        int slot = 0;
        for (View card : raised.values()) {
            if (!card.isLaidOut()) continue;
            card.animate().cancel();
            root.getOverlay().add(card);
            float spread = (slot - (raised.size() - 1) / 2f) * card.getWidth() * .55f;
            card.animate().x(x + spread - card.getWidth() / 2f).y(y - card.getHeight() / 2f)
                    .scaleX(.55f).scaleY(.55f).alpha(.2f).setStartDelay(slot++ * 20L)
                    .setDuration(340).withEndAction(() -> root.getOverlay().remove(card));
        }
    }
}
