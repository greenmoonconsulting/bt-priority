package greenmoon.btpriority;

import java.util.List;
import java.util.Map;

/** What Keep does next, from the phone's Bluetooth state (plain Java, no Android: tests/test_rules.sh runs it on the PC).
 *  Safety rules (2026-11-30): one A2DP connect at a time and never while any device is
 *  connecting (a repeat while one connects crashed the phone's Bluetooth and dropped the hearing aids); a speaker that
 *  did not answer waits longer each time; a device not in the list (the hearing aids) is never touched, and while it
 *  plays nothing is done at all. */
final class Rules {
    static final int DISCONNECTED = 0, CONNECTING = 1, CONNECTED = 2, DISCONNECTING = 3;   // (BluetoothProfile's)
    static final long RETRY = 2 * 60_000L, MAX_WAIT = 16 * 60_000L;

    private Rules() {
    }

    /** The wait before trying a speaker again after `fails` tries that did not connect: 2, 4, 8, then 16 minutes. */
    static long wait(int fails) {
        return Math.min(RETRY << Math.min(Math.max(fails, 0), 3), MAX_WAIT);
    }

    /** null = nothing to do, else "activate ADDR" (move media to it) or "connect ADDR" (A2DP only).
     *  order: the checked speakers, top first. state: A2DP state of every paired device. active: the A2DP device media
     *  plays on (null: none). tried / fails: when each speaker was last tried and how many tries since it last connected. */
    static String next(List<String> order, Map<String, Integer> state, String active,
                       Map<String, Long> tried, Map<String, Integer> fails, long now) {
        for (int s : state.values()) {
            if (s == CONNECTING || s == DISCONNECTING) {
                return null;   // (busy: never a second connect while one is under way)
            }
        }
        if (active != null && !order.contains(active)) {
            return null;   // (an unchecked device plays - the hearing aids - left alone)
        }
        String best = null;
        for (String a : order) {
            if (state.getOrDefault(a, DISCONNECTED) == CONNECTED) {
                best = a;
                break;
            }
        }
        if (best != null && !best.equals(active)) {
            return "activate " + best;
        }
        for (String a : order) {
            if (a.equals(best)) {
                break;   // (only speakers above the one playing)
            }
            if (state.getOrDefault(a, DISCONNECTED) == DISCONNECTED
                    && now - tried.getOrDefault(a, 0L) >= wait(fails.getOrDefault(a, 0))) {
                return "connect " + a;
            }
        }
        return null;
    }
}
