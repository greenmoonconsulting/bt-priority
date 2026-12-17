package greenmoon.btpriority;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Rules on the PC: bash tests/test_rules.sh */
public class TestRules {
    static final String PORCH = "AA:00:00:00:00:01", KITCHEN = "AA:00:00:00:00:02", AIDS = "AA:00:00:00:00:03";
    static int failed;

    static void check(String what, String got, String want) {
        boolean ok = want == null ? got == null : want.equals(got);
        System.out.println((ok ? "ok   " : "FAIL ") + what + (ok ? "" : " - got " + got + ", want " + want));
        if (!ok) {
            failed++;
        }
    }

    static Map<String, Integer> state(Object... kv) {
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], (Integer) kv[i + 1]);
        }
        return m;
    }

    public static void main(String[] a) {
        List<String> order = List.of(PORCH, KITCHEN);
        Map<String, Long> none = new HashMap<>();
        Map<String, Integer> noFails = new HashMap<>();
        long now = 100 * 60_000L;

        check("higher speaker connected, lower playing: move to it",
                Rules.next(order, state(PORCH, 2, KITCHEN, 2), KITCHEN, none, noFails, now), "activate " + PORCH);
        check("top speaker playing: nothing",
                Rules.next(order, state(PORCH, 2, KITCHEN, 2), PORCH, none, noFails, now), null);
        check("nothing playing, top connected: move to it",
                Rules.next(order, state(PORCH, 2), null, none, noFails, now), "activate " + PORCH);
        check("lower playing, top not connected: try the top",
                Rules.next(order, state(PORCH, 0, KITCHEN, 2), KITCHEN, none, noFails, now), "connect " + PORCH);
        check("nothing connected: try the top first",
                Rules.next(order, state(), null, none, noFails, now), "connect " + PORCH);
        check("any device connecting: wait (never two connects)",
                Rules.next(order, state(PORCH, 0, KITCHEN, 0, AIDS, 1), null, none, noFails, now), null);
        check("disconnecting: wait",
                Rules.next(order, state(PORCH, 3, KITCHEN, 2), KITCHEN, none, noFails, now), null);
        check("hearing aids (unchecked) playing: leave everything alone",
                Rules.next(order, state(PORCH, 2, AIDS, 2), AIDS, none, noFails, now), null);
        check("hearing aids never connected or moved to",
                Rules.next(order, state(AIDS, 0), null, Map.of(PORCH, now, KITCHEN, now), noFails, now), null);

        Map<String, Long> tried = new HashMap<>(Map.of(PORCH, now - 60_000L));
        check("top tried a minute ago: try the next one",
                Rules.next(order, state(), null, tried, noFails, now), "connect " + KITCHEN);
        check("top tried 3 minutes ago, 1 fail (4 min wait): not yet",
                Rules.next(List.of(PORCH), state(), null, Map.of(PORCH, now - 3 * 60_000L), Map.of(PORCH, 1), now), null);
        check("top tried 5 minutes ago, 1 fail: again",
                Rules.next(List.of(PORCH), state(), null, Map.of(PORCH, now - 5 * 60_000L), Map.of(PORCH, 1), now),
                "connect " + PORCH);
        check("wait never past 16 minutes", String.valueOf(Rules.wait(50)), String.valueOf(16 * 60_000L));
        check("lower speaker not tried while the top plays",
                Rules.next(order, state(PORCH, 2, KITCHEN, 0), PORCH, none, noFails, now), null);

        System.out.println(failed == 0 ? "ALL OK" : failed + " FAILED");
        System.exit(failed == 0 ? 0 : 1);
    }
}
