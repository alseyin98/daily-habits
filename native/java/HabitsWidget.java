package com.ali.dailyhabits;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Today's habits with their streaks. The app stores the next 14 days; the widget picks today. */
public class HabitsWidget extends AppWidgetProvider {
    static final String PREFS = "daily_widget";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) update(context, manager, id);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        update(context, manager, id);
    }

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (int id : manager.getAppWidgetIds(new ComponentName(context, HabitsWidget.class))) update(context, manager, id);
    }

    private static void update(Context context, AppWidgetManager manager, int id) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_habits);
        views.removeAllViews(R.id.widget_rows);

        int height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 180);
        int fit = Math.max(2, (height - 56) / 30);

        String message = "Open the app to refresh";
        String title = "Today";
        try {
            String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("data", null);
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            JSONArray list = raw == null ? null : new JSONObject(raw).getJSONObject("days").optJSONArray(today);
            if (list != null) {
                int done = 0;
                for (int i = 0; i < list.length(); i++) if (list.getJSONObject(i).getBoolean("d")) done++;
                title = "Today \u00b7 " + done + "/" + list.length();
                message = list.length() == 0 ? "No habits today" : null;
                // unfinished habits first, so they are never the ones cut off
                int shown = 0;
                for (int pass = 0; pass < 2; pass++) {
                    for (int i = 0; i < list.length() && shown < fit; i++) {
                        JSONObject habit = list.getJSONObject(i);
                        boolean isDone = habit.getBoolean("d");
                        if (isDone != (pass == 1)) continue;
                        RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.widget_row);
                        int color = Color.parseColor(habit.optString("c", "#19a35b"));
                        row.setTextViewText(R.id.row_mark, isDone ? "\u25cf" : "\u25cb");
                        row.setTextColor(R.id.row_mark, color);
                        row.setTextViewText(R.id.row_title, habit.getString("t"));
                        row.setTextViewText(R.id.row_streak, String.valueOf(habit.getInt("s")));
                        row.setTextColor(R.id.row_streak, color);
                        views.addView(R.id.widget_rows, row);
                        shown++;
                    }
                }
                if (list.length() > shown) title += "  (+" + (list.length() - shown) + " more)";
            }
        } catch (Exception e) {
            message = "Open the app to refresh";
        }

        views.setTextViewText(R.id.widget_title, title);
        views.setViewVisibility(R.id.widget_message, message == null ? View.GONE : View.VISIBLE);
        if (message != null) views.setTextViewText(R.id.widget_message, message);

        Intent open = new Intent(context, MainActivity.class);
        views.setOnClickPendingIntent(R.id.widget_root,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(id, views);
    }
}
