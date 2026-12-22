package com.ali.dailyhabits;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Prayer times widget. The app works out the next 60 days for the phone's location and stores them;
 * the widget shows today's row, marks the next prayer and counts down to it.
 */
public class PrayerWidget extends AppWidgetProvider {
    static final String REFRESH = "com.ali.dailyhabits.PRAYER_REFRESH";
    private static final int[] NAMES = {R.id.pw_n0, R.id.pw_n1, R.id.pw_n2, R.id.pw_n3, R.id.pw_n4, R.id.pw_n5, R.id.pw_n6, R.id.pw_n7};
    private static final int[] TIMES = {R.id.pw_t0, R.id.pw_t1, R.id.pw_t2, R.id.pw_t3, R.id.pw_t4, R.id.pw_t5, R.id.pw_t6, R.id.pw_t7};
    /** The same times on a filled pill, shown for the next prayer. Home screens refuse a run-time background. */
    private static final int[] MARKS = {R.id.pw_m0, R.id.pw_m1, R.id.pw_m2, R.id.pw_m3, R.id.pw_m4, R.id.pw_m5, R.id.pw_m6, R.id.pw_m7};
    /** Columns that count as "next prayer": not Duha and not Qiyam. */
    private static final int[] PRAYERS = {0, 1, 3, 4, 5, 6};

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] widgets) {
        draw(context, manager, widgets);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (REFRESH.equals(intent.getAction())) refresh(context);
    }

    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] widgets = manager.getAppWidgetIds(new ComponentName(context, PrayerWidget.class));
        if (widgets.length > 0) draw(context, manager, widgets);
        HabitsWidget.update(context, CombinedWidget.class, true);
    }

    private static void draw(Context context, AppWidgetManager manager, int[] widgets) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_prayer);
        Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (open != null) {
            views.setOnClickPendingIntent(R.id.pw_root,
                    PendingIntent.getActivity(context, 7, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        apply(context, views);
        for (int widget : widgets) manager.updateAppWidget(widget, views);
    }

    /** Puts today's prayer rows into a widget and books the next redraw. */
    static void apply(Context context, RemoteViews views) {
        long next = 0;
        try {
            next = fill(context, views);
        } catch (Exception e) {
            next = 0;
        }
        if (next == 0) {
            views.setTextViewText(R.id.pw_date, "Open the app to load prayer times");
            views.setTextViewText(R.id.pw_hijri, "");
            views.setTextViewText(R.id.pw_place, "");
            views.setTextViewText(R.id.pw_next, "");
            views.setViewVisibility(R.id.pw_left, View.GONE);
        }
        if (next > 0) schedule(context, next + 1000);
    }

    /** Fills the widget and returns the time of the next prayer, or 0 when there is no data for today. */
    private static long fill(Context context, RemoteViews views) throws Exception {
        String raw = HabitsWidget.prefs(context).getString("prayer", null);
        if (raw == null) return 0;
        JSONObject data = new JSONObject(raw);
        JSONArray days = data.getJSONArray("days");
        JSONArray names = data.getJSONArray("names");
        String today = HabitsWidget.today();
        long now = System.currentTimeMillis();
        for (int i = 0; i < days.length(); i++) {
            JSONObject day = days.getJSONObject(i);
            if (!today.equals(day.getString("k"))) continue;
            JSONArray times = day.getJSONArray("t");
            int column = -1;
            long next = 0;
            for (int p : PRAYERS) {
                if (times.optLong(p) > now) {
                    column = p;
                    next = times.optLong(p);
                    break;
                }
            }
            long tomorrowFajr = 0;
            if (column < 0 && i + 1 < days.length()) {
                tomorrowFajr = days.getJSONObject(i + 1).getJSONArray("t").optLong(0);
                column = 0;
                next = tomorrowFajr;
            }
            if (column < 0) return 0;
            views.setTextViewText(R.id.pw_date, day.getString("d"));
            views.setTextViewText(R.id.pw_hijri, day.getString("h"));
            views.setTextViewText(R.id.pw_place, "\uD83D\uDCCD " + data.getString("place"));
            views.setTextViewText(R.id.pw_next, names.getString(column));
            views.setViewVisibility(R.id.pw_left, View.VISIBLE);
            views.setChronometerCountDown(R.id.pw_left, true);
            views.setChronometer(R.id.pw_left, SystemClock.elapsedRealtime() + (next - now), null, true);
            SimpleDateFormat clock = new SimpleDateFormat("h:mm", Locale.US);
            for (int c = 0; c < NAMES.length; c++) {
                long at = c == 0 && tomorrowFajr > 0 ? tomorrowFajr : times.optLong(c);
                views.setTextViewText(NAMES[c], names.getString(c));
                String text = at > 0 ? clock.format(new Date(at)) : "-";
                boolean marked = c == column;
                views.setTextViewText(TIMES[c], text);
                views.setTextViewText(MARKS[c], text);
                views.setViewVisibility(TIMES[c], marked ? View.GONE : View.VISIBLE);
                views.setViewVisibility(MARKS[c], marked ? View.VISIBLE : View.GONE);
            }
            return next;
        }
        return 0;
    }

    /** Redraw when the next prayer starts, and just after midnight. No exact alarm, so no extra permission. */
    private static void schedule(Context context, long next) {
        Calendar midnight = Calendar.getInstance();
        midnight.add(Calendar.DAY_OF_MONTH, 1);
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 5);
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        Intent intent = new Intent(context, PrayerWidget.class).setAction(REFRESH);
        PendingIntent pending = PendingIntent.getBroadcast(context, 8, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.setAndAllowWhileIdle(AlarmManager.RTC, Math.min(next, midnight.getTimeInMillis()), pending);
    }
}
