package dev.z0.flip;

import android.content.Context;
import android.content.SharedPreferences;
import java.security.SecureRandom;

final class Draw {
    private static final SecureRandom random = new SecureRandom();
    private static final String[] words = {"Heads", "Tails", "One", "Two", "Three"};

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("flip", Context.MODE_PRIVATE);
    }

    // Coin faces occupy 0 and 1. Die values start at 2, preserving saved results.
    static int pick(int taps) {
        return taps == 1 ? random.nextInt(2) : 2 + random.nextInt(taps);
    }

    static String word(int value) {
        return value < words.length ? words[value] : Integer.toString(value - 1);
    }

    static String spoken(int value, int other) {
        if (other == 0) return word(value);
        return word(value) + " and " + word(other) + ". Total " + (value + other - 2);
    }

    static void save(Context context, int result, int other, boolean gameRoll) {
        SharedPreferences.Editor edit = prefs(context).edit().putInt("result", result).putInt("other", other);
        edit.putBoolean("lastGame", gameRoll);
        if (gameRoll) edit.putInt("gameFace", result).putInt("gameOther", other);
        if (result < 2) edit.putInt("coin", result);
        edit.apply();
        if (result < 2) CoinWidget.refresh(context);
    }
}
