package com.lyrnox.blog.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** 本地文章库：离线写作 + 同步队列。 */
public class ArticleDb extends SQLiteOpenHelper {

    private static final String DB = "blog.db";
    private static final int VERSION = 1;

    public static class Row {
        public String slug;
        public String content;
        public String sha;      // 服务端最新 sha（null = 从未上传过）
        public boolean dirty;   // 本地有改动待上传
        public boolean deleted; // 本地删除待同步（tombstone）
        public long updatedAt;
    }

    public ArticleDb(Context context) {
        super(context, DB, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE articles (" +
                "slug TEXT PRIMARY KEY," +
                "content TEXT NOT NULL," +
                "sha TEXT," +
                "dirty INTEGER NOT NULL DEFAULT 0," +
                "deleted INTEGER NOT NULL DEFAULT 0," +
                "updated_at INTEGER NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    private static Row fromCursor(Cursor c) {
        Row r = new Row();
        r.slug = c.getString(0);
        r.content = c.getString(1);
        r.sha = c.isNull(2) ? null : c.getString(2);
        r.dirty = c.getInt(3) == 1;
        r.deleted = c.getInt(4) == 1;
        r.updatedAt = c.getLong(5);
        return r;
    }

    public List<Row> getAll() {
        List<Row> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT slug,content,sha,dirty,deleted,updated_at FROM articles ORDER BY updated_at DESC", null)) {
            while (c.moveToNext()) list.add(fromCursor(c));
        }
        return list;
    }

    public Row get(String slug) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT slug,content,sha,dirty,deleted,updated_at FROM articles WHERE slug=?",
                new String[]{slug})) {
            if (c.moveToFirst()) return fromCursor(c);
        }
        return null;
    }

    public boolean exists(String slug) {
        return get(slug) != null;
    }

    public boolean hasDirty() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT 1 FROM articles WHERE dirty=1 LIMIT 1", null)) {
            return c.moveToFirst();
        }
    }

    /** 本地保存（新增或编辑），标记为待上传。 */
    public void saveLocal(String slug, String content) {
        ContentValues v = new ContentValues();
        v.put("slug", slug);
        v.put("content", content);
        v.put("dirty", 1);
        v.put("deleted", 0);
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("articles", null, v,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** 本地删除：有 sha 的留 tombstone 等同步；从未上传的直接删行。 */
    public void markDeleted(String slug) {
        Row r = get(slug);
        if (r == null) return;
        if (r.sha == null) {
            getWritableDatabase().delete("articles", "slug=?", new String[]{slug});
        } else {
            ContentValues v = new ContentValues();
            v.put("dirty", 1);
            v.put("deleted", 1);
            v.put("updated_at", System.currentTimeMillis());
            getWritableDatabase().update("articles", v, "slug=?", new String[]{slug});
        }
    }

    public void markClean(String slug, String newSha, String content) {
        ContentValues v = new ContentValues();
        v.put("sha", newSha);
        if (content != null) v.put("content", content);
        v.put("dirty", 0);
        v.put("deleted", 0);
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("articles", v, "slug=?", new String[]{slug});
    }

    public void insertClean(String slug, String sha, String content) {
        ContentValues v = new ContentValues();
        v.put("slug", slug);
        v.put("content", content);
        v.put("sha", sha);
        v.put("dirty", 0);
        v.put("deleted", 0);
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("articles", null, v,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void deleteRow(String slug) {
        getWritableDatabase().delete("articles", "slug=?", new String[]{slug});
    }
}
