package com.ali.dailyhabits;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Puts the real widget on screen with sample data, takes a picture and logs what it shows. */
@RunWith(AndroidJUnit4.class)
public class WidgetShot {
    private static void dump(View v) {
        if (v instanceof TextView && v.isShown()) Log.i("WidgetShot", "text: " + ((TextView) v).getText());
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) dump(((ViewGroup) v).getChildAt(i));
    }

    @Test
    public void shot() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .executeShellCommand("appwidget grantbind --package com.ali.dailyhabits --user 0").close();
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i > 0) items.append(',');
            items.append("{\"id\":\"i").append(i).append("\",\"h\":").append(i % 3 != 0)
                    .append(",\"t\":\"قراءة صفحتين من الكتاب وتمارين الصباح الطويلة جداً ").append(i)
                    .append("\",\"m\":").append(i == 4 || i == 5).append(",\"p\":").append(i == 6).append(",\"d\":").append(i % 4 == 3).append(",\"s\":").append(i).append(",\"c\":\"")
                    .append(i % 5 == 0 ? "" : "#19a35b").append("\"}");
        }
        StringBuilder goals = new StringBuilder();
        for (int i = 0; i < 1; i++) goals.append(i > 0 ? "," : "").append("{\"t\":\"تحدي ").append(i).append("\",\"day\":5,\"done\":4,\"len\":30}");
        String data = "{\"days\":{\"" + today + "\":[" + items + "]},\"ch\":{\"" + today + "\":[" + goals + "]}}";
        context.getSharedPreferences("daily_widget", Context.MODE_PRIVATE).edit().putString("showMissed", today).putString("showPaused", today).commit();

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Thread.sleep(15000); // let the app finish its own first widget update
            context.getSharedPreferences("daily_widget", Context.MODE_PRIVATE).edit().putString("data", data).commit();
            final AppWidgetHostView[] view = new AppWidgetHostView[2];
            scenario.onActivity(activity -> {
                AppWidgetManager manager = AppWidgetManager.getInstance(activity);
                AppWidgetHost host = new AppWidgetHost(activity, 7);
                host.startListening();
                float dp = activity.getResources().getDisplayMetrics().density;
                FrameLayout root = new FrameLayout(activity);
                root.setBackgroundColor(0xff6b7a90);
                Class<?>[] kinds = {PrayerWidget.class, CombinedWidget.class};
                int[] tops = {40, 200}, heights = {135, 690};
                for (int w = 0; w < 2; w++) {
                    int id = host.allocateAppWidgetId();
                    boolean bound = manager.bindAppWidgetIdIfAllowed(id, new ComponentName(activity, kinds[w]));
                    Log.i("WidgetShot", "bound: " + bound);
                    view[w] = host.createView(activity, id, manager.getAppWidgetInfo(id));
                    FrameLayout.LayoutParams size = new FrameLayout.LayoutParams((int) (360 * dp), (int) (heights[w] * dp));
                    size.topMargin = (int) (tops[w] * dp);
                    size.leftMargin = (int) (25 * dp);
                    root.addView(view[w], size);
                }
                activity.setContentView(root);
                HabitsWidget.updateAll(activity);
                PrayerWidget.refresh(activity);
            });
            Thread.sleep(10000);
            scenario.onActivity(activity -> { dump(view[0]); dump(view[1]); });
            Bitmap shot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            try (FileOutputStream out = new FileOutputStream(new File(context.getExternalFilesDir(null), "widget.png"))) {
                shot.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        }
    }
}
