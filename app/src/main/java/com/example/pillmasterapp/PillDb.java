package com.example.pillmasterapp;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 앱에 넣어 둔 식약처 알약 자료(assets/pills.db). 느릴 수 있어 화면 스레드에서 부르지 않는다. */
class PillDb {

    // assets/pills.db를 새 자료로 바꾸면 번호를 올린다
    private static final String FILE = "pills_v3.db";
    static final int LIMIT = 100;

    private static SQLiteDatabase db;
    private static List<PillMatcher.Pill> looks;

    private static synchronized SQLiteDatabase open(Context context) throws IOException {
        if (db != null) return db;

        File file = context.getDatabasePath(FILE);
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            // 복사하다 꺼져도 반쪽 파일을 쓰지 않도록 다 복사한 뒤 이름을 바꾼다
            File temp = new File(file.getPath() + ".tmp");
            try (InputStream in = context.getAssets().open("pills.db");
                 OutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                out.close();
                if (!temp.renameTo(file)) throw new IOException("알약 자료 복사 실패");
            } finally {
                temp.delete(); // 실패했을 때만 남아 있음
            }
            for (String old : new String[]{"pills_v1.db", "pills_v2.db"}) context.deleteDatabase(old); // 예전 자료
        }
        db = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY);
        return db;
    }

    // 같은 뜻인데 다르게 적는 말. 차례대로 바꾸며, 흔히 쓰는 이름과 등록된 이름이 다른 약도 찾게 함
    private static final String[][] SAME = {{" ", ""}, {"그람", "그램"}, {"밀리그램", "mg"}, {"㎎", "mg"},
            {"밀리리터", "ml"}, {"㎖", "ml"}, {"쎄레브", "세레브"}, {"푸로작", "프로작"}};

    static String simple(String name) {
        name = name.toLowerCase(Locale.ROOT);
        for (String[] pair : SAME) name = name.replace(pair[0], pair[1]);
        return name;
    }

    /** simple과 같은 일을 하는 SQL */
    private static String simpleSql() {
        String sql = "LOWER(name)";
        for (String[] pair : SAME) sql = "REPLACE(" + sql + ",'" + pair[0] + "','" + pair[1] + "')";
        return sql;
    }

    private static String like(String word) {
        return word.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    /** 이름에 검색어의 낱말이 모두 들어간 약. 검색어로 시작하는 이름부터. 번호, 이름, 사진, 회사만 채운다 */
    static List<Pill> searchByName(Context context, String query) throws IOException {
        StringBuilder where = new StringBuilder();
        List<String> values = new ArrayList<>();
        for (String word : query.trim().split("\\s+")) {
            // "쎄레"처럼 바꿀 말의 일부만 적었을 때를 위해 원래 이름도 봄
            where.append(where.length() == 0 ? "" : " AND ")
                    .append("(simple LIKE ? ESCAPE '!' OR name LIKE ? ESCAPE '!')");
            values.add("%" + like(simple(word)));
            values.add("%" + like(word));
        }
        values.add(like(simple(query)));
        List<Pill> pills = new ArrayList<>();
        try (Cursor c = open(context).rawQuery("SELECT item_seq, name, image_url, company FROM (SELECT item_seq, name,"
                + " image_url, company, " + simpleSql() + " AS simple FROM items) WHERE " + where + " GROUP BY item_seq"
                + " ORDER BY simple LIKE ? ESCAPE '!' DESC, name LIMIT " + LIMIT, values.toArray(new String[0]))) {
            while (c.moveToNext()) {
                Pill p = new Pill();
                p.id = c.getLong(0);
                p.name = c.getString(1);
                p.imageUrl = c.getString(2);
                p.company = c.getString(3);
                pills.add(p);
            }
        }
        return pills;
    }

    /** 모든 약의 번호, 이름, 회사 */
    static List<Pill> all(Context context) throws IOException {
        List<Pill> pills = new ArrayList<>();
        try (Cursor c = open(context).rawQuery("SELECT item_seq, name, company FROM items GROUP BY item_seq ORDER BY name", null)) {
            while (c.moveToNext()) {
                Pill p = new Pill();
                p.id = c.getLong(0);
                p.name = c.getString(1);
                p.company = c.getString(2);
                pills.add(p);
            }
        }
        return pills;
    }

    /** 모양으로 찾은 약의 번호. 비슷한 순서 */
    static class LookResult {
        final List<String> ids = new ArrayList<>();
        /** 맨 앞에서부터 똑같이 가장 비슷한 약의 수 */
        int best;
    }

    /** 글자, 모양, 색이 비슷한 약 모두 */
    static LookResult searchByLook(Context context, String front, String back,
                                   String shape, String color, String twoColors) throws IOException {
        LookResult result = new LookResult();
        Set<String> ids = new LinkedHashSet<>(); // 모양이 여럿인 약은 한 번만
        double top = 0;
        for (PillMatcher.Match match : PillMatcher.find(looks(context), front, back, shape, color, twoColors,
                Integer.MAX_VALUE)) {
            if (ids.isEmpty()) top = match.score;
            ids.add(match.pill.itemSeq);
            if (match.score == top) result.best = ids.size();
        }
        result.ids.addAll(ids);
        return result;
    }

    /** 사진과 비슷한 약의 번호. 비슷한 순서. wrong은 틀렸다고 지운 글자로, 없으면 "" */
    static ArrayList<String> searchByPhoto(Context context, PhotoScore score, String wrong) throws IOException {
        return new ArrayList<>(score.rank(looks(context), wrong, 100));
    }

    static List<Pill> findAll(Context context, List<String> ids) throws IOException {
        List<Pill> pills = new ArrayList<>();
        for (String id : ids) pills.add(find(context, Long.parseLong(id)));
        return pills;
    }

    /** 자료에 있는 글자인지. PillMatcher.hasPrint 참고 */
    static boolean hasPrint(Context context, String text) throws IOException {
        return PillMatcher.hasPrint(looks(context), text);
    }

    /** 처음 찾을 때 오래 걸리지 않게 미리 읽어 둔다 */
    static void preload(Context context) {
        new Thread(() -> {
            try {
                looks(context);
            } catch (Exception e) {
                Log.e("PillDb", "알약 자료 읽기 실패", e);
            }
        }).start();
    }

    private static synchronized List<PillMatcher.Pill> looks(Context context) throws IOException {
        if (looks != null) return looks;
        List<PillMatcher.Pill> all = new ArrayList<>();
        try (Cursor c = open(context).rawQuery("SELECT item_seq, name, print_front, print_back,"
                + " shape, color1, color2 FROM pills WHERE shape IS NOT NULL", null)) {
            while (c.moveToNext()) {
                all.add(new PillMatcher.Pill(c.getString(0), c.getString(1), c.getString(2),
                        c.getString(3), c.getString(4), c.getString(5), c.getString(6)));
            }
        }
        looks = all;
        return looks;
    }

    /** 없으면 null */
    static Pill find(Context context, long id) throws IOException {
        return first(context, "item_seq = ?", String.valueOf(id));
    }

    /** 없으면 null. 이름이 같은 약이 여럿이면 다른 약의 설명을 보여 주지 않도록 null */
    static Pill findByName(Context context, String name) throws IOException {
        try (Cursor c = open(context).rawQuery(
                "SELECT DISTINCT item_seq FROM pills WHERE name = ? LIMIT 2", new String[]{name})) {
            return c.getCount() == 1 && c.moveToFirst() ? find(context, c.getLong(0)) : null;
        }
    }

    private static Pill first(Context context, String where, String value) throws IOException {
        try (Cursor c = open(context).rawQuery(
                "SELECT * FROM pills WHERE " + where + " LIMIT 1", new String[]{value})) {
            return c.moveToFirst() ? read(c) : null;
        }
    }

    private static Pill read(Cursor c) {
        Pill p = new Pill();
        p.id = c.getLong(c.getColumnIndexOrThrow("item_seq"));
        p.name = text(c, "name");
        p.company = text(c, "company");
        p.imageUrl = text(c, "image_url");
        p.rxType = text(c, "rx_type");
        p.effect = text(c, "effect");
        p.howToUse = text(c, "how_to_use");
        p.warning = text(c, "warning");
        p.caution = text(c, "caution");
        p.interaction = text(c, "interaction");
        p.sideEffect = text(c, "side_effect");
        p.storage = text(c, "storage");
        return p;
    }

    private static String text(Cursor c, String column) {
        return c.getString(c.getColumnIndexOrThrow(column));
    }
}
