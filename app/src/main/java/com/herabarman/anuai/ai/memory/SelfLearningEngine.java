package com.herabarman.anuai.ai.memory;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SelfLearningEngine extends SQLiteOpenHelper {

    private static final String DB_NAME = "anu_memory.db";
    private static final int DB_VERSION = 2;

    public static class SkillItem {
        public final int id;
        public final String triggerPhrase;
        public final String actionScript;
        public final String replyText;
        public final int usageCount;

        public SkillItem(int id, String triggerPhrase, String actionScript, String replyText, int usageCount) {
            this.id = id;
            this.triggerPhrase = triggerPhrase;
            this.actionScript = actionScript;
            this.replyText = replyText;
            this.usageCount = usageCount;
        }
    }

    public static class MemoryItem {
        public final int id;
        public final String fact;
        public final long createdAt;

        public MemoryItem(int id, String fact, long createdAt) {
            this.id = id;
            this.fact = fact;
            this.createdAt = createdAt;
        }
    }

    public SelfLearningEngine(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE learned_skills (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "trigger_phrase TEXT UNIQUE," +
                "action_script TEXT," +
                "reply_text TEXT," +
                "usage_count INTEGER DEFAULT 1)");

        db.execSQL("CREATE TABLE memories (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "fact TEXT," +
                "created_at INTEGER)");

        db.execSQL("CREATE TABLE command_logs (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "command_text TEXT," +
                "reply_text TEXT," +
                "created_at INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS command_logs (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "command_text TEXT," +
                    "reply_text TEXT," +
                    "created_at INTEGER)");
        }
    }

    public void teachSkill(String triggerPhrase, String actionScript, String replyText) {
        if (triggerPhrase == null || triggerPhrase.trim().isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("trigger_phrase", triggerPhrase.toLowerCase(Locale.ROOT).trim());
        cv.put("action_script", actionScript == null ? "" : actionScript.trim());
        cv.put("reply_text", (replyText == null || replyText.trim().isEmpty()) ? "ঠিক আছে, কাজটি সম্পন্ন করেছি।" : replyText.trim());
        db.insertWithOnConflict("learned_skills", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public String[] findLearnedSkill(String spoken) {
        if (spoken == null) return null;
        SQLiteDatabase db = getReadableDatabase();
        String lower = spoken.toLowerCase(Locale.ROOT).trim();

        try (Cursor c = db.rawQuery(
                "SELECT id, trigger_phrase, action_script, reply_text FROM learned_skills ORDER BY LENGTH(trigger_phrase) DESC",
                null)) {
            while (c.moveToNext()) {
                String trigger = c.getString(1);
                if (lower.contains(trigger)) {
                    int id = c.getInt(0);
                    db.execSQL("UPDATE learned_skills SET usage_count = usage_count + 1 WHERE id = ?", new Object[]{id});
                    return new String[]{c.getString(2), c.getString(3)};
                }
            }
        }
        return null;
    }

    public List<SkillItem> getAllSkills() {
        List<SkillItem> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, trigger_phrase, action_script, reply_text, usage_count FROM learned_skills ORDER BY usage_count DESC, id DESC",
                null)) {
            while (c.moveToNext()) {
                list.add(new SkillItem(c.getInt(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4)));
            }
        }
        return list;
    }

    public void deleteSkill(int id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("learned_skills", "id = ?", new String[]{String.valueOf(id)});
    }

    public void rememberFact(String fact) {
        if (fact == null || fact.trim().isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("fact", fact.trim());
        cv.put("created_at", System.currentTimeMillis());
        db.insert("memories", null, cv);
    }

    public List<String> getRecentMemories(int limit) {
        List<String> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT fact FROM memories ORDER BY id DESC LIMIT " + limit, null)) {
            while (c.moveToNext()) {
                list.add(c.getString(0));
            }
        }
        return list;
    }

    public List<MemoryItem> getAllMemories() {
        List<MemoryItem> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, fact, created_at FROM memories ORDER BY id DESC", null)) {
            while (c.moveToNext()) {
                list.add(new MemoryItem(c.getInt(0), c.getString(1), c.getLong(2)));
            }
        }
        return list;
    }

    public void deleteMemory(int id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("memories", "id = ?", new String[]{String.valueOf(id)});
    }

    public void logInteraction(String commandText, String replyText) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("command_text", commandText);
        cv.put("reply_text", replyText);
        cv.put("created_at", System.currentTimeMillis());
        db.insert("command_logs", null, cv);
    }
}
