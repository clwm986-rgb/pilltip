package com.example.pillmasterapp;

import android.app.Activity;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.text.TextUtils;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * 복용중인 약끼리 식약처 병용금기 자료(assets/dur.db)에 있는지 찾는다.
 * 식약처 품목 자료에는 빠진 약이 있어 성분이 똑같은 약까지 성분끼리 비교한다.
 * 자료에 없다고 안전한 것은 아니므로 "없음"을 안전하다고 표시하지 않는다.
 */
class PillConflict {

    static class Conflict {
        String first, second, reason;
    }

    static class Result {
        final List<Conflict> conflicts = new ArrayList<>();
        final Set<String> unknown = new LinkedHashSet<>(); // 어떤 약인지 몰라 비교하지 못한 것
        final Set<String> missing = new LinkedHashSet<>(); // 성분이 병용금기 자료에 없는 약
        String made = ""; // 자료를 받은 날
        int pills; // 비교하려는 약의 수
        int compared; // 그중 비교할 수 있는 약의 수
        boolean offline; // 계정에 저장된 약을 다 읽지 못함

        /** 비교할 약이 있는데 다 비교하지 못했는지 */
        boolean incomplete() {
            return offline || pills > 1 && !(unknown.isEmpty() && missing.isEmpty());
        }
    }

    interface Callback {
        /** 확인하지 못했으면 null */
        void done(Result result);
    }

    /** 이 휴대폰의 알람과 계정에 저장된 약을 모아 비교 */
    static void check(Activity activity, Callback callback) {
        pills(activity, (pills, offline) -> compare(activity, pills, offline, callback));
    }

    /** 이 휴대폰의 알람과 계정에 저장된 약. 끝나는 날이 지난 약은 뺌. 계정의 약을 다 읽지 못했으면 두 번째 값이 true */
    static void pills(Activity activity, BiConsumer<List<Object[]>, Boolean> done) {
        List<Object[]> pills = new ArrayList<>(); // {번호, 약 이름, 별칭, 알람과 계정에서 같은 저장 번호}
        Set<String> ended = new HashSet<>();
        for (String key : PillAlarm.prefs(activity).getAll().keySet()) {
            JSONObject alarm = PillAlarm.load(activity, Integer.parseInt(key));
            if (alarm == null || !PillAlarm.isMine(alarm)) continue;
            if (PillAlarm.ended(alarm)) {
                ended.add(key);
                continue;
            }
            pills.add(new Object[]{alarm.optLong("itemSeq"), alarm.optString("pillName"), alarm.optString("nickname"), key});
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            done.accept(pills, false);
            return;
        }
        FirebaseFirestore.getInstance().collection("Users").document(user.getUid()).collection("Pills").get()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        for (DocumentSnapshot doc : task.getResult()) {
                            if (ended.contains(doc.getId())) continue;
                            Long seq = doc.getLong("item_seq");
                            pills.add(new Object[]{seq == null ? 0L : seq, text(doc, "pill_name"), text(doc, "nickname"), doc.getId()});
                        }
                    }
                    done.accept(pills, !task.isSuccessful() || task.getResult().getMetadata().isFromCache());
                });
    }

    private static String text(DocumentSnapshot doc, String field) {
        String value = doc.getString(field);
        return value == null ? "" : value;
    }

    private static void compare(Activity activity, List<Object[]> pills, boolean offline, Callback callback) {
        Context app = activity.getApplicationContext();
        new Thread(() -> {
            Result result = null;
            try {
                result = find(app, pills);
                result.offline = offline;
            } catch (Exception e) {
                Log.e("PillConflict", "병용금기 확인 실패", e);
            }
            Result found = result;
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) callback.done(found);
            });
        }).start();
    }

    private static Result find(Context context, List<Object[]> pills) throws IOException {
        Result result = new Result();
        Map<Long, String> names = new LinkedHashMap<>();
        Set<String> unknown = new LinkedHashSet<>(); // 이름이 없으면 별칭이 같아도 다른 약일 수 있어 저장 번호로 셈
        for (Object[] pill : pills) {
            long seq = (long) pill[0];
            String name = (String) pill[1];
            // 예전에 저장한 약은 번호 없이 이름만 있음
            if (seq == 0 && !name.isEmpty()) {
                Pill found = PillDb.findByName(context, name);
                if (found != null) seq = found.id;
            }
            if (seq != 0) names.put(seq, name);
            else {
                result.unknown.add(name.isEmpty() ? (String) pill[2] : name);
                unknown.add(name.isEmpty() ? (String) pill[3] : name);
            }
        }

        result.pills = names.size() + unknown.size();

        String ids = TextUtils.join(",", names.keySet());
        Map<String, Conflict> pairs = new LinkedHashMap<>();
        try (SQLiteDatabase db = AssetDb.open(context, "dur.db");
             Cursor known = db.rawQuery("SELECT DISTINCT item FROM ingr WHERE item IN (" + ids + ")", null);
             Cursor c = db.rawQuery("SELECT DISTINCT x.item, y.item, body FROM ingr x JOIN rules ON a = x.code"
                     + " JOIN ingr y ON y.code = b JOIN reasons ON reasons.id = reason"
                     + " WHERE x.item < y.item AND x.item IN (" + ids + ") AND y.item IN (" + ids + ")"
                     + " AND NOT EXISTS (SELECT 1 FROM skip WHERE skip.a = x.item AND skip.b = y.item)"
                     + " ORDER BY x.item, y.item", null)) {
            result.made = AssetDb.made(db);
            Map<Long, String> missing = new LinkedHashMap<>(names);
            while (known.moveToNext()) missing.remove(known.getLong(0));
            result.missing.addAll(missing.values());
            result.compared = names.size() - missing.size();
            while (c.moveToNext()) {
                String key = c.getLong(0) + "," + c.getLong(1);
                Conflict same = pairs.get(key);
                if (same != null) { // 사유가 여럿
                    same.reason += "\n" + c.getString(2);
                    continue;
                }
                Conflict conflict = new Conflict();
                conflict.first = names.get(c.getLong(0));
                conflict.second = names.get(c.getLong(1));
                conflict.reason = c.getString(2);
                pairs.put(key, conflict);
            }
        }
        result.conflicts.addAll(pairs.values());
        return result;
    }
}
