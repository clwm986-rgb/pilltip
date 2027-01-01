package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Calendar;
import java.util.GregorianCalendar;

public class PharmacyTest {

    private static int at(int hour, int minute) {
        return hour * 60 + minute;
    }

    @Test
    public void knowsWhenItIsOpen() {
        assertEquals(Pharmacy.BEFORE, Pharmacy.state("0900-2100", null, at(8, 59)));
        assertEquals(Pharmacy.OPEN, Pharmacy.state("0900-2100", null, at(9, 0)));
        assertEquals(Pharmacy.CLOSED, Pharmacy.state("0900-2100", null, at(21, 0)));
        assertEquals(Pharmacy.UNKNOWN, Pharmacy.state(null, "0900-2100", at(12, 0)));
    }

    @Test
    public void staysOpenPastMidnight() {
        for (String late : new String[]{"1800-0200", "1800-2600"}) { // 자료에 두 가지로 적힘
            assertEquals(Pharmacy.OPEN, Pharmacy.state(late, null, at(23, 0)));
            assertEquals(Pharmacy.OPEN, Pharmacy.state("0900-2100", late, at(1, 59)));
            assertEquals(Pharmacy.BEFORE, Pharmacy.state("0900-2100", late, at(2, 0)));
            assertEquals("18:00 ~ 다음 날 02:00", Pharmacy.hours(late, null, at(23, 0)));
            assertEquals("02:00까지", Pharmacy.hours("0900-2100", late, at(1, 0)));
        }
        assertEquals("24시간", Pharmacy.hours("0000-2400", null, at(1, 0)));
        assertEquals(Pharmacy.OPEN, Pharmacy.state("0900-2400", "0900-2400", at(23, 59)));
        assertEquals(Pharmacy.BEFORE, Pharmacy.state("0900-2400", "0900-2400", 0));
    }

    @Test
    public void ignoresBrokenHours() {
        for (String bad : new String[]{"", "0900", "9:00-18:00", "0900-0900", "0970-1800", "9900-1800", "0900-0800"}) {
            assertNull(Pharmacy.range(bad));
        }
    }

    @Test
    public void usesHolidayHours() {
        assertEquals(8, Pharmacy.column(new GregorianCalendar(2027, Calendar.JANUARY, 1)));
        assertEquals(6, Pharmacy.column(new GregorianCalendar(2027, Calendar.JANUARY, 2))); // 토요일
        assertEquals(7, Pharmacy.column(new GregorianCalendar(2027, Calendar.JANUARY, 3)));
        assertEquals(1, Pharmacy.column(new GregorianCalendar(2027, Calendar.JANUARY, 4)));
    }

    @Test
    public void measuresDistance() {
        // 서울시청에서 서울역까지 약 1.2km
        assertEquals(1200, Pharmacy.meters(37.5663, 126.9779, 37.5559, 126.9723), 100);
    }
}
