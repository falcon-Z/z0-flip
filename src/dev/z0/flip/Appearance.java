package dev.z0.flip;

import android.content.Context;
import android.content.res.Configuration;

final class Appearance {
    static final int BLACK = 4;
    static final String APP = "appTheme", WIDGET = "widgetTheme";
    static final String[] apps = {"Follow phone", "Green felt", "Midnight", "Porcelain", "Translucent black"};
    static final String[] widgets = {"Follow phone", "Translucent black", "Match app", "Solid dark", "Solid light"};

    final int base, middle, glow, control, ink, soft, accent, onAccent;
    final boolean light;

    private Appearance(boolean light, int base, int middle, int glow, int control,
                       int ink, int soft, int accent, int onAccent) {
        this.light = light;
        this.base = base;
        this.middle = middle;
        this.glow = glow;
        this.control = control;
        this.ink = ink;
        this.soft = soft;
        this.accent = accent;
        this.onAccent = onAccent;
    }

    static boolean night(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static Appearance app(Context c, int style, boolean night) {
        switch (style) {
            case BLACK: return new Appearance(false,0xb8000000,0x99000000,0x85000000,0xb0000000,
                    0xfffafafa,0xffd0d0d0,c.getColor(android.R.color.system_accent1_200),
                    c.getColor(android.R.color.system_accent1_900));
            case 1: return new Appearance(false, 0xff081d1b,0xff123931,0xff23594d,0xff214641,
                    0xfffff6e2,0xffb5d0c5,0xfff5c365,0xff342009);
            case 2: return new Appearance(false, 0xff080b16,0xff171d34,0xff2c375d,0xff262e49,
                    0xfff4f5ff,0xffc0c9e5,0xffb8caff,0xff102452);
            case 3: return new Appearance(true, 0xffefe6d7,0xfff9f2e7,0xfffffcf5,0xfffffaf2,
                    0xff33271f,0xff66564b,0xff854321,0xffffffff);
            default:
                if (night) return new Appearance(false,c.getColor(android.R.color.system_neutral1_900),
                        c.getColor(android.R.color.system_neutral2_900),c.getColor(android.R.color.system_accent1_800),
                        c.getColor(android.R.color.system_neutral2_800),c.getColor(android.R.color.system_neutral1_50),
                        c.getColor(android.R.color.system_neutral2_200),c.getColor(android.R.color.system_accent1_200),
                        c.getColor(android.R.color.system_accent1_800));
                return new Appearance(true,c.getColor(android.R.color.system_neutral2_100),
                        c.getColor(android.R.color.system_neutral2_50),c.getColor(android.R.color.system_accent1_100),
                        c.getColor(android.R.color.system_neutral1_10),c.getColor(android.R.color.system_neutral1_900),
                        c.getColor(android.R.color.system_neutral2_700),c.getColor(android.R.color.system_accent1_700),
                        c.getColor(android.R.color.system_accent1_0));
        }
    }

    static Appearance widget(Context c, int style, boolean night) {
        switch (style) {
            case 1: return new Appearance(false,0x66000000,0,0,0x18ffffff,
                    c.getColor(android.R.color.system_neutral1_50),0,c.getColor(android.R.color.system_accent1_200),0);
            case 2: return app(c, Draw.prefs(c).getInt(APP,0),night);
            case 3: return new Appearance(false,0xff17181c,0,0,0xff303136,0xffffffff,0,0xffeeeeee,0);
            case 4: return new Appearance(true,0xfffafafa,0,0,0xffe6e6e8,0xff151519,0,0xff303036,0);
            default: return app(c,0,night);
        }
    }
}
