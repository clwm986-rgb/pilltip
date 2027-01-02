package com.example.pillmasterapp;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.core.app.NotificationManagerCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** 날짜마다 먹을 약과 먹었는지를 이 휴대폰에 기록한다. */
class IntakeLog {

    static final int NONE = 0, PART = 1, FULL = 2;

    static class Dose {
        int id; // 알람 번호
        String time, name, uid;
        boolean done;
        double used; // 체크할 때 남은 약에서 뺀 개수. 체크를 풀어도 남겨 둠
        long counted; // 그때 쓰던 개수를 적은 시각
        double amount; // 그날 한 번에 먹던 개수. 모르면 0
        // 알람을 지운 뒤에도 같은 약을 찾기 위한 것. 예전 기록에는 없음
        long itemSeq;
        String pillName = "", nickname = "";

        Dose(int id, String time, String name, String uid, boolean done) {
            this.id = id;
            this.time = time;
            this.name = name;
            this.uid = uid;
            this.done = done;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("pill_intake", Context.MODE_PRIVATE);
    }

    static String key(Calendar day) {
        return String.format(Locale.US, "%04d-%02d-%02d", day.get(Calendar.YEAR),
                day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH));
    }

    /** 오늘 먹을 약. 알람이 나중에 바뀌거나 지워져도 지난 기록이 남게 그날 것을 적어 둠 */
    static synchronized List<Dose> today(Context context) {
        Calendar now = Calendar.getInstance();
        List<Dose> mine = new ArrayList<>();
        List<Dose> others = new ArrayList<>();
        for (Dose dose : load(context, key(now))) (isMine(dose) ? mine : others).add(dose);

        List<Dose> planned = new ArrayList<>();
        for (String key : PillAlarm.prefs(context).getAll().keySet()) {
            int id = Integer.parseInt(key);
            JSONObject alarm = PillAlarm.load(context, id);
            if (alarm == null || !alarm.optBoolean("on") || !PillAlarm.isMine(alarm) || PillAlarm.ended(alarm)) continue;
            if (alarm.optString("days").charAt(now.get(Calendar.DAY_OF_WEEK) - 1) != '1') continue;
            String time = time(alarm);
            if (find(mine, id, time) == null && isPast(alarm.optLong("saved"), now, time)) continue;
            String name = alarm.optString("nickname");
            if (name.isEmpty()) name = alarm.optString("pillName");
            Dose dose = new Dose(id, time, name, alarm.optString("uid"), false);
            dose.amount = alarm.optDouble("amount", 1);
            dose.itemSeq = alarm.optLong("itemSeq");
            dose.pillName = alarm.optString("pillName");
            dose.nickname = alarm.optString("nickname");
            planned.add(dose);
        }

        List<Dose> merged = merge(mine, planned);
        others.addAll(merged);
        save(context, key(now), others);
        return merged;
    }

    private static String time(JSONObject alarm) {
        return String.format(Locale.US, "%02d:%02d", alarm.optInt("hour"), alarm.optInt("minute"));
    }

    /** 오늘 알람을 저장했을 때 이미 지나 있던 시각인지 */
    static boolean isPast(long saved, Calendar now, String time) {
        Calendar made = (Calendar) now.clone();
        made.setTimeInMillis(saved);
        return key(made).equals(key(now)) && time.compareTo(String.format(Locale.US, "%02d:%02d",
                made.get(Calendar.HOUR_OF_DAY), made.get(Calendar.MINUTE))) <= 0;
    }

    /** 이 알람이 울릴 차례인 약을 이미 먹었다고 표시했는지. due는 예약한 시각이고 모르면 0 */
    static boolean isTaken(Context context, int id, JSONObject alarm, long due) {
        Calendar day = Calendar.getInstance();
        if (due != 0) day.setTimeInMillis(due); // 자정을 넘겨 늦게 울릴 수 있음
        Dose dose = find(load(context, key(day)), id, time(alarm));
        return dose != null && dose.done;
    }

    /** 적어 둔 것 중 먹은 약은 알람을 지우거나 시각을 바꿨어도 남기고, 안 먹은 약은 지금 알람대로 바꿈 */
    static List<Dose> merge(List<Dose> saved, List<Dose> planned) {
        List<Dose> result = new ArrayList<>(planned);
        for (Dose old : saved) {
            Dose same = find(planned, old.id, old.time);
            if (same == null) {
                if (old.done) result.add(old);
            } else {
                same.done = old.done;
                same.used = old.used;
                same.counted = old.counted;
            }
        }
        Collections.sort(result, (a, b) -> a.time.compareTo(b.time));
        return result;
    }

    /** 그날 적어 둔 내 기록. 없으면 빈 목록 */
    static List<Dose> day(Context context, String date) {
        List<Dose> mine = new ArrayList<>();
        for (Dose dose : load(context, date)) if (isMine(dose)) mine.add(dose);
        Collections.sort(mine, (a, b) -> a.time.compareTo(b.time));
        return mine;
    }

    static synchronized void setDone(Context context, String date, Dose changed, boolean done) {
        List<Dose> doses = load(context, date);
        Dose dose = find(doses, changed.id, changed.time);
        if (dose == null || dose.done == done) return;
        dose.done = done;
        Stock.update(context, date, dose);
        save(context, date, doses);
        TodayWidget.refresh(context);
        // 먹었으면 떠 있는 알림을 지움. 시각을 바꾸기 전 것을 눌렀을 때는 새 시각의 알림을 둠
        JSONObject alarm = PillAlarm.load(context, dose.id);
        if (done && alarm != null && time(alarm).equals(dose.time) && date.equals(key(Calendar.getInstance()))) {
            NotificationManagerCompat.from(context).cancel(dose.id);
        }
    }

    /** 이 계정의 기록을 모두 지움. 로그인 없이 만든 것과 다른 계정의 것은 남김. 저장 공간이 없어 못 지우면 false */
    static synchronized boolean deleteMine(Context context, String uid) {
        SharedPreferences.Editor editor = prefs(context).edit();
        for (String date : prefs(context).getAll().keySet()) put(editor, date, without(load(context, date), uid));
        boolean ok = editor.commit();
        TodayWidget.refresh(context);
        return ok;
    }

    static List<Dose> without(List<Dose> doses, String uid) {
        List<Dose> others = new ArrayList<>();
        for (Dose dose : doses) if (!dose.uid.equals(uid)) others.add(dose);
        return others;
    }

    static int state(List<Dose> doses) {
        int done = count(doses);
        return done == 0 ? NONE : done < doses.size() ? PART : FULL;
    }

    static int count(List<Dose> doses) {
        int done = 0;
        for (Dose dose : doses) if (dose.done) done++;
        return done;
    }

    private static boolean isMine(Dose dose) {
        return PillAlarm.isMine(dose.uid);
    }

    private static Dose find(List<Dose> doses, int id, String time) {
        for (Dose dose : doses) if (dose.id == id && dose.time.equals(time)) return dose;
        return null;
    }

    private static List<Dose> load(Context context, String date) {
        List<Dose> doses = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(prefs(context).getString(date, "[]"));
            for (int i = 0; i < saved.length(); i++) {
                JSONObject o = saved.getJSONObject(i);
                Dose dose = new Dose(o.getInt("id"), o.getString("time"), o.getString("name"),
                        o.getString("uid"), o.getBoolean("done"));
                dose.used = o.optDouble("used", 0);
                dose.counted = o.optLong("counted");
                dose.amount = o.optDouble("amount", 0);
                dose.itemSeq = o.optLong("itemSeq");
                dose.pillName = o.optString("pillName");
                dose.nickname = o.optString("nickname");
                doses.add(dose);
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return doses;
    }

    private static void save(Context context, String date, List<Dose> doses) {
        SharedPreferences.Editor editor = prefs(context).edit();
        put(editor, date, doses);
        editor.apply();
    }

    private static void put(SharedPreferences.Editor editor, String date, List<Dose> doses) {
        if (doses.isEmpty()) {
            editor.remove(date);
            return;
        }
        try {
            JSONArray saved = new JSONArray();
            for (Dose d : doses) {
                saved.put(new JSONObject().put("id", d.id).put("time", d.time).put("name", d.name)
                        .put("uid", d.uid).put("done", d.done)
                        .put("used", d.used).put("counted", d.counted).put("amount", d.amount)
                        .put("itemSeq", d.itemSeq).put("pillName", d.pillName).put("nickname", d.nickname));
            }
            editor.putString(date, saved.toString());
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
    }
}
