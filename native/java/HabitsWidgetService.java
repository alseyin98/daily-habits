package com.ali.dailyhabits;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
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

    private static final class Factory implements RemoteViewsFactory {
        private final Context context;
        /** null marks the "Completed" header */
        private final List<JSONObject> rows = new ArrayList<>();
        private int doneCount;
        private boolean open;
        private String day = "";

        Factory(Context context) {
            this.context = context;
        }

        @Override
        public void onCreate() {
        }

        @Override
        public void onDataSetChanged() {
            List<JSONObject> done = new ArrayList<>();
            rows.clear();
            day = HabitsWidget.today();
            for (JSONObject item : HabitsWidget.items(context)) {
                if (item.optBoolean("d")) done.add(item);
                else rows.add(item);
            }
            doneCount = done.size();
            open = HabitsWidget.showDone(context);
            if (doneCount > 0) {
                rows.add(null);
                if (open) rows.addAll(done);
            }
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
            if (item == null) {
                RemoteViews header = new RemoteViews(context.getPackageName(), R.layout.widget_section);
                header.setTextViewText(R.id.section_title, (open ? "\u25be " : "\u25b8 ") + "Completed \u00b7 " + doneCount);
                header.setOnClickFillInIntent(R.id.section_root, new Intent().putExtra("fold", true));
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
            row.setInt(mark, "setColorFilter", color);
            row.setContentDescription(R.id.row_mark, (done ? "Undo " : "Mark done ") + item.optString("t"));
            row.setTextViewText(R.id.row_title, item.optString("t"));
            int streak = item.optInt("s");
            row.setTextViewText(R.id.row_streak, habit && streak > 0 ? "\uD83D\uDD25 " + streak : "");
            row.setTextColor(R.id.row_streak, color);
            // only the circle ticks: a tap on the name does nothing
            row.setOnClickFillInIntent(R.id.row_mark, new Intent()
                    .putExtra("id", item.optString("id"))
                    .putExtra("k", day)
                    .putExtra("v", !done));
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
