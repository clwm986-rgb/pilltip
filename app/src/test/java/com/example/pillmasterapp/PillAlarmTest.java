package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.GregorianCalendar;

public class PillAlarmTest {

    // 2027-01-01은 금요일
    private final Calendar friday9am = new GregorianCalendar(2027, Calendar.JANUARY, 1, 9, 0, 0);

    private int nextDate(int hour, String days) {
        return PillAlarm.nextTime(friday9am, hour, 0, days, 0).get(Calendar.DAY_OF_MONTH);
    }

    @Test
    public void picksTheCheckedWeekday() {
        assertEquals(1, nextDate(10, "0000010")); // 금요일, 아직 안 지남
        assertEquals(8, nextDate(8, "0000010"));  // 금요일, 이미 지남
        assertEquals(8, nextDate(9, "0000010"));  // 방금 울린 알람은 다음 주로
        assertEquals(2, nextDate(8, "0000001"));  // 토요일
        assertEquals(3, nextDate(8, "1000000"));  // 일요일
        assertEquals(4, nextDate(8, "0101000"));  // 월, 수
        assertNull(PillAlarm.nextTime(friday9am, 8, 0, "0000000", 0));
    }

    @Test
    public void doesNotRingTheSameTimeTwice() {
        long rang = PillAlarm.nextTime(friday9am, 10, 0, "1111111", 0).getTimeInMillis();
        assertEquals(2, PillAlarm.nextTime(friday9am, 10, 0, "1111111", rang).get(Calendar.DAY_OF_MONTH));
        Calendar daysBack = (Calendar) friday9am.clone();
        daysBack.add(Calendar.DATE, -5);
        assertEquals(8, PillAlarm.nextTime(daysBack, 10, 0, "0000010", rang).get(Calendar.DAY_OF_MONTH));
        assertEquals(8, PillAlarm.nextTime(friday9am, 10, 0, "0000010", rang).get(Calendar.DAY_OF_MONTH));
    }

    @Test
    public void ringsLateAlarmOnce() {
        long due = friday9am.getTimeInMillis();
        assertTrue(PillAlarm.isLate(due, 0, due + 1000));
        assertFalse(PillAlarm.isLate(due, due, due + 1000));        // 이미 울림
        assertFalse(PillAlarm.isLate(due, 0, due - 1000));          // 아직 전
        assertFalse(PillAlarm.isLate(due, 0, due + 11 * 60 * 1000)); // 너무 늦음
        assertFalse(PillAlarm.isLate(0, 0, due));                   // 예약한 적 없음
    }

    @Test
    public void showsOnlyOwnAlarms() {
        assertTrue(PillAlarm.isMine("", "a"));
        assertTrue(PillAlarm.isMine("a", "a"));
        assertFalse(PillAlarm.isMine("a", "b"));
        assertFalse(PillAlarm.isMine("a", ""));
    }

    @Test
    public void sharesDayOnlyWhenSameWeekday() {
        assertTrue(PillAlarm.shareDay("0100010", "0000011"));
        assertFalse(PillAlarm.shareDay("0111110", "1000001"));
        assertFalse(PillAlarm.shareDay("0000000", "1111111"));
    }

    @Test
    public void ringsEveryTimeForTheGivenDays() {
        assertEquals("2027-01-07", PillAlarm.endDay(friday9am, 18, 30, 7)); // 오늘 저녁부터 7번
        assertEquals("2027-01-08", PillAlarm.endDay(friday9am, 8, 0, 7));   // 오늘 아침은 지나 내일부터 7번
        assertEquals("2027-01-01", PillAlarm.endDay(friday9am, 18, 30, 1));
        assertEquals("2027-03-01", PillAlarm.endDay(friday9am, 18, 30, 60));
    }

    @Test
    public void addsDaysToTheAlarmAlreadyThere() {
        long rang = PillAlarm.nextTime(friday9am, 18, 30, "1111111", 0).getTimeInMillis();
        assertEquals("2027-01-12", PillAlarm.laterEnd(friday9am, 18, 30, "1111111", 0, "2027-01-05", 7)); // 먼저 받은 약이 남음
        assertEquals("2027-01-08", PillAlarm.laterEnd(friday9am, 18, 30, "1111111", 0, "2027-01-01", 7)); // 오늘 저녁 것이 남음
        assertEquals("2027-01-08", PillAlarm.laterEnd(friday9am, 8, 0, "1111111", 0, "2027-01-01", 7));   // 오늘 아침이 마지막이었음
        assertEquals("2027-01-08", PillAlarm.laterEnd(friday9am, 18, 30, "1111111", rang, "2027-01-01", 7)); // 마지막 것이 막 울림
        assertEquals("2027-01-11", PillAlarm.laterEnd(friday9am, 18, 30, "0101010", 0, "2027-01-04", 3)); // 월수금만
    }

    @Test
    public void countsDaysLeft() {
        assertEquals(0, PillAlarm.daysLeft("2027-01-01", friday9am));
        assertEquals(7, PillAlarm.daysLeft("2027-01-08", friday9am));
        assertEquals(-1, PillAlarm.daysLeft("2026-12-31", friday9am));
        assertEquals(Stock.NO_PLAN, PillAlarm.daysLeft("", friday9am)); // 예전에 저장한 알람
        assertEquals("1월 9일", PillAlarm.dayText("2027-01-09"));
    }
}
