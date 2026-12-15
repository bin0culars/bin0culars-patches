package app.bin0culars.extension.reddit;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteStatement;
import app.bin0culars.extension.reddit.settings.BinocularsMods;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class ViewedPosts {

    private static final String PREF_KEY = "hide_viewed_posts";
    private static final String CHOICE_OPENED = "opened";
    private static final String CHOICE_SEEN = "seen";
    private static final String DB_NAME = "bin0culars_viewed_posts.db";
    private static final String TABLE_VIEWED = "viewed";
    private static final int MAX_ROWS = 10000;
    private static final int CHUNK_SIZE = 500;
    private static final long QUERY_TIMEOUT_SECONDS = 1L;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "bin0culars-viewed-posts");
        thread.setDaemon(true);
        return thread;
    });

    private static SQLiteDatabase database;
    private static boolean pruned;

    private ViewedPosts() {
    }

    private static final class DbHelper extends SQLiteOpenHelper {
        DbHelper(Context context) {
            super(context, DB_NAME, null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS viewed (id TEXT PRIMARY KEY, opened INTEGER NOT NULL, time INTEGER NOT NULL)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        }
    }

    private static SQLiteDatabase getDatabase() {
        if (database == null) {
            Context context = ContentTypeFilterPatch.getApplicationContext();
            if (context == null) {
                return null;
            }
            database = new DbHelper(context).getWritableDatabase();
        }
        if (!pruned) {
            pruned = true;
            database.execSQL(
                    "DELETE FROM viewed WHERE id NOT IN (SELECT id FROM viewed ORDER BY time DESC LIMIT " + MAX_ROWS + ")");
        }
        return database;
    }

    static String normaliseId(String id) {
        if (id == null) {
            return null;
        }
        return id.startsWith("t3_") ? id.substring(3) : id;
    }

    public static void onOpened(String id) {
        try {
            // Suspended coroutine re-entry passes null for the post id.
            if (id == null || id.isEmpty() || !isActive()) {
                return;
            }
            String norm = normaliseId(id);
            if (norm == null || norm.isEmpty()) {
                return;
            }
            long now = System.currentTimeMillis();
            EXECUTOR.execute(() -> writeOpened(norm, now));
        } catch (Throwable ignored) {
        }
    }

    public static void onSeen(List<?> ids) {
        try {
            // Suspended coroutine re-entry passes null for the id list.
            if (ids == null || ids.isEmpty() || !CHOICE_SEEN.equals(BinocularsMods.getChoice(PREF_KEY))) {
                return;
            }
            List<String> copy = new ArrayList<>(ids.size());
            for (Object item : ids) {
                if (item instanceof String) {
                    String norm = normaliseId((String) item);
                    if (norm != null && !norm.isEmpty()) {
                        copy.add(norm);
                    }
                }
            }
            if (copy.isEmpty()) {
                return;
            }
            long now = System.currentTimeMillis();
            EXECUTOR.execute(() -> writeSeen(copy, now));
        } catch (Throwable ignored) {
        }
    }

    static Set<String> findViewed(List<String> ids) {
        try {
            if (ids == null || ids.isEmpty()) {
                return Collections.emptySet();
            }
            String choice = BinocularsMods.getChoice(PREF_KEY);
            boolean openedOnly = CHOICE_OPENED.equals(choice);
            if (!openedOnly && !CHOICE_SEEN.equals(choice)) {
                return Collections.emptySet();
            }
            Future<Set<String>> future = EXECUTOR.submit(() -> queryViewed(ids, openedOnly));
            try {
                return future.get(QUERY_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                future.cancel(false);
                return Collections.emptySet();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Collections.emptySet();
        } catch (Throwable ignored) {
            return Collections.emptySet();
        }
    }

    static void clear() {
        try {
            EXECUTOR.execute(() -> {
                try {
                    SQLiteDatabase db = getDatabase();
                    if (db != null) {
                        db.delete(TABLE_VIEWED, null, null);
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    static boolean isActive() {
        try {
            String choice = BinocularsMods.getChoice(PREF_KEY);
            return CHOICE_OPENED.equals(choice) || CHOICE_SEEN.equals(choice);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void writeOpened(String id, long time) {
        try {
            SQLiteDatabase db = getDatabase();
            if (db == null) {
                return;
            }
            try (SQLiteStatement stmt = db.compileStatement(
                    "INSERT OR REPLACE INTO viewed (id, opened, time) VALUES (?, 1, ?)")) {
                stmt.bindString(1, id);
                stmt.bindLong(2, time);
                stmt.executeInsert();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void writeSeen(List<String> ids, long time) {
        try {
            SQLiteDatabase db = getDatabase();
            if (db == null) {
                return;
            }
            db.beginTransaction();
            try (SQLiteStatement insertIgnore = db.compileStatement(
                    "INSERT OR IGNORE INTO viewed (id, opened, time) VALUES (?, 0, ?)");
                 SQLiteStatement updateTime = db.compileStatement(
                         "UPDATE viewed SET time = ? WHERE id = ?")) {
                for (String id : ids) {
                    insertIgnore.bindString(1, id);
                    insertIgnore.bindLong(2, time);
                    insertIgnore.executeInsert();

                    updateTime.bindLong(1, time);
                    updateTime.bindString(2, id);
                    updateTime.executeUpdateDelete();
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (Throwable ignored) {
        }
    }

    private static Set<String> queryViewed(List<String> ids, boolean openedOnly) {
        SQLiteDatabase db = getDatabase();
        if (db == null) {
            return Collections.emptySet();
        }
        Set<String> found = new HashSet<>();
        int total = ids.size();
        for (int start = 0; start < total; start += CHUNK_SIZE) {
            int end = Math.min(start + CHUNK_SIZE, total);
            List<String> chunk = ids.subList(start, end);
            StringBuilder sql = new StringBuilder("SELECT id FROM viewed WHERE id IN (");
            for (int i = 0; i < chunk.size(); i++) {
                if (i > 0) {
                    sql.append(',');
                }
                sql.append('?');
            }
            sql.append(')');
            if (openedOnly) {
                sql.append(" AND opened = 1");
            }
            String[] args = chunk.toArray(new String[0]);
            try (Cursor cursor = db.rawQuery(sql.toString(), args)) {
                while (cursor.moveToNext()) {
                    found.add(cursor.getString(0));
                }
            }
        }
        return found;
    }
}
