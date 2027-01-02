package com.example.pillmasterapp;

import android.app.Activity;
import android.content.Context;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;

import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** 병원에 보여 줄 약 목록: 지금 먹는 약과 최근 복용 기록. 화면과 PDF가 같은 줄을 씀 */
class VisitList {

    static final int DAYS = 30;

    enum Kind {TITLE, HEAD, PILL, NOTE}

    static class Row {
        final Kind kind;
        final String text, sub;

        Row(Kind kind, String text, String sub) {
            this.kind = kind;
            this.text = text;
            this.sub = sub;
        }
    }

    /** 약 하나. 시간마다 따로 저장된 알람을 모은 것 */
    static class Med {
        long seq;
        String pillName, nickname, company;
        boolean noLogin; // 로그인 없이 만든 알람. 다른 식구의 약일 수 있음
        boolean noLoginLog; // 로그인 없이 남긴 기록이 섞였는지
        boolean ended; // 끝나는 날이 지난 알람의 기록이 있는지
        boolean current; // 지금 등록된 약인지. 아니면 기록에만 남은 약
        final List<String> times = new ArrayList<>();
        int planned, taken;

        Med(long seq, String pillName, String nickname) {
            this.seq = seq;
            this.pillName = pillName;
            this.nickname = nickname;
        }

        String title() {
            return !pillName.isEmpty() ? pillName : !nickname.isEmpty() ? nickname : "제품명 없음";
        }
    }

    /** 모으지 못하면 null, 등록한 약과 기록이 모두 없으면 빈 목록 */
    static void load(Activity activity, Consumer<List<Row>> callback) {
        Context app = activity.getApplicationContext();
        PillConflict.pills(activity, (pills, offline) -> new Thread(() -> {
            List<Row> rows = null;
            try {
                rows = rows(meds(app, pills), recordedDays(app), offline, Calendar.getInstance());
            } catch (IOException | RuntimeException e) {
                Log.e("VisitList", "약 목록 모으기 실패", e);
            }
            List<Row> found = rows;
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) callback.accept(found);
            });
        }).start());
    }

    private static List<Med> meds(Context context, List<Object[]> pills) throws IOException {
        List<Med> meds = new ArrayList<>();
        Set<Object> seen = new HashSet<>();
        boolean loggedIn = FirebaseAuth.getInstance().getCurrentUser() != null;
        for (Object[] pill : pills) {
            if (!seen.add(pill[3])) continue; // 알람과 계정에 같은 번호로 저장된 약
            Med med = find(meds, (long) pill[0], (String) pill[1], (String) pill[2]);
            med.current = true;
            JSONObject alarm = PillAlarm.load(context, PillAlarm.id((String) pill[3]));
            if (alarm != null && loggedIn && alarm.optString("uid").isEmpty()) med.noLogin = true;
            if (alarm != null) med.times.add(timeText(alarm.optString("days"), alarm.optInt("hour"),
                    alarm.optInt("minute"), alarm.optDouble("amount", 1), alarm.optBoolean("on"), alarm.optString("end")));
        }
        Calendar now = Calendar.getInstance();
        String today = IntakeLog.key(now);
        String time = String.format(Locale.US, "%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE));
        for (String date : dates(now)) {
            for (IntakeLog.Dose dose : IntakeLog.day(context, date)) {
                if (!dose.done && date.equals(today) && dose.time.compareTo(time) > 0) continue; // 아직 먹을 때가 아님
                // 예전 기록에는 화면에 보이던 이름만 있음
                boolean old = dose.pillName.isEmpty() && dose.nickname.isEmpty();
                Med med = find(meds, dose.itemSeq, dose.pillName, old ? dose.name : dose.nickname);
                med.planned++;
                med.noLoginLog |= loggedIn && dose.uid.isEmpty();
                JSONObject alarm = PillAlarm.load(context, dose.id);
                med.ended |= alarm != null && PillAlarm.ended(alarm);
                if (dose.done) med.taken++;
            }
        }
        for (Med med : meds) {
            Collections.sort(med.times);
            Pill pill = med.seq == 0 ? null : PillDb.find(context, med.seq);
            if (pill != null) med.company = pill.company;
        }
        // 먼저 먹는 시각부터. 시각을 모르는 약은 뒤로
        Collections.sort(meds, (a, b) -> order(a).compareTo(order(b)));
        return meds;
    }

    private static String order(Med med) {
        return (med.times.isEmpty() ? "~" : med.times.get(0).substring(0, 5)) + med.title();
    }

    private static Med find(List<Med> meds, long seq, String pillName, String nickname) {
        for (Med med : meds) if (Stock.samePill(med.seq, med.pillName, med.nickname, seq, pillName, nickname)) return med;
        Med med = new Med(seq, pillName, nickname);
        meds.add(med);
        return med;
    }

    /** 오늘까지 DAYS일. 오래된 날부터 */
    private static List<String> dates(Calendar now) {
        List<String> dates = new ArrayList<>();
        for (int i = DAYS - 1; i >= 0; i--) {
            Calendar day = (Calendar) now.clone();
            day.add(Calendar.DATE, -i);
            dates.add(IntakeLog.key(day));
        }
        return dates;
    }

    private static int recordedDays(Context context) {
        int days = 0;
        for (String date : dates(Calendar.getInstance())) if (!IntakeLog.day(context, date).isEmpty()) days++;
        return days;
    }

    /** 예: "08:00 1개, 매일", "08:00 1개, 매일, 1월 9일까지" */
    static String timeText(String days, int hour, int minute, double amount, boolean on, String end) {
        StringBuilder week = new StringBuilder();
        for (int i = 1; i <= 7; i++) { // 월요일부터
            if (days.charAt(i % 7) == '1') week.append(week.length() == 0 ? "" : "·").append("일월화수목금토".charAt(i % 7));
        }
        return String.format(Locale.US, "%02d:%02d ", hour, minute) + Stock.number(amount) + "개, "
                + (days.equals("1111111") ? "매일" : week) + (end.isEmpty() ? "" : ", " + PillAlarm.dayText(end) + "까지") + (on ? "" : " (알림 꺼짐)");
    }

    static List<Row> rows(List<Med> meds, int recordedDays, boolean offline, Calendar now) {
        List<Row> current = new ArrayList<>(), past = new ArrayList<>();
        for (Med med : meds) {
            List<String> lines = new ArrayList<>();
            if (med.company != null) lines.add(med.company);
            if (med.current && !med.pillName.isEmpty() && !med.nickname.isEmpty()) lines.add("별칭 " + med.nickname);
            if (med.noLogin) lines.add("로그인 없이 등록한 약");
            else if (med.noLoginLog) lines.add("로그인 없이 남긴 기록 포함");
            if (med.current && med.times.isEmpty()) lines.add("복용 시간 미등록");
            lines.addAll(med.times);
            if (med.planned > 0) lines.add("최근 " + DAYS + "일 기록: " + med.planned + "회 중 " + med.taken + "회 복용");
            Row row = new Row(Kind.PILL, med.title(), String.join("\n", lines));
            if (med.current) {
                current.add(row);
            } else if (med.taken > 0 || med.ended) {
                past.add(row);
            }
        }
        List<Row> rows = new ArrayList<>();
        if (current.isEmpty() && past.isEmpty() && !offline) return rows;
        rows.add(new Row(Kind.TITLE, "복용 약 목록", String.format(Locale.US, "%d년 %d월 %d일 작성", now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))));
        // 빠진 약이 있을 수 있다는 것을 먼저 알림
        if (offline) rows.add(new Row(Kind.NOTE, "계정에 저장된 약 확인 실패\n누락된 약이 있을 수 있음", ""));
        rows.add(new Row(Kind.HEAD, "복용 중인 약 " + current.size() + "개", ""));
        rows.addAll(current);
        if (!past.isEmpty()) {
            rows.add(new Row(Kind.HEAD, "최근 " + DAYS + "일 이내 복용했거나 종료된 다른 약 " + past.size() + "개", ""));
            rows.addAll(past);
        }
        rows.add(new Row(Kind.NOTE, "본인이 직접 등록한 내용, 처방 기록 아님"
                + (recordedDays == 0 ? "" : "\n복용 기록: 최근 " + DAYS + "일 중 " + recordedDays + "일분"), ""));
        return rows;
    }
}
