package com.example.pillmasterapp;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** 앱에 넣어 둔 전국 약국 자료(assets/pharmacy.db) */
class Pharmacy {

    static final int LIMIT = 30;
    static final int OPEN = 0, BEFORE = 1, CLOSED = 2, UNKNOWN = 3;
    private static final int DAY = 24 * 60;

    // shortcut: 2027년까지만 앎(임시공휴일 제외), 2028년 월력요항이 나오면 추가
    private static final List<String> HOLIDAYS = Arrays.asList(
            "2027-01-01", "2027-02-06", "2027-02-07", "2027-02-08", "2027-02-09", "2027-03-01",
            "2027-05-01", "2027-05-03", "2027-05-05", "2027-05-13", "2027-06-06", "2027-07-17",
            "2027-07-19", "2027-08-15", "2027-08-16", "2027-09-14", "2027-09-15", "2027-09-16",
            "2027-10-03", "2027-10-04", "2027-10-09", "2027-10-11", "2027-12-25", "2027-12-27");

    String name, address, phone;
    double lat, lon;
    int meters, state;
    String hours; // 예: "09:00 ~ 21:00". 모르면 ""

    static String made = ""; // 자료를 받은 날

    /** 가까운 순서로 최대 LIMIT개 */
    static List<Pharmacy> near(Context context, double lat, double lon, boolean onlyOpen) throws IOException {
        Calendar now = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
        Calendar yesterday = (Calendar) now.clone();
        yesterday.add(Calendar.DATE, -1);
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        // 경도 1도는 위도 1도보다 짧음
        double shrink = Math.pow(Math.cos(Math.toRadians(lat)), 2);

        List<Pharmacy> found = new ArrayList<>();
        try (SQLiteDatabase db = AssetDb.open(context, "pharmacy.db");
             Cursor c = db.rawQuery(String.format(Locale.US, "SELECT name, address, phone, lat, lon, h%d, h%d"
                     + " FROM pharmacy ORDER BY (lat - %f) * (lat - %f) + (lon - %f) * (lon - %f) * %f",
                     column(now), column(yesterday), lat, lat, lon, lon, shrink), null)) {
            made = AssetDb.made(db);
            while (found.size() < LIMIT && c.moveToNext()) {
                Pharmacy p = new Pharmacy();
                p.state = state(c.getString(5), c.getString(6), minute);
                if (onlyOpen && p.state != OPEN) continue;
                p.name = c.getString(0);
                p.address = c.getString(1);
                p.phone = c.getString(2);
                p.lat = c.getDouble(3);
                p.lon = c.getDouble(4);
                p.hours = hours(c.getString(5), c.getString(6), minute);
                p.meters = meters(lat, lon, p.lat, p.lon);
                found.add(p);
            }
        }
        return found;
    }

    /** 자료의 요일 칸 번호. 월요일 1부터 일요일 7, 공휴일 8 */
    static int column(Calendar day) {
        if (HOLIDAYS.contains(IntakeLog.key(day))) return 8;
        return (day.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
    }

    /** "0900-2100"을 분으로 바꿈. 자정을 넘기면 끝이 1440보다 큼. 모르거나 잘못 적힌 값이면 null */
    static int[] range(String text) {
        if (text == null || !text.matches("\\d{4}-\\d{4}")) return null;
        int open = minutes(text.substring(0, 4));
        int close = minutes(text.substring(5));
        if (open < 0 || close < 0 || open == close || open >= DAY) return null;
        if (close < open) {
            close += DAY;
            if (close - open > 20 * 60) return null; // "0900-0800"처럼 잘못 적힌 값. 밤새 연다고 표시하지 않음
        }
        return close - open > DAY ? null : new int[]{open, close};
    }

    private static int minutes(String hhmm) {
        int hour = Integer.parseInt(hhmm.substring(0, 2));
        int minute = Integer.parseInt(hhmm.substring(2));
        return hour > 30 || minute > 59 ? -1 : hour * 60 + minute;
    }

    static int state(String today, String yesterday, int minute) {
        if (stillOpen(yesterday, minute)) return OPEN;
        int[] range = range(today);
        if (range == null) return UNKNOWN;
        return minute < range[0] ? BEFORE : minute < range[1] ? OPEN : CLOSED;
    }

    /** 어제 열어 자정을 넘긴 약국인지 */
    private static boolean stillOpen(String yesterday, int minute) {
        int[] range = range(yesterday);
        return range != null && minute + DAY < range[1];
    }

    static String hours(String today, String yesterday, int minute) {
        if (stillOpen(yesterday, minute)) return clock(range(yesterday)[1] - DAY) + "까지";
        int[] range = range(today);
        if (range == null) return "";
        return range[1] - range[0] == DAY ? "24시간" : clock(range[0]) + " ~ " + clock(range[1]);
    }

    private static String clock(int minute) {
        if (minute == DAY) return "24:00";
        return (minute > DAY ? "다음 날 " : "")
                + String.format(Locale.US, "%02d:%02d", minute / 60 % 24, minute % 60);
    }

    static final int NOW = 20_000; // 읽은 지 이보다 오래되면 지금 위치로 보지 않음

    /** 새로 읽은 위치를 쓸지. 방법마다 정확도가 달라 바로 뒤에 온 덜 정확한 위치로 튀지 않게 함. gap은 몇 밀리초 뒤의 것인지 */
    static boolean better(float oldError, float newError, long gap) {
        return gap > NOW || gap >= 0 && newError <= oldError * 1.5f;
    }

    static int meters(double lat1, double lon1, double lat2, double lon2) {
        double a = Math.pow(Math.sin(Math.toRadians(lat2 - lat1) / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(Math.toRadians(lon2 - lon1) / 2), 2);
        return (int) Math.round(2 * 6371000 * Math.asin(Math.sqrt(a)));
    }

    String distanceText() {
        return meters < 1000 ? meters + "m" : String.format(Locale.US, "%.1fkm", meters / 1000.0);
    }
}
