package com.example.pillmasterapp;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * 남은 약 개수. 알람에 left(남은 개수), amount(한 번에 먹는 개수), counted(개수를 적은 시각)로 적는다.
 * 같은 약을 여러 시각에 먹으면 그 알람들의 left와 counted를 같게 맞춘다.
 */
class Stock {

    /** 이만큼 남은 날부터 알림 */
    static final int SOON_DAYS = 3;
    static final int NO_PLAN = Integer.MAX_VALUE;
    static final int ENOUGH = NO_PLAN - 1; // 모든 알람이 끝날 때까지 모자라지 않음

    /** 남은 약을 먹는 계획 하나 */
    static class Plan {
        final String days; // 일요일부터 토요일까지 0 또는 1
        final double amount;
        final boolean dueToday; // 오늘 먹을 것이 아직 남았는지
        final int daysLeft; // 끝나는 날까지 남은 날. 지났으면 0보다 작고, 없으면 NO_PLAN

        Plan(String days, double amount, boolean dueToday, int daysLeft) {
            this.days = days;
            this.amount = amount;
            this.dueToday = dueToday;
            this.daysLeft = daysLeft;
        }
    }

    final double left;
    final int lastDay;

    Stock(double left, int lastDay) {
        this.left = left;
        this.lastDay = lastDay;
    }

    boolean soon() {
        return lastDay != ENOUGH && (left <= 0 || lastDay <= SOON_DAYS);
    }

    /** 예: "3개 남음 · 1월 4일까지" */
    String text(Calendar today) {
        if (left <= 0) return "남은 약 없음";
        String count = number(left) + "개 남음";
        if (!soon()) return count;
        if (lastDay < 0) return count + " · 곧 부족";
        if (lastDay == 0) return count + " · 오늘까지";
        Calendar day = (Calendar) today.clone();
        day.add(Calendar.DATE, lastDay);
        return count + " · " + (day.get(Calendar.MONTH) + 1) + "월 " + day.get(Calendar.DAY_OF_MONTH) + "일까지";
    }

    static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(round(value));
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    /** 먹는 날 가운데 모자라지 않는 마지막 날이 오늘부터 며칠 뒤인지. 첫날부터 모자라면 -1, 먹을 계획이 없으면 NO_PLAN, 알람이 모두 끝날 때까지 남으면 ENOUGH */
    static int lastDay(double left, int weekday, List<Plan> plans) {
        int last = -1;
        boolean any = false, allEnd = !plans.isEmpty();
        for (Plan plan : plans) allEnd &= plan.daysLeft != NO_PLAN;
        // 1년 넘게 남으면 더 세지 않음
        for (int i = 0; i <= 366; i++) {
            double need = 0;
            for (Plan plan : plans) {
                if (i == 0 ? plan.dueToday : i <= plan.daysLeft && plan.days.charAt((weekday + i) % 7) == '1') need += plan.amount;
            }
            if (need == 0) continue;
            any = true;
            left = round(left - need);
            if (left < 0) return last;
            last = i;
        }
        return allEnd ? ENOUGH : any ? last : NO_PLAN;
    }

    /** 복용 알림에 곧 떨어진다는 줄을 붙일지 */
    static boolean notice(Context context) {
        return context.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("stock_notice", true);
    }

    static void setNotice(Context context, boolean on) {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("stock_notice", on).apply();
    }

    /** 이 알람 약의 남은 개수. 적어 두지 않았으면 null. 오늘 기록을 쓰므로 IntakeLog.today 뒤에 부름 */
    static Stock of(Context context, int id) {
        JSONObject alarm = PillAlarm.load(context, id);
        if (alarm == null || !alarm.has("left")) return null;
        Calendar now = Calendar.getInstance();
        List<Integer> due = new ArrayList<>();
        for (IntakeLog.Dose dose : IntakeLog.day(context, IntakeLog.key(now))) if (!dose.done) due.add(dose.id);

        List<Plan> plans = new ArrayList<>();
        for (int same : samePills(context, alarm)) {
            JSONObject plan = PillAlarm.load(context, same);
            if (plan.optBoolean("on")) {
                plans.add(new Plan(plan.optString("days"), plan.optDouble("amount", 1), due.contains(same),
                        PillAlarm.daysLeft(plan.optString("end"), now)));
            }
        }
        double left = alarm.optDouble("left");
        return new Stock(left, lastDay(left, now.get(Calendar.DAY_OF_WEEK) - 1, plans));
    }

    /** 곧 떨어지는 내 약. 같은 약은 알람 하나만 */
    static List<Integer> soonAlarms(Context context) {
        List<Integer> result = new ArrayList<>();
        List<Integer> seen = new ArrayList<>();
        for (String key : PillAlarm.prefs(context).getAll().keySet()) {
            int id = Integer.parseInt(key);
            JSONObject alarm = PillAlarm.load(context, id);
            if (alarm == null || !PillAlarm.isMine(alarm) || PillAlarm.ended(alarm) || seen.contains(id)) continue;
            seen.addAll(samePills(context, alarm));
            Stock stock = of(context, id);
            if (stock != null && stock.soon()) result.add(id);
        }
        return result;
    }

    /** 화면에서 적은 대로 저장. left가 null이면 남은 개수는 고치지 않음, 0보다 작으면 사용 안 함 */
    static void set(Context context, int id, Double left, double amount) {
        JSONObject alarm = PillAlarm.load(context, id);
        if (alarm == null) return;
        List<Integer> same = samePills(context, alarm);
        try {
            PillAlarm.write(context, id, alarm.put("amount", amount));
            if (left == null) {
                // 같은 약에 시간을 추가했으면 적어 둔 개수를 같이 씀
                for (int other : same) {
                    JSONObject from = PillAlarm.load(context, other);
                    if (other == id || !from.has("left") || PillAlarm.ended(from)) continue; // 다 먹고 끝난 약의 0개를 새 약에 쓰지 않음
                    PillAlarm.write(context, id, alarm.put("left", from.getDouble("left")).put("counted", from.optLong("counted")));
                    return;
                }
                return;
            }
            long now = System.currentTimeMillis();
            for (int other : same) {
                JSONObject to = PillAlarm.load(context, other);
                if (left < 0) {
                    to.remove("left");
                    to.remove("counted");
                } else {
                    to.put("left", (double) left).put("counted", now);
                }
                PillAlarm.write(context, other, to);
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** 같은 약을 더 받아 왔을 때 적어 둔 개수에 더함. 몇 개인지 몰라 got이 0이면 틀린 알림이 뜨지 않게 지움 */
    static void refill(Context context, int id, double got) {
        JSONObject alarm = PillAlarm.load(context, id);
        if (!alarm.has("left")) return;
        if (got == 0) set(context, id, -1.0, alarm.optDouble("amount", 1));
        else add(context, alarm, got - Math.min(0, alarm.optDouble("left"))); // 모자란 채 0으로 보이던 것은 0부터
    }

    /** 새로 만들 알람이 이어받을 남은 개수가 있는지 */
    static boolean counts(Context context, long itemSeq, String pillName) {
        for (String key : PillAlarm.prefs(context).getAll().keySet()) {
            JSONObject alarm = PillAlarm.load(context, Integer.parseInt(key));
            if (alarm != null && alarm.has("left") && !PillAlarm.ended(alarm) && alarm.optString("uid").equals(PillAlarm.uid())
                    && samePill(itemSeq, pillName, "", alarm.optLong("itemSeq"), alarm.optString("pillName"), alarm.optString("nickname"))) return true;
        }
        return false;
    }

    /** 먹었다고 표시하거나 풀 때 남은 개수를 맞춤 */
    static void update(Context context, String date, IntakeLog.Dose dose) {
        JSONObject alarm = alarmOf(context, dose);
        if (alarm == null || !alarm.has("left")) return;
        long counted = alarm.optLong("counted");
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(counted);
        // 그 뒤에 한 번에 먹는 개수를 바꿨어도 그날 먹던 개수로 셈
        double amount = dose.amount > 0 ? dose.amount : alarm.optDouble("amount", 1);
        add(context, alarm, change(dose, date, amount, counted, IntakeLog.key(day)));
    }

    /** 이 기록의 알람. 지웠으면 남은 개수를 같이 쓰던 같은 약의 다른 알람. 없으면 null */
    private static JSONObject alarmOf(Context context, IntakeLog.Dose dose) {
        JSONObject alarm = PillAlarm.load(context, dose.id);
        if (alarm != null) return alarm;
        for (String key : PillAlarm.prefs(context).getAll().keySet()) {
            JSONObject other = PillAlarm.load(context, Integer.parseInt(key));
            if (other != null && other.optString("uid").equals(dose.uid)
                    && samePill(dose.itemSeq, dose.pillName, dose.nickname, other.optLong("itemSeq"),
                    other.optString("pillName"), other.optString("nickname"))) return other;
        }
        return null;
    }

    /** 남은 개수에 더할 값. 뺀 개수는 표시를 풀어도 기록에 남겨 다시 표시할 때 똑같이 뺌 */
    static double change(IntakeLog.Dose dose, String date, double amount, long counted, String countedDay) {
        if (dose.counted != counted) {
            // 표시해 둔 뒤에 개수를 새로 적었거나 적기 전날 것이면 그 개수에 이미 빠져 있음
            dose.counted = counted;
            dose.used = dose.done && date.compareTo(countedDay) >= 0 ? amount : 0;
        }
        return dose.done ? -dose.used : dose.used;
    }

    private static void add(Context context, JSONObject alarm, double change) {
        double left = round(alarm.optDouble("left") + change);
        try {
            for (int id : samePills(context, alarm)) {
                JSONObject same = PillAlarm.load(context, id);
                if (same.has("left")) PillAlarm.write(context, id, same.put("left", left)); // 끝난 뒤 새로 받은 약은 따로 셈
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** 주인과 약이 같은 알람 번호. 자기 자신도 들어 있음 */
    private static List<Integer> samePills(Context context, JSONObject alarm) {
        List<Integer> ids = new ArrayList<>();
        for (String key : PillAlarm.prefs(context).getAll().keySet()) {
            int id = Integer.parseInt(key);
            JSONObject other = PillAlarm.load(context, id);
            if (other != null && other.optString("uid").equals(alarm.optString("uid"))
                    && samePill(alarm.optLong("itemSeq"), alarm.optString("pillName"), alarm.optString("nickname"),
                    other.optLong("itemSeq"), other.optString("pillName"), other.optString("nickname"))) ids.add(id);
        }
        return ids;
    }

    /** 약 번호, 약 이름, 별칭 순서로 둘 다 있는 것을 비교 */
    static boolean samePill(long seq1, String pill1, String nick1, long seq2, String pill2, String nick2) {
        if (seq1 != 0 && seq2 != 0) return seq1 == seq2;
        if (!pill1.isEmpty() || !pill2.isEmpty()) return pill1.equals(pill2);
        return nick1.equals(nick2);
    }
}
