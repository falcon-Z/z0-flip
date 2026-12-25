package dev.z0.flip;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.util.SizeF;
import android.content.res.ColorStateList;
import android.widget.RemoteViews;
import java.util.Map;

public class CoinWidget extends AppWidgetProvider {
    public static final class Mini extends CoinWidget {}
    public static final class Roll extends CoinWidget {}
    public static final class Pair extends CoinWidget {}
    public static final class Dice extends CoinWidget {}

    static final Class<?>[] providers = {CoinWidget.class, Mini.class, Roll.class, Pair.class, Dice.class};
    static final String[] names = {"Flip coin · 2 × 1", "Flip · 1 × 1", "Roll 1–3 · 2 × 1",
            "Flip or roll · 3 × 1", "Dice picker · 2 × 2"};

    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (Class<?> type : providers) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, type));
            if (ids.length > 0) manager.updateAppWidget(ids, render(context, type));
        }
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        manager.updateAppWidget(ids, render(context, getClass()));
    }

    private static PendingIntent action(Context context, boolean open, int sides) {
        Intent intent = new Intent(context, open ? MainActivity.class : Announcer.class)
                .setAction(Announcer.FLIP).putExtra("sides", sides);
        if (open) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            return PendingIntent.getActivity(context, sides, intent, PendingIntent.FLAG_IMMUTABLE);
        }
        return PendingIntent.getForegroundService(context, sides, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    private static void bind(Context context, RemoteViews views, int viewId, boolean open, int sides) {
        String action = sides == 1 ? "Flip coin" : "Roll 1 to " + sides;
        String description = action + (open ? " in app" : " and speak here");
        SharedPreferences prefs = Draw.prefs(context);
        if (sides == 1 && prefs.contains("coin")) description += ". Last flip: " + Draw.word(prefs.getInt("coin", 0));
        views.setContentDescription(viewId, description);
        views.setOnClickPendingIntent(viewId, action(context, open, sides));
    }

    private static void tint(RemoteViews v, int id, String method, int day, int night) {
        v.setColorStateList(id, method, ColorStateList.valueOf(day), ColorStateList.valueOf(night));
    }

    // Supply both variants so the launcher can adapt even when Flip is closed.
    private static void style(Context c, RemoteViews v, Class<?> type) {
        int choice = Draw.prefs(c).getInt(Appearance.WIDGET,0);
        Appearance day = Appearance.widget(c,choice,false);
        Appearance night = Appearance.widget(c,choice,true);
        tint(v,android.R.id.background,"setBackgroundTintList",day.base,night.base);
        if (type == Dice.class) {
            v.setColorInt(R.id.destination,"setTextColor",day.ink,night.ink);
            for (int id : new int[]{R.id.d3,R.id.d6,R.id.d10,R.id.d20}) {
                tint(v,id,"setBackgroundTintList",day.control,night.control);
                v.setColorInt(id,"setTextColor",day.accent,night.accent);
            }
            return;
        }
        v.setColorInt(R.id.widget_label,"setTextColor",day.ink,night.ink);
        if (type == Pair.class) {
            v.setColorInt(R.id.roll_label,"setTextColor",day.ink,night.ink);
            v.setColorInt(R.id.divider,"setBackgroundColor",day.ink & 0x38ffffff,night.ink & 0x38ffffff);
        } else v.setColorInt(R.id.destination,"setTextColor",day.accent,night.accent);
        for (int id : type == Pair.class ? new int[]{R.id.coin,R.id.roll_icon} : new int[]{R.id.coin}) {
            if (choice == 1) v.setColorStateList(id,"setImageTintList",(ColorStateList)null);
            else tint(v,id,"setImageTintList",day.accent,night.accent);
        }
    }

    private static RemoteViews render(Context context, Class<?> type) {
        SharedPreferences prefs = Draw.prefs(context);
        boolean open = prefs.getBoolean("open", true);
        String destination = open ? "Open app" : "Speak here";
        int side = prefs.getInt("coin", 0);
        int icon = side == 0 ? R.drawable.widget_sun : R.drawable.widget_moon;
        String pkg = context.getPackageName();
        if (type == Dice.class) {
            RemoteViews picker = new RemoteViews(pkg, R.layout.picker);
            style(context, picker, type);
            picker.setTextViewText(R.id.destination, destination);
            bind(context, picker, R.id.d3, open, 3);
            bind(context, picker, R.id.d6, open, 6);
            bind(context, picker, R.id.d10, open, 10);
            bind(context, picker, R.id.d20, open, 20);
            return picker;
        }
        if (type == Pair.class) {
            RemoteViews pair = new RemoteViews(pkg, R.layout.pair);
            style(context, pair, type);
            pair.setImageViewResource(R.id.coin, icon);
            bind(context, pair, R.id.flip_action, open, 1);
            bind(context, pair, R.id.roll_action, open, 3);
            return pair;
        }
        RemoteViews small = new RemoteViews(pkg, R.layout.widget_small);
        RemoteViews wide = new RemoteViews(pkg, type == Roll.class ? R.layout.roll : R.layout.widget);
        for (RemoteViews views : new RemoteViews[]{small, wide}) {
            style(context, views, type);
            views.setImageViewResource(R.id.coin, type == Roll.class ? R.drawable.widget_die : icon);
            views.setTextViewText(R.id.destination, destination);
            bind(context, views, R.id.flip_action, open, type == Roll.class ? 3 : 1);
        }
        if (type == Roll.class) {
            wide.setTextViewText(R.id.widget_label, "Roll 1–3");
            return wide;
        }
        if (type == Mini.class) return small;
        return new RemoteViews(Map.of(new SizeF(48, 48), small, new SizeF(120, 48), wide));
    }
}
