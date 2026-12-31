package id.febby.songleng;

import android.os.Handler;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static id.febby.songleng.RoomApi.*;

final class RoomSession {
    interface Listener {
        void changed(String message);
    }

    private final Handler main = new Handler();
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final Runnable poll = () -> send(POLL, "", "", -1);
    final String server;
    State state;
    boolean sending, offline, closed;
    private boolean polling;
    private Listener listener;
    private String notice;

    RoomSession(String server, State restored) {
        this.server = server;
        state = restored;
    }

    void attach(Listener listener) {
        this.listener = listener;
        if (listener == null) main.removeCallbacks(poll);
        else {
            notifyScreen();
            schedule(0);
        }
    }

    private void notifyScreen() {
        if (listener == null) return;
        String message = notice;
        notice = null;
        listener.changed(message);
    }

    private void schedule(long delay) {
        main.removeCallbacks(poll);
        if (listener != null && !closed && !polling && !sending && state != null &&
                !state.finished()) main.postDelayed(poll, delay);
    }

    void send(int action, String code, String name, int move) {
        send(action, code, name, move, 0);
    }

    // revisionOverride carries CREATE visibility (VIS_PUBLIC/VIS_PRIVATE)
    // when there is no current state yet.
    void send(int action, String code, String name, int move, int revisionOverride) {
        if (closed || sending) return;
        main.removeCallbacks(poll);
        if (action == POLL) polling = true;
        else sending = true;
        State current = state;
        network.execute(() -> {
            try {
                State response = call(server, action, current == null ? code : current.code,
                        current == null ? "" : current.token, name,
                        current == null ? revisionOverride : current.revision, move);
                main.post(() -> receive(action, response, null, false));
            } catch (Rejected e) {
                main.post(() -> receive(action, null, e.getMessage(), false));
            } catch (IOException | IllegalArgumentException | SecurityException e) {
                main.post(() -> receive(action, null, "Tidak dapat terhubung. Periksa server dan internet.", true));
            }
        });
        if (sending) notifyScreen();
    }

    private void receive(int action, State update, String error, boolean disconnected) {
        if (closed) {
            // A canceled join can still succeed after the lobby has been dismissed.
            if (action == JOIN || action == CREATE) leave(update);
            return;
        }
        if (action == POLL) polling = false;
        else sending = false;
        boolean changed = action != POLL || update != null || offline != disconnected;
        if (update != null && action == POLL && state != null
                && update.revision == state.revision && update.code.equals(state.code)) {
            // Presence-only refresh: keep the same state/game objects so
            // the player's selection survives, and only redraw when a
            // putus/menunggu flag actually flips, or the turn timer
            // appears after 60 seconds without a move. The timer then
            // counts down locally on screen.
            changed = offline != disconnected;
            for (int i = 0; i < SEATS; i++) {
                if (state.disconnected[i] != update.disconnected[i]
                        || state.waiting[i] != update.waiting[i]) changed = true;
                state.disconnected[i] = update.disconnected[i];
                state.waiting[i] = update.waiting[i];
            }
            if ((state.turnSecondsLeft < 0) != (update.turnSecondsLeft < 0))
                changed = true;
            state.turnSecondsLeft = update.turnSecondsLeft;
        } else if (update != null) state = update;
        if (error != null && (state == null || (action == POLL && !disconnected))) {
            close();
            changed = true;
        }
        offline = disconnected;
        if (changed) {
            notice = error;
            notifyScreen();
        }
        schedule(offline ? 3000 : 1200);
    }

    // App closed without Keluar: stop polling but keep the seat, so
    // the saved session can reconnect to the same chair later.
    void detach() {
        closed = true;
        main.removeCallbacks(poll);
        network.shutdown();
    }

    void close() {
        if (closed) return;
        closed = true;
        main.removeCallbacks(poll);
        if (state != null || !sending) leave(state);
    }

    private void leave(State current) {
        if (current != null && !current.finished()) {
            network.execute(() -> {
                try { call(server, LEAVE, current.code, current.token, "", current.revision, -1); }
                catch (IOException ignored) { }
            });
        }
        network.shutdown();
    }
}
