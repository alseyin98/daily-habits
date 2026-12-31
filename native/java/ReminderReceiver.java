package com.ali.dailyhabits;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.service.notification.StatusBarNotification;

import androidx.core.app.NotificationCompat;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Reminders. The app works out the next 30 days and stores them; one alarm is set for the nearest,
 * and each alarm sets the next. Also runs after a restart, an app update or a clock change,
 * because Android forgets alarms then.
 */
public class ReminderReceiver extends BroadcastReceiver {
    static final String FIRE = "com.ali.dailyhabits.REMIND";
    static final String DONE = "com.ali.dailyhabits.REMIND_DONE";
    private static final String CHANNEL = "reminders";
    private static final String LIST = "reminders";
    /** everything up to this moment was shown (or was too old to show) */
    private static final String SHOWN = "remindersShown";
    /** a reminder missed while the phone was off is still shown within this time */
    private static final long LATE_MS = 60 * 60 * 1000L;
    private static final int NOTE = 1;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (DONE.equals(intent.getAction())) {
            String id = intent.getStringExtra("id");
            String day = intent.getStringExtra("k");
            if (id == null || day == null) return;
            // the same as a tick on the widget: kept until the app reads it
            new HabitsWidget().onReceive(context, new Intent(context, HabitsWidget.class).setAction(HabitsWidget.TAP)
                    .putExtra("id", id).putExtra("k", day).putExtra("v", true).putExtra("m", false));
            NotificationManager notes = notes(context);
            if (notes != null) notes.cancel(tag(day, id), NOTE);
            return;
        }
        synchronized (ReminderReceiver.class) {
            show(context);
            schedule(context);
        }
    }

    /** Stores the new list from the app and sets the alarm. */
    static void store(Context context, String data) {
        synchronized (ReminderReceiver.class) {
            HabitsWidget.prefs(context).edit().putString(LIST, data).apply();
            schedule(context);
        }
    }

    private static NotificationManager notes(Context context) {
        return (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private static String tag(String day, String id) {
        return "rem:" + day + ":" + id;
    }

    private static JSONObject data(Context context) {
        try {
            return new JSONObject(HabitsWidget.prefs(context).getString(LIST, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static long shown(SharedPreferences prefs, long now) {
        // if the clock was moved back, start again from now
        return Math.min(prefs.getLong(SHOWN, 0), now);
    }

    private static void show(Context context) {
        SharedPreferences prefs = HabitsWidget.prefs(context);
        long now = System.currentTimeMillis();
        long last = shown(prefs, now);
        JSONObject data = data(context);
        JSONArray list = data.optJSONArray("list");
        prefs.edit().putLong(SHOWN, now).apply();
        NotificationManager notes = notes(context);
        if (list == null || notes == null) return;
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) continue;
            long at = item.optLong("at");
            if (at <= last || at > now || now - at > LATE_MS || settled(context, item)) continue;
            try {
                note(context, notes, data, item, at);
            } catch (Exception ignored) {
                // one bad entry must not stop the others
            }
        }
    }

    /** Done, missed or paused today: nothing to remind of. */
    private static boolean settled(Context context, JSONObject item) {
        if (!HabitsWidget.today().equals(item.optString("k"))) return false;
        for (JSONObject now : HabitsWidget.items(context)) {
            if (now.optString("id").equals(item.optString("id"))) {
                return now.optBoolean("d") || now.optBoolean("m") || now.optBoolean("p");
            }
        }
        return false;
    }

    private static void note(Context context, NotificationManager notes, JSONObject data, JSONObject item, long at) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notes.createNotificationChannel(new NotificationChannel(CHANNEL, data.optString("ch", "Reminders"),
                    NotificationManager.IMPORTANCE_HIGH));
        }
        String id = item.optString("id");
        String day = item.optString("k");
        PendingIntent open = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder note = new NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reminder)
                .setColor(0xFF00897B)
                .setContentTitle(item.optString("t"))
                .setContentText(item.optString("b"))
                .setWhen(at)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_SOUND | Notification.DEFAULT_LIGHTS)
                .setContentIntent(open);
        if (item.optBoolean("one")) {
            // the address makes each button its own; without it every button would tick the same item
            Intent done = new Intent(context, ReminderReceiver.class).setAction(DONE)
                    .setData(Uri.parse("remind:" + Uri.encode(day + "/" + id)))
                    .putExtra("id", id).putExtra("k", day);
            note.addAction(0, "\u2713 " + data.optString("done", "Done"), PendingIntent.getBroadcast(context, 10, done,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        notes.notify(tag(day, id), NOTE, note.build());
    }

    /** One alarm, for the nearest reminder that has not been shown. */
    private static void schedule(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        long now = System.currentTimeMillis();
        long last = shown(HabitsWidget.prefs(context), now);
        JSONArray list = data(context).optJSONArray("list");
        long next = 0;
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            long at = item == null ? 0 : item.optLong("at");
            if (at > last && at > now - LATE_MS && (next == 0 || at < next)) next = at;
        }
        PendingIntent fire = PendingIntent.getBroadcast(context, 9,
                new Intent(context, ReminderReceiver.class).setAction(FIRE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (next == 0) {
            alarms.cancel(fire);
            return;
        }
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, fire);
                return;
            }
        } catch (SecurityException ignored) {
            // exact alarms are not allowed: a few minutes late is better than never
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, fire);
    }

    /** Takes away today's reminders of items ticked in the app or on the widget. */
    static void clearSettled(Context context) {
        try {
            NotificationManager notes = notes(context);
            if (notes == null) return;
            String start = tag(HabitsWidget.today(), "");
            for (StatusBarNotification shown : notes.getActiveNotifications()) {
                String tag = shown.getTag();
                if (tag == null || !tag.startsWith(start)) continue;
                JSONObject item = new JSONObject().put("id", tag.substring(start.length())).put("k", HabitsWidget.today());
                if (settled(context, item)) notes.cancel(tag, NOTE);
            }
        } catch (Exception ignored) {
            // the reminder can still be swiped away
        }
    }
}
