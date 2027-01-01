package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.List;

public class IntakeLogTest {

    private static IntakeLog.Dose dose(int id, String time, boolean done) {
        return new IntakeLog.Dose(id, time, "약" + id, "", done);
    }

    @Test
    public void keepsTakenPillsWhenAlarmsChange() {
        List<IntakeLog.Dose> merged = IntakeLog.merge(
                Arrays.asList(dose(1, "08:00", true), dose(2, "09:00", false), dose(3, "20:00", true)),
                Arrays.asList(dose(3, "21:00", false), dose(4, "07:00", false)));
        // 2번은 안 먹고 알람을 지움, 1번은 먹고 지움, 3번은 먹고 시간을 바꿈, 4번은 새 알람
        assertEquals(4, merged.size());
        assertEquals(4, merged.get(0).id);
        assertFalse(merged.get(0).done);
        assertEquals(1, merged.get(1).id);
        assertTrue(merged.get(1).done);
        assertEquals("20:00", merged.get(2).time);
        assertTrue(merged.get(2).done);
        assertEquals("21:00", merged.get(3).time); // 바꾼 시각의 약은 아직 안 먹음
        assertFalse(merged.get(3).done);
    }

    @Test
    public void deletesOnlyOneAccount() {
        List<IntakeLog.Dose> left = IntakeLog.without(Arrays.asList(
                new IntakeLog.Dose(1, "08:00", "내 약", "me", true),
                new IntakeLog.Dose(2, "08:00", "가족 약", "", true),
                new IntakeLog.Dose(3, "08:00", "남의 약", "other", true)), "me");
        assertEquals(2, left.size());
        assertEquals(2, left.get(0).id);
        assertEquals(3, left.get(1).id);
    }

    @Test
    public void keepsCheckWhenTimeIsSame() {
        List<IntakeLog.Dose> merged = IntakeLog.merge(
                Arrays.asList(dose(1, "08:00", true)), Arrays.asList(dose(1, "08:00", false)));
        assertEquals(1, merged.size());
        assertTrue(merged.get(0).done);
    }

    @Test
    public void skipsTimesAlreadyPastWhenSaved() {
        Calendar now = new GregorianCalendar(2027, Calendar.JANUARY, 1, 18, 0);
        long saved = new GregorianCalendar(2027, Calendar.JANUARY, 1, 15, 0).getTimeInMillis();
        assertTrue(IntakeLog.isPast(saved, now, "08:00"));
        assertFalse(IntakeLog.isPast(saved, now, "15:01"));
        long before = new GregorianCalendar(2026, Calendar.DECEMBER, 31, 15, 0).getTimeInMillis();
        assertFalse(IntakeLog.isPast(before, now, "08:00"));
        assertFalse(IntakeLog.isPast(0, now, "08:00")); // 예전에 저장한 알람
    }

    @Test
    public void tellsHowMuchWasTaken() {
        assertEquals(IntakeLog.NONE, IntakeLog.state(Collections.emptyList()));
        assertEquals(IntakeLog.NONE, IntakeLog.state(Arrays.asList(dose(1, "08:00", false))));
        assertEquals(IntakeLog.PART, IntakeLog.state(Arrays.asList(dose(1, "08:00", true), dose(2, "09:00", false))));
        assertEquals(IntakeLog.FULL, IntakeLog.state(Arrays.asList(dose(1, "08:00", true))));
    }
}
