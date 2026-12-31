package com.ali.dailyhabits;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Home screen widget: challenge progress, today's unfinished habits and tasks, and a folded list of finished ones.
 * The app stores the next 14 days. Ticks made here are kept as "pending" until the app reads them.
 */
public class HabitsWidget extends AppWidgetProvider {
    static final String PREFS = "daily_widget";
    static final String TAP = "com.ali.dailyhabits.WIDGET_TAP";

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    /** Today's entries ("days" or "ch") from the data the app sent, or null if there is none. */
    static JSONArray todays(Context context, String part) {
        try {
            String raw = prefs(context).getString("data", null);
            if (raw == null) return null;
            JSONObject all = new JSONObject(raw).optJSONObject(part);
            return all == null ? null : all.optJSONArray(today());
        } catch (Exception e) {
            return null;
        }
    }

    static JSONArray pending(Context context) {
        try {
            return new JSONArray(prefs(context).getString("pending", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /** Today's habits and tasks, with the ticks that the app has not read yet. */
    static List<JSONObject> items(Context context) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray list = todays(context, "days");
        if (list == null) return out;
        JSONArray waiting = pending(context);
        String day = today();
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) continue;
            for (int j = 0; j < waiting.length(); j++) {
                JSONObject p = waiting.optJSONObject(j);
                if (p != null && day.equals(p.optString("k")) && item.optString("id").equals(p.optString("id"))) {
                    try {
                        item.put("d", p.optBoolean("v"));
                        if (p.has("m")) item.put("m", p.optBoolean("m"));
                    } catch (Exception ignored) {
                        // keep the stored state
                    }
                }
            }
            out.add(item);
        }
        return out;
    }

    /** Whether a folding section was opened today. */
    static boolean shows(Context context, String section) {
        return today().equals(prefs(context).getString(section, ""));
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!TAP.equals(intent.getAction())) {
            super.onReceive(context, intent);
            return;
        }
        synchronized (HabitsWidget.class) {
            String fold = intent.getStringExtra("fold");
            if (fold != null) {
                prefs(context).edit().putString(fold, shows(context, fold) ? "" : today()).apply();
            } else {
                String id = intent.getStringExtra("id");
                if (id == null || id.isEmpty()) return;
                try {
                    String day = intent.getStringExtra("k");
                    JSONArray old = pending(context);
                    JSONArray next = new JSONArray();
                    for (int i = 0; i < old.length(); i++) {
                        JSONObject p = old.getJSONObject(i);
                        if (!(id.equals(p.optString("id")) && p.optString("k").equals(day))) next.put(p);
                    }
                    JSONObject tap = new JSONObject().put("id", id).put("k", day).put("v", intent.getBooleanExtra("v", true));
                    if (intent.hasExtra("m")) tap.put("m", intent.getBooleanExtra("m", false));
                    next.put(tap);
                    prefs(context).edit().putString("pending", next.toString()).apply();
                } catch (Exception ignored) {
                    return;
                }
            }
        }
        updateAll(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) update(context, manager, id, this instanceof CombinedWidget);
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list);
    }

    static void updateAll(Context context) {
        update(context, HabitsWidget.class, false);
        update(context, CombinedWidget.class, true);
        ReminderReceiver.clearSettled(context);
    }

    static void update(Context context, Class<?> kind, boolean combined) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, kind));
        if (ids.length == 0) return;
        for (int id : ids) update(context, manager, id, combined);
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list);
    }

    private static void update(Context context, AppWidgetManager manager, int id, boolean combined) {
        RemoteViews views = new RemoteViews(context.getPackageName(),
                combined ? R.layout.widget_combined : R.layout.widget_habits);
        if (combined) PrayerWidget.apply(context, views);

        int done = 0, total = 0;
        String message = "Open the app to refresh";
        if (todays(context, "days") != null) {
            List<JSONObject> list = items(context);
            for (JSONObject item : list) {
                if (item.optBoolean("p")) continue;
                total++;
                if (item.optBoolean("d")) done++;
            }
            message = "Nothing for today \uD83C\uDF3F";
        }
        views.setTextViewText(R.id.widget_title, total > 0 && done == total ? "All done \uD83C\uDF89" : "Today");
        views.setTextViewText(R.id.widget_count, done + "/" + total);
        views.setViewVisibility(R.id.widget_count, total > 0 ? View.VISIBLE : View.GONE);
        views.setProgressBar(R.id.widget_progress, Math.max(1, total), done, false);
        views.setViewVisibility(R.id.widget_progress, total > 0 ? View.VISIBLE : View.GONE);
        views.setTextViewText(R.id.widget_message, message);

        // challenge progress on top
        views.removeAllViews(R.id.widget_challenges);
        JSONArray challenges = todays(context, "ch");
        int count = challenges == null ? 0 : Math.min(3, challenges.length());
        for (int i = 0; i < count; i++) {
            JSONObject c = challenges.optJSONObject(i);
            if (c == null) continue;
            RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.widget_challenge);
            row.setTextViewText(R.id.ch_title, "\uD83C\uDFC6 " + c.optString("t"));
            row.setTextViewText(R.id.ch_value, c.optInt("done") + "/" + c.optInt("len") + " \u00b7 day " + c.optInt("day"));
            row.setProgressBar(R.id.ch_bar, Math.max(1, c.optInt("len")), c.optInt("done"), false);
            views.addView(R.id.widget_challenges, row);
        }
        views.setViewVisibility(R.id.widget_challenges, count == 0 ? View.GONE : View.VISIBLE);

        Intent service = new Intent(context, HabitsWidgetService.class);
        service.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        service.setData(Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME)));
        views.setRemoteAdapter(R.id.widget_list, service);
        views.setEmptyView(R.id.widget_list, R.id.widget_message);

        // rows send a broadcast (tick or fold); the rest of the widget opens the app
        Intent tap = new Intent(context, HabitsWidget.class).setAction(TAP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        views.setPendingIntentTemplate(R.id.widget_list, PendingIntent.getBroadcast(context, 1, tap, flags));

        Intent open = new Intent(context, MainActivity.class);
        views.setOnClickPendingIntent(R.id.widget_root,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(id, views);
    }
}
