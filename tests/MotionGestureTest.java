package dev.z0.flip;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static dev.z0.flip.MotionGesture.*;

/** Replay portrait sensor traces at the phone's 50 Hz sampling rate. */
public final class MotionGestureTest {
    private final MotionGesture motion = new MotionGesture();
    private long now;
    private final List<Integer> results = new ArrayList<>();

    private void stroke(int ms, float side, float up, float pitch) {
        for (int i = 0; i < ms; i += 20) {
            // Simulate a phone held halfway between flat and vertical.
            int action = motion.sample(now, side, up * .707f, up * .707f, 0, 6.94f, 6.94f, pitch);
            if (action != NONE && action != LEFT && action != RIGHT) results.add(action);
            now += 20;
        }
    }

    private void rest(int ms) { stroke(ms, 0, 0, 0); }

    private void expect(Integer... expected) {
        if (!results.equals(Arrays.asList(expected))) {
            throw new AssertionError("At " + now + " ms: " + results + " expected " + Arrays.toString(expected));
        }
        results.clear();
        rest(1400);
    }

    private void run() {
        motion.configure(false, true);
        motion.reset(now);
        rest(600);
        for (int i = 0; i < 5; i++) {
            stroke(80, 1, 9, 2);
            stroke(100, -2, -10, -2);
            stroke(80, 3, 9, 0);
            rest(950);
        }
        expect(FLIP, FLIP, FLIP, FLIP, FLIP);

        stroke(120, 1, 2, 2.3f);
        stroke(80, 0, -1, -.5f);
        expect(FLIP);

        stroke(100, 0, 4.6f, 0);
        rest(80);
        stroke(60, 3, -3, 0);
        stroke(100, 10, 0, 0);
        stroke(100, -10, 0, 0);
        expect(FLIP);

        // Changes of direction and pauses during a long shake must never release.
        stroke(80, 10, 1, 0);
        stroke(80, -10, 1, 0);
        for (int i = 0; i < 12; i++) {
            stroke(100, i % 2 == 0 ? 10 : -10, 1, .4f);
            stroke(100, 0, 8, 3);
            rest(160);
        }
        rest(500);
        stroke(80, 0, 7, 2);
        rest(60);
        expect(HOLD, READY_TO_TOSS, ROLL);

        motion.configure(true, true);
        // In game mode an upward lift must never cause a coin flip.
        stroke(100, 0, 9, 2);
        stroke(100, 0, -8, -1);
        expect();

        stroke(100, 10, 0, 0);
        stroke(100, -10, 0, 0);
        stroke(100, 10, 0, 0);
        rest(6500);
        stroke(20, 0, 9, 3);
        rest(300);
        stroke(80, 0, 8, 0);
        expect(HOLD, READY_TO_TOSS, ROLL);

        stroke(100, -8, 0, 0);
        stroke(100, 9, 0, 0);
        stroke(100, -8, 0, 0);
        rest(600);
        // Resuming the shake must disarm the ready state.
        stroke(100, 9, 0, 0);
        stroke(100, 0, 8, 2);
        rest(550);
        stroke(80, 0, 0, 3);
        expect(HOLD, READY_TO_TOSS, READY_TO_TOSS, ROLL);

        motion.configure(true, false);
        stroke(100, 10, 0, 0);
        stroke(100, -10, 0, 0);
        stroke(100, 10, 0, 0);
        rest(700);
        stroke(100, 0, 9, 3);
        expect(HOLD, READY_TO_TOSS);
        motion.configure(false, true);
        motion.reset(now);
        rest(600);

        stroke(100, -9, 0, 0);
        stroke(80, 10, 0, 0);
        rest(400);
        stroke(100, -9, 0, 0);
        expect();

        for (int i = 0; i < 20; i++) stroke(100, 1, i % 2 == 0 ? 2 : -2, .35f);
        expect();

        stroke(100, 0, -9, 0);
        rest(500);
        expect();
    }

    public static void main(String[] args) {
        new MotionGestureTest().run();
        System.out.println("Motion regression checks passed");
    }
}
