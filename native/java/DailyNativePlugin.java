package com.ali.dailyhabits;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Saves the backup file and feeds the home screen widget. No extra permissions. */
@CapacitorPlugin(name = "DailyNative")
public class DailyNativePlugin extends Plugin {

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
                values.put(MediaStore.Downloads.MIME_TYPE, "application/json");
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
        context.getSharedPreferences(HabitsWidget.PREFS, Context.MODE_PRIVATE).edit().putString("data", data).apply();
        HabitsWidget.updateAll(context);
        call.resolve();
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
