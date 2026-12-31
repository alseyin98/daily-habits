package com.ali.dailyhabits;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.activity.OnBackPressedCallback;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Saves the backup file, feeds the home screen widgets and hands over the reminders. */
@CapacitorPlugin(name = "DailyNative", permissions = {
        @Permission(alias = "notify", strings = { "android.permission.POST_NOTIFICATIONS" })
})
public class DailyNativePlugin extends Plugin {

    /** Back closes what is open in the page, then returns to the first screen, and only then leaves the app. */
    @Override
    public void load() {
        getActivity().runOnUiThread(() -> getActivity().getOnBackPressedDispatcher().addCallback(getActivity(),
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        getBridge().getWebView().evaluateJavascript("!!(window.hBack&&window.hBack())", handled -> {
                            if (!"true".equals(handled)) getActivity().moveTaskToBack(true);
                        });
                    }
                }));
    }

    /** Opens a download link of this app's own releases in the phone's browser. */
    @PluginMethod
    public void openUpdate(PluginCall call) {
        String url = call.getString("url");
        if (url == null || !url.startsWith("https://github.com/alseyin98/daily-habits/releases/")) {
            call.reject("not an update link");
            return;
        }
        try {
            getContext().startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    @PluginMethod
    public void saveFile(PluginCall call) {
        String name = call.getString("name");
        String data = call.getString("data");
        if (name == null || data == null || !name.matches("[\\w.-]+")) {
            call.reject("Bad file");
            return;
        }
        Context context = getContext();
        byte[] bytes = data.getBytes(StandardCharsets.UTF_8);
        try {
            String path;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // the phone's Downloads folder: stays there after uninstalling the app
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, name);
                values.put(MediaStore.Downloads.MIME_TYPE, name.endsWith(".csv") ? "text/csv" : "application/json");
                Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IllegalStateException("No file");
                try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                    out.write(bytes);
                }
                path = "Downloads/" + name;
            } else {
                File file = new File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name);
                try (OutputStream out = new FileOutputStream(file)) {
                    out.write(bytes);
                }
                path = file.getAbsolutePath();
            }
            int keep = call.getInt("keep", 0);
            if (keep > 0) prune(context, keep);
            JSObject result = new JSObject();
            result.put("path", path);
            call.resolve(result);
        } catch (Exception e) {
            call.reject("Could not save the file", e);
        }
    }

    private static final String AUTO = "daily-habits-auto_";

    /** Keeps the newest automatic backups and removes older ones (the date is in the name). */
    private void prune(Context context, int keep) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Uri downloads = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                try (Cursor c = context.getContentResolver().query(downloads,
                        new String[] { MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME },
                        MediaStore.Downloads.DISPLAY_NAME + " LIKE ?", new String[] { AUTO + "%" },
                        MediaStore.Downloads.DISPLAY_NAME + " DESC")) {
                    for (int i = 0; c != null && c.moveToNext(); i++) {
                        if (i >= keep && c.getString(1).startsWith(AUTO)) {
                            context.getContentResolver().delete(ContentUris.withAppendedId(downloads, c.getLong(0)), null, null);
                        }
                    }
                }
            } else {
                File[] files = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS).listFiles((dir, n) -> n.startsWith(AUTO));
                if (files == null) return;
                Arrays.sort(files, (a, b) -> b.getName().compareTo(a.getName()));
                for (int i = keep; i < files.length; i++) files[i].delete();
            }
        } catch (Exception ignored) {
            // the backup itself is saved; old files can wait
        }
    }

    @PluginMethod
    public void updateWidget(PluginCall call) {
        String data = call.getString("data");
        if (data == null) {
            call.reject("No data");
            return;
        }
        Context context = getContext();
        synchronized (HabitsWidget.class) {
            SharedPreferences.Editor edit = HabitsWidget.prefs(context).edit().putString("data", data);
            String ack = call.getString("ack");
            if (ack != null) edit.putString("pending", withoutRead(HabitsWidget.pending(context), ack));
            edit.apply();
        }
        HabitsWidget.updateAll(context);
        call.resolve();
    }

    /** Drops the widget ticks the app has applied; newer taps stay. */
    private static String withoutRead(JSONArray waiting, String ack) {
        try {
            JSONArray read = new JSONArray(ack);
            JSONArray left = new JSONArray();
            for (int i = 0; i < waiting.length(); i++) {
                JSONObject p = waiting.getJSONObject(i);
                boolean applied = false;
                for (int j = 0; j < read.length(); j++) {
                    JSONObject r = read.getJSONObject(j);
                    applied |= r.optString("id").equals(p.optString("id")) && r.optString("k").equals(p.optString("k"))
                            && r.optBoolean("v") == p.optBoolean("v") && r.optString("m").equals(p.optString("m"));
                }
                if (!applied) left.put(p);
            }
            return left.toString();
        } catch (Exception e) {
            return waiting.toString();
        }
    }

    /** Ticks made on the widget that the app has not applied yet. */
    @PluginMethod
    public void getPending(PluginCall call) {
        JSObject result = new JSObject();
        result.put("data", HabitsWidget.pending(getContext()).toString());
        call.resolve(result);
    }

    /** The next 30 days of reminders, worked out by the app. */
    @PluginMethod
    public void setReminders(PluginCall call) {
        String data = call.getString("data");
        if (data == null) {
            call.reject("No data");
            return;
        }
        ReminderReceiver.store(getContext(), data);
        call.resolve();
    }

    /** "granted", "prompt" (may be asked) or "denied". */
    @PluginMethod
    public void notifyState(PluginCall call) {
        replyNotify(call);
    }

    /** Android's own question, only when it has not been answered yet. Never opens the settings. */
    @PluginMethod
    public void askNotify(PluginCall call) {
        if ("prompt".equals(notifyNow())) requestPermissionForAlias("notify", call, "notifyAnswered");
        else replyNotify(call);
    }

    @PermissionCallback
    private void notifyAnswered(PluginCall call) {
        replyNotify(call);
    }

    private void replyNotify(PluginCall call) {
        JSObject result = new JSObject();
        result.put("state", notifyNow());
        call.resolve(result);
    }

    private String notifyNow() {
        NotificationManager notes = (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
        if (notes != null && notes.areNotificationsEnabled()) return "granted";
        if (Build.VERSION.SDK_INT < 33) return "denied";
        PermissionState state = getPermissionState("notify");
        return state == PermissionState.PROMPT || state == PermissionState.PROMPT_WITH_RATIONALE ? "prompt" : "denied";
    }

    @PluginMethod
    public void updatePrayer(PluginCall call) {
        String data = call.getString("data");
        if (data == null) {
            call.reject("No data");
            return;
        }
        HabitsWidget.prefs(getContext()).edit().putString("prayer", data).apply();
        PrayerWidget.refresh(getContext());
        call.resolve();
    }

    @PluginMethod
    public void pinPrayerWidget(PluginCall call) {
        Context context = getContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        boolean ok = manager.isRequestPinAppWidgetSupported()
                && manager.requestPinAppWidget(new ComponentName(context, PrayerWidget.class), null, (PendingIntent) null);
        JSObject result = new JSObject();
        result.put("ok", ok);
        call.resolve(result);
    }

    @PluginMethod
    public void pinCombinedWidget(PluginCall call) {
        Context context = getContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        boolean ok = manager.isRequestPinAppWidgetSupported()
                && manager.requestPinAppWidget(new ComponentName(context, CombinedWidget.class), null, (PendingIntent) null);
        JSObject result = new JSObject();
        result.put("ok", ok);
        call.resolve(result);
    }

    @PluginMethod
    public void pinWidget(PluginCall call) {
        Context context = getContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        boolean ok = manager.isRequestPinAppWidgetSupported()
                && manager.requestPinAppWidget(new ComponentName(context, HabitsWidget.class), null, (PendingIntent) null);
        JSObject result = new JSObject();
        result.put("ok", ok);
        call.resolve(result);
    }
}
