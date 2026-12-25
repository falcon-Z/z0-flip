package dev.z0.flip;

/** One action per movement. Times are elapsed milliseconds, acceleration is in m/s². */
final class MotionGesture {
    static final int NONE = 0, FLIP = 1, ROLL = 3;
    static final int HOLD = -1, LEFT = -2, RIGHT = -3, READY_TO_TOSS = -4;
    private enum State { READY, LIFT, SIDEWAYS, RATTLING, ARMED, REST }
    private State state;
    private boolean game, tossByMotion;
    private long stillFrom;
    private int releaseSamples;

    void configure(boolean gameMode, boolean motionRelease) {
        game = gameMode;
        tossByMotion = motionRelease;
    }
    private long earliest, lastMotion, started, peak, lastSample;
    private float direction, pitch, maxPitchSpeed;
    private int strokes;

    void reset(long now) {
        state = State.REST;
        earliest = now + 400;
        lastMotion = now;
        lastSample = 0;
    }

    private int finish(int action, long now) {
        reset(now);
        earliest = now + 850;
        return action;
    }

    int sample(long now, float x, float y, float z, float gx, float gy, float gz, float wrist) {
        float gravity = (float) Math.sqrt(gx*gx + gy*gy + gz*gz);
        if (gravity < 7 || gravity > 12) return NONE;
        float force = (float) Math.sqrt(x*x + y*y + z*z);
        float upward = (x*gx + y*gy + z*gz) / gravity;
        // Remove vertical travel from screen-left/right acceleration on a tilted phone.
        float side = x - upward * gx / gravity;
        boolean lateral = Math.abs(side) >= 6.5f && Math.abs(side) > .74f * force;
        long dt = lastSample == 0 ? 0 : now - lastSample;
        lastSample = now;
        if (state == State.RATTLING || state == State.ARMED) {
            // A direction change during a shake can look exactly like a throw.
            // Require a continuous quiet interval before accepting any release.
            if (lateral) {
                state = State.RATTLING;
                stillFrom = 0;
                releaseSamples = 0;
                if (now - peak >= 75 && side * direction < 0) {
                    direction = -direction;
                    peak = now;
                    return side < 0 ? LEFT : RIGHT;
                }
            } else if (state == State.RATTLING) {
                if (force > 2.4f || Math.abs(wrist) > .85f || dt > 100) stillFrom = 0;
                else if (stillFrom == 0) stillFrom = now;
                else if (now - stillFrom >= 420) {
                    state = State.ARMED;
                    return READY_TO_TOSS;
                }
            } else if (tossByMotion) {
                boolean upwardStroke = upward >= 4.6f && upward > .75f * force;
                boolean wristStroke = wrist >= 2.3f && Math.abs(side) < 2.9f;
                releaseSamples = (upwardStroke || wristStroke) && dt <= 60 ? releaseSamples + 1 : 0;
                if (releaseSamples >= 3) return finish(ROLL, now);
            }
            return NONE;
        }
        if (dt > 180 && state != State.REST) state = State.READY;

        if (state == State.REST) {
            if (force > 2.5f || Math.abs(wrist) > .85f) lastMotion = now;
            if (now >= earliest && now - lastMotion >= 210) state = State.READY;
            return NONE;
        }
        if (state == State.READY) {
            if (lateral) {
                state = State.SIDEWAYS;
                direction = Math.signum(side);
                strokes = 1;
                peak = now;
            } else if (game) {
                return NONE;
            } else if ((upward >= 4.4f && upward > .56f * force) || wrist >= 1.45f) {
                state = State.LIFT;
                started = now;
                pitch = 0;
                maxPitchSpeed = wrist;
            }
            return NONE;
        }

        if (state == State.SIDEWAYS) {
            if (now - peak > 300) {
                state = State.READY;
            } else if (lateral && now - peak >= 45 && side * direction < 0) {
                direction = -direction;
                peak = now;
                if (++strokes == 3) {
                    state = State.RATTLING;
                    stillFrom = 0;
                    releaseSamples = 0;
                    return HOLD;
                }
            }
            return NONE;
        }

        // Once an upward motion starts, its braking and return strokes cannot roll dice.
        pitch += Math.max(0, wrist) * Math.min(dt, 40) / 1000f;
        maxPitchSpeed = Math.max(maxPitchSpeed, wrist);
        long elapsed = now - started;
        boolean braked = elapsed >= 40 && upward <= -2.1f;
        boolean flicked = pitch >= .22f && maxPitchSpeed >= 2.05f && wrist < .9f;
        if (braked || flicked) return finish(FLIP, now);
        if (elapsed > 420) reset(now);
        return NONE;
    }
}
