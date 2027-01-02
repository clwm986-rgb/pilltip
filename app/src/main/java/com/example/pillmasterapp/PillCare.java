package com.example.pillmasterapp;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 식약처 임부금기, 노인주의 자료(assets/care.db).
 * 자료에 없다고 안전한 것은 아니므로 "없음"을 안전하다고 표시하지 않는다.
 */
class PillCare {

    static final String PREGNANT = "임부금기", SENIOR = "노인주의";

    /** 종류 -> 사유. 없으면 빈 목록 */
    final Map<String, String> reasons = new LinkedHashMap<>();
    /** 자료에 없지만 같은 성분의 다른 약은 자료에 있는 종류. 식약처 자료에 빠진 약이 있어 따로 알림 */
    final List<String> similar = new ArrayList<>();
    String made = ""; // 자료를 받은 날

    /** 읽지 못하면 null. 약 설명은 그대로 보여 줌 */
    static PillCare load(Context context, long itemSeq) {
        try {
            return find(context, itemSeq);
        } catch (IOException | RuntimeException e) {
            Log.e("PillCare", "임부금기, 노인주의 확인 실패", e);
            return null;
        }
    }

    private static PillCare find(Context context, long itemSeq) throws IOException {
        PillCare care = new PillCare();
        try (SQLiteDatabase db = AssetDb.open(context, "care.db");
             Cursor c = db.rawQuery("SELECT kind, ingredient, body FROM care WHERE item_seq = ?"
                     + " ORDER BY kind = ? DESC, ingredient", new String[]{String.valueOf(itemSeq), PREGNANT})) {
            care.made = AssetDb.made(db);
            while (c.moveToNext()) care.add(c.getString(0), c.getString(1), c.getString(2));
            try (Cursor s = db.rawQuery("SELECT kind FROM similar WHERE item_seq = ? ORDER BY kind = ? DESC",
                    new String[]{String.valueOf(itemSeq), PREGNANT})) {
                while (s.moveToNext()) care.similar.add(s.getString(0));
            }
        }
        return care;
    }

    void add(String kind, String ingredient, String body) {
        String line = (ingredient.isEmpty() ? "" : ingredient + ": ") + (body.isEmpty() ? "자료에 사유 미기재" : body);
        String before = reasons.get(kind);
        reasons.put(kind, before == null ? line : before + "\n" + line);
    }

    /** 기본 정보 탭의 빨간 줄. 해당 없으면 null */
    String banner() {
        String found = people(reasons.containsKey(PREGNANT), reasons.containsKey(SENIOR));
        String check = people(similar.contains(PREGNANT), similar.contains(SENIOR));
        if (found.isEmpty() && check.isEmpty()) return null;
        return (found.isEmpty() ? "" : found + " 주의") + (found.isEmpty() || check.isEmpty() ? "" : " · ")
                + (check.isEmpty() ? "" : check + " 상담 필요");
    }

    /** 기본 정보 탭의 회색 줄. care가 null이면 자료를 읽지 못한 것. 다 확인했으면 null */
    static String notChecked(PillCare care) {
        String people = people(care == null || !care.reasons.containsKey(PREGNANT) && !care.similar.contains(PREGNANT),
                care == null || !care.reasons.containsKey(SENIOR) && !care.similar.contains(SENIOR));
        return people.isEmpty() ? null : people + " 주의 정보 미확인\n의사 또는 약사와 상담 필요";
    }

    private static String people(boolean pregnant, boolean senior) {
        return pregnant && senior ? "임산부·고령자" : pregnant ? "임산부" : senior ? "고령자" : "";
    }

    /** 자료에 없어 확인하지 못한 종류. 다 있으면 빈 글 */
    String unknown() {
        boolean pregnant = reasons.containsKey(PREGNANT), senior = reasons.containsKey(SENIOR);
        return pregnant && senior ? "" : pregnant ? SENIOR : senior ? PREGNANT : PREGNANT + "·" + SENIOR;
    }

    static String title(String kind) {
        return PREGNANT.equals(kind) ? "식약처 지정 임부금기 약\n복용 전 의사와 상담 필요"
                : "고령자 복용 주의 약";
    }
}
