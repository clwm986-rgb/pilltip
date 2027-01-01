package com.example.pillmasterapp;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.core.app.NotificationManagerCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.Calendar;
import java.util.Locale;

/** 복용 알람을 휴대폰에 저장하고 다음 시각에 예약한다. */
class PillAlarm {

    static final String EXTRA_ID = "alarm_id";
    static final String EXTRA_TIME = "alarm_time";

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("pill_alarms", Context.MODE_PRIVATE);
    }

    /** days: 일요일부터 토요일까지 0 또는 1. 저장 공간이 없어 못 쓰면 false */
    static boolean save(Context context, int id, boolean on, int hour, int minute, String days,
                     String nickname, String pillName, long itemSeq) {
        try {
            // 고쳐도 주인은 그대로. 로그인 없이 만든 알람은 로그아웃해도 울려야 함
            JSONObject old = load(context, id);
            String owner = old == null ? uid() : old.optString("uid", uid());
            JSONObject alarm = new JSONObject()
                    .put("on", on).put("hour", hour).put("minute", minute).put("days", days)
                    .put("nickname", nickname).put("pillName", pillName)
                    .put("itemSeq", itemSeq).put("uid", owner)
                    .put("rang", old == null ? 0 : old.optLong("rang")) // 고친 뒤에도 같은 시각에 또 울리지 않게
                    .put("saved", System.currentTimeMillis()); // 이미 지난 오늘 시각은 먹을 약에 넣지 않게
            for (String stock : new String[]{"left", "amount", "counted"}) {
                if (old != null && old.has(stock)) alarm.put(stock, old.get(stock));
            }
            if (prefs(context).edit().putString(String.valueOf(id), alarm.toString()).commit()) return true;
            // 못 써도 앱 안에서는 바뀐 값으로 남으므로 되돌림
            if (old == null) prefs(context).edit().remove(String.valueOf(id)).apply();
            else restore(context, id, old.toString());
            return false;
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** 로그인한 계정 번호. 로그인 전이면 "" */
    private static String uid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? "" : user.getUid();
    }

    /** 지금 보여 주고 울려도 되는 알람인지. 로그인 없이 만든 알람은 누구에게나 보임 */
    static boolean isMine(JSONObject alarm) {
        return isMine(alarm.optString("uid"));
    }

    static boolean isMine(String owner) {
        return isMine(owner, uid());
    }

    /** 로그인 없이 만든 알람인지 */
    static boolean isShared(Context context, int id) {
        JSONObject alarm = load(context, id);
        return alarm != null && alarm.optString("uid").isEmpty();
    }

    static boolean isMine(String owner, String uid) {
        return owner.isEmpty() || owner.equals(uid);
    }

    /** 계정 번호 없이 저장된 예전 알람을 지금 로그인한 계정의 것으로 표시 */
    static void claimOld(Context context) {
        for (String key : prefs(context).getAll().keySet()) {
            JSONObject alarm = load(context, Integer.parseInt(key));
            if (alarm == null || alarm.has("uid")) continue;
            put(context, key, alarm, "uid", uid());
        }
    }

    private static void put(Context context, String key, JSONObject alarm, String name, Object value) {
        try {
            write(context, Integer.parseInt(key), alarm.put(name, value));
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
    }

    static void write(Context context, int id, JSONObject alarm) {
        prefs(context).edit().putString(String.valueOf(id), alarm.toString()).apply();
    }

    /** 저장된 알람을 모두 다시 예약. 다른 계정의 알람은 예약만 지우고 남겨 둠. 하나라도 예약하면 true */
    static boolean scheduleAll(Context context) {
        boolean any = false;
        for (String key : prefs(context).getAll().keySet()) {
            any |= reserve(context, Integer.parseInt(key)) != null;
        }
        TodayWidget.refresh(context);
        return any;
    }

    /** 방금 울린 알람을 기록. 시계가 조금 뒤로 맞춰져도 같은 알람을 또 울리지 않음 */
    static void markRang(Context context, int id, long time) {
        JSONObject alarm = load(context, id);
        if (alarm != null) put(context, String.valueOf(id), alarm, "rang", time);
    }

    /** 내 알약 번호와 같은 알람 번호. 알람 없이 저장된 예전 알약이면 0 */
    static int id(String pillId) {
        try {
            return Integer.parseInt(pillId);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 예: "08:00 켜짐" */
    static String timeText(JSONObject alarm) {
        return String.format(Locale.KOREA, "%02d:%02d %s", alarm.optInt("hour"),
                alarm.optInt("minute"), alarm.optBoolean("on") ? "켜짐" : "꺼짐");
    }

    /** 같은 약이 같은 시각, 겹치는 요일에 이미 켜져 있는지. id는 지금 고치는 알람 */
    static boolean hasSame(Context context, int id, int hour, int minute, String days,
                           long itemSeq, String pillName, String nickname) {
        for (String key : prefs(context).getAll().keySet()) {
            int other = Integer.parseInt(key);
            JSONObject alarm = load(context, other);
            if (other != id && alarm != null && isMine(alarm) && alarm.optBoolean("on")
                    && alarm.optInt("hour") == hour && alarm.optInt("minute") == minute
                    && shareDay(days, alarm.optString("days"))
                    && Stock.samePill(itemSeq, pillName, nickname, alarm.optLong("itemSeq"),
                    alarm.optString("pillName"), alarm.optString("nickname"))) return true;
        }
        return false;
    }

    static boolean shareDay(String days, String other) {
        for (int i = 0; i < 7; i++) if (days.charAt(i) == '1' && other.charAt(i) == '1') return true;
        return false;
    }

    /** 저장된 알람. 없으면 null. */
    static JSONObject load(Context context, int id) {
        try {
            return new JSONObject(prefs(context).getString(String.valueOf(id), ""));
        } catch (JSONException e) {
            return null;
        }
    }

    /** 알약 사진은 이 휴대폰에만 저장 */
    static File photoFile(Context context, int id) {
        return new File(new File(context.getFilesDir(), "pill_images"), id + ".jpg");
    }

    /** 알람과 사진을 지우고 예약도 취소. 저장 공간이 없어 못 지우면 그대로 두고 false */
    static boolean delete(Context context, int id) {
        if (!turnOff(context, id)) return false;
        photoFile(context, id).delete();
        return true;
    }

    /** 사진은 두고 알람만 지우기. 못 지우면 그대로 두고 false */
    static boolean turnOff(Context context, int id) {
        String saved = prefs(context).getString(String.valueOf(id), null);
        if (!prefs(context).edit().remove(String.valueOf(id)).commit()) {
            restore(context, id, saved);
            return false;
        }
        schedule(context, id);
        return true;
    }

    /** 이 계정으로 만든 알람과 사진을 모두 지움. 로그인 없이 만든 것과 다른 계정의 것은 남김. 하나라도 못 지우면 false */
    static boolean deleteMine(Context context, String uid) {
        boolean ok = true;
        for (String key : prefs(context).getAll().keySet()) {
            int id = Integer.parseInt(key);
            JSONObject alarm = load(context, id);
            if (alarm == null || !alarm.optString("uid").equals(uid)) continue;
            File photo = photoFile(context, id);
            // 사진이 남았는데 알람만 지우면 다시 시도할 때 찾지 못함
            ok &= (!photo.exists() || photo.delete()) && delete(context, id);
        }
        return ok;
    }

    /** 삭제나 저장이 안 됐을 때 알람을 되돌림 */
    static void restore(Context context, int id, String saved) {
        if (saved == null) return;
        prefs(context).edit().putString(String.valueOf(id), saved).apply();
        schedule(context, id);
    }

    /** 삭제하는 중에 앱이 꺼져 알람 없이 남은 사진 지우기 */
    static void cleanPhotos(Context context) {
        File[] photos = photoFile(context, 0).getParentFile().listFiles();
        if (photos == null) return;
        for (File photo : photos) {
            if (!prefs(context).contains(photo.getName().replace(".jpg", ""))) photo.delete();
        }
    }

    /** 다음 알람을 예약하고 그 시각을 돌려준다. 꺼 두었거나 없는 알람이면 예약을 지우고 null. */
    static Calendar schedule(Context context, int id) {
        Calendar next = reserve(context, id);
        TodayWidget.refresh(context);
        return next;
    }

    private static Calendar reserve(Context context, int id) {
        JSONObject alarm = load(context, id);
        Calendar next = alarm == null || !alarm.optBoolean("on") || !isMine(alarm) ? null
                : nextTime(Calendar.getInstance(), alarm.optInt("hour"), alarm.optInt("minute"),
                alarm.optString("days"), alarm.optLong("rang"));

        if (next != null) {
            long due = alarm.optLong("next"), now = System.currentTimeMillis();
            if (isLate(due, alarm.optLong("rang"), now)) next.setTimeInMillis(due); // 지난 시각이면 바로 울림
            put(context, String.valueOf(id), alarm, "next", next.getTimeInMillis());
        }

        Intent intent = new Intent(context, AlarmReceiver.class).putExtra(EXTRA_ID, id);
        if (next != null) intent.putExtra(EXTRA_TIME, next.getTimeInMillis());
        PendingIntent pending = PendingIntent.getBroadcast(context, id, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (next == null) {
            manager.cancel(pending);
            NotificationManagerCompat.from(context).cancel(id); // 이미 뜬 알림
            return null;
        }

        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pending);
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pending);
        }
        return next;
    }

    /** 예약한 시각이 막 지났는데 아직 울리지 않았는지. 오래 지난 것은 잘못된 시간에 먹지 않게 건너뜀 */
    static boolean isLate(long due, long rang, long now) {
        return due <= now && now - due < 10 * 60 * 1000 && due != rang;
    }

    /** now 이후 선택한 요일 중 가장 가까운 시각. days는 일요일부터 토요일까지 0 또는 1. 이미 울린 시각 rang은 건너뜀 */
    static Calendar nextTime(Calendar now, int hour, int minute, String days, long rang) {
        // 울린 뒤 날짜를 며칠 되돌리면 이번 주 것을 건너뛰고 그다음 주까지 봐야 함
        for (int i = 0; i <= 14; i++) {
            Calendar next = (Calendar) now.clone();
            next.add(Calendar.DATE, i);
            next.set(Calendar.HOUR_OF_DAY, hour);
            next.set(Calendar.MINUTE, minute);
            next.set(Calendar.SECOND, 0);
            next.set(Calendar.MILLISECOND, 0);
            if (next.after(now) && next.getTimeInMillis() != rang
                    && days.charAt(next.get(Calendar.DAY_OF_WEEK) - 1) == '1') return next;
        }
        return null;
    }
}
