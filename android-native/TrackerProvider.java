package app.michel.x;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.List;

/**
 * Отдаёт трекеру привычек (PixelHabit) числа за день. Только чтение, только для приложения трекера.
 * Протокол: content://<authority>/info | /metrics | /daily?since=YYYY-MM-DD
 * Отдаются только два числа в день: минуты в студии и число ответов.
 */
public class TrackerProvider extends ContentProvider {
    private static final String TRACKER_PACKAGE = "app.pixelhabit";

    @Override
    public boolean onCreate() { return true; }

    private boolean allowed() {
        String who = getCallingPackage();
        Context c = getContext();
        return who != null && (who.equals(TRACKER_PACKAGE) || (c != null && who.equals(c.getPackageName())));
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        Context ctx = getContext();
        if (ctx == null) return null;
        if (!allowed()) return new MatrixCursor(new String[]{"denied"});
        List<String> seg = uri.getPathSegments();
        String what = seg.isEmpty() ? "" : seg.get(0);
        if (what.equals("info")) {
            MatrixCursor c = new MatrixCursor(new String[]{"name"});
            c.addRow(new Object[]{"Michel X"});
            return c;
        }
        if (what.equals("metrics")) {
            MatrixCursor c = new MatrixCursor(new String[]{"key", "title", "unit", "goal", "target", "icon", "keywords"});
            String kw = "музык,michel,мишель,сольфедж,пианино,фортепиано";
            c.addRow(new Object[]{"done", "Музыка: занятие засчитано", "раз", "at_least", "1", "check", kw});
            c.addRow(new Object[]{"lessons", "Музыка: уроки", "урок", "at_least", "1", "study", kw});
            c.addRow(new Object[]{"lab", "Музыка: студия", "мин", "at_least", "15", "music", kw});
            c.addRow(new Object[]{"answers", "Музыка: тренажёр", "ответов", "at_least", "30", "study", kw});
            return c;
        }
        if (what.equals("daily")) {
            MatrixCursor c = new MatrixCursor(new String[]{"day", "key", "value"});
            String since = uri.getQueryParameter("since");
            if (since == null) since = "";
            String raw = ctx.getSharedPreferences("tracker", Context.MODE_PRIVATE).getString("days", null);
            if (raw == null) return c;
            try {
                JSONObject o = new JSONObject(raw);
                Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    String day = it.next();
                    if (!since.isEmpty() && day.compareTo(since) < 0) continue;
                    JSONObject d = o.optJSONObject(day);
                    if (d == null) continue;
                    int lab = d.optInt("lab", 0);
                    int a = d.optInt("a", 0);
                    if (lab > 0) c.addRow(new Object[]{day, "lab", String.valueOf(lab)});
                    if (a > 0) c.addRow(new Object[]{day, "answers", String.valueOf(a)});
                    int lesson = d.optInt("lesson", 0);
                    if (lesson > 0) c.addRow(new Object[]{day, "lessons", String.valueOf(lesson)});
                    if (lesson > 0 || d.optInt("mission", 0) > 0 || a >= 30 || lab >= 15) c.addRow(new Object[]{day, "done", "1"});
                }
            } catch (Exception e) { /* пустой ответ */ }
            return c;
        }
        return null;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
