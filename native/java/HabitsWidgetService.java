package com.ali.dailyhabits;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Fills the widget's scrolling list: unfinished first, then a "Completed" header that folds open. */
public class HabitsWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    /** One accent, as in the app. These read well on both the light and the dark widget. */
    private static final int ACCENT = 0xFF159082;
    private static final int QUIET = 0xFF8A9A96;

    private static final class Factory implements RemoteViewsFactory {
        private final Context context;
        /** a row is an item or a folding header: {"head": pref, "title": text} */
        private final List<JSONObject> rows = new ArrayList<>();
        private String day = "";

        Factory(Context context) {
            this.context = context;
        }

        @Override
        public void onCreate() {
        }

        /** Same order as the app: to do, completed, missed, paused. */
        @Override
        public void onDataSetChanged() {
            List<JSONObject> done = new ArrayList<>();
            List<JSONObject> missed = new ArrayList<>();
            List<JSONObject> paused = new ArrayList<>();
            rows.clear();
            day = HabitsWidget.today();
            for (JSONObject item : HabitsWidget.items(context)) {
                if (item.optBoolean("p")) paused.add(item);
                else if (item.optBoolean("d")) done.add(item);
                else if (item.optBoolean("m")) missed.add(item);
                else rows.add(item);
            }
            section("showDone", "Completed", done);
            section("showMissed", "Missed", missed);
            section("showPaused", "\u23f8 Paused", paused);
        }

        private void section(String pref, String name, List<JSONObject> list) {
            if (list.isEmpty()) return;
            boolean open = HabitsWidget.shows(context, pref);
            try {
                rows.add(new JSONObject().put("head", pref)
                        .put("title", (open ? "\u25be " : "\u25b8 ") + name + " \u00b7 " + list.size()));
            } catch (Exception ignored) {
                return;
            }
            if (open) rows.addAll(list);
        }

        @Override
        public void onDestroy() {
            rows.clear();
        }

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public RemoteViews getViewAt(int position) {
            if (position < 0 || position >= rows.size()) return null;
            JSONObject item = rows.get(position);
            if (item.has("head")) {
                RemoteViews header = new RemoteViews(context.getPackageName(), R.layout.widget_section);
                header.setTextViewText(R.id.section_title, item.optString("title"));
                header.setOnClickFillInIntent(R.id.section_root, new Intent().putExtra("fold", item.optString("head")));
                return header;
            }
            boolean done = item.optBoolean("d");
            int color;
            try {
                color = Color.parseColor(item.optString("c", "#19a35b"));
            } catch (Exception e) {
                color = Color.parseColor("#19a35b");
            }
            RemoteViews row = new RemoteViews(context.getPackageName(), done ? R.layout.widget_row_done : R.layout.widget_row);
            boolean habit = item.optBoolean("h", true);
            // Show one of three fixed pictures. Swapping the picture at run time fails on home screens
            // that build widgets with AppCompat views ("Can't load widget").
            int mark = done ? R.id.mark_check : habit ? R.id.mark_ring : R.id.mark_box;
            for (int id : new int[] {R.id.mark_ring, R.id.mark_box, R.id.mark_check}) {
                row.setViewVisibility(id, id == mark ? View.VISIBLE : View.GONE);
            }
            row.setInt(mark, "setColorFilter", done ? ACCENT : QUIET);
            row.setInt(R.id.row_dot, "setColorFilter", color);
            row.setContentDescription(R.id.row_mark, (done ? "Undo " : "Mark done ") + item.optString("t"));
            row.setTextViewText(R.id.row_title, item.optString("t"));
            int streak = item.optInt("s");
            boolean paused = item.optBoolean("p");
            boolean missed = !done && !paused && item.optBoolean("m");
            row.setTextViewText(R.id.row_streak, paused ? "\u23f8" : habit && streak > 0 ? "\uD83D\uDD25 " + streak : "");
            row.setTextColor(R.id.row_streak, paused ? QUIET : ACCENT);
            if (missed) row.setInt(mark, "setColorFilter", 0xFFD93A3A);
            if (paused) row.setInt(mark, "setColorFilter", QUIET);
            if (!done) {
                // the cross marks it missed; on a missed row the arrow puts it back
                row.setViewVisibility(R.id.row_miss, paused ? View.GONE : View.VISIBLE);
                row.setTextViewText(R.id.row_miss, missed ? "\u21ba" : "\u2715");
                row.setTextViewTextSize(R.id.row_miss, TypedValue.COMPLEX_UNIT_SP, missed ? 24 : 17);
                row.setContentDescription(R.id.row_miss, (missed ? "Back to To do " : "Mark as missed ") + item.optString("t"));
                row.setOnClickFillInIntent(R.id.row_miss, new Intent()
                        .putExtra("id", item.optString("id"))
                        .putExtra("k", day)
                        .putExtra("v", false)
                        .putExtra("m", !missed));
            }
            // only the buttons act: a tap on the name does nothing. A paused habit can't be ticked.
            if (!paused) {
                Intent tick = new Intent()
                        .putExtra("id", item.optString("id"))
                        .putExtra("k", day)
                        .putExtra("v", !done);
                if (!done) tick.putExtra("m", false);
                row.setOnClickFillInIntent(R.id.row_mark, tick);
            } else {
                row.setOnClickFillInIntent(R.id.row_mark, new Intent());
            }
            return row;
        }

        @Override
        public RemoteViews getLoadingView() {
            return null;
        }

        @Override
        public int getViewTypeCount() {
            return 3;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public boolean hasStableIds() {
            return false;
        }
    }
}
