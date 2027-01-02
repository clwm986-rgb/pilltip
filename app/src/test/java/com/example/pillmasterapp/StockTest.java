package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;

public class StockTest {

    private static final int FRIDAY = 5;
    private static final Calendar NEW_YEAR = new GregorianCalendar(2027, Calendar.JANUARY, 1);

    private static Stock.Plan plan(String days, double amount, boolean dueToday) {
        return new Stock.Plan(days, amount, dueToday, Stock.NO_PLAN);
    }

    private static int last(double left, Stock.Plan... plans) {
        return Stock.lastDay(left, FRIDAY, Arrays.asList(plans));
    }

    @Test
    public void countsDaysUntilPillsRunOut() {
        assertEquals(3, last(3, plan("1111111", 1, false)));   // 오늘 것은 먹음
        assertEquals(2, last(3, plan("1111111", 1, true)));
        assertEquals(0, last(3, plan("1111111", 1, true), plan("1111111", 2, true)));
        assertEquals(-1, last(1, plan("1111111", 2, true)));
        assertEquals(1, last(1, plan("1111111", 0.5, true)));
        assertEquals(7, last(1, plan("0000010", 1, false)));   // 금요일마다
        assertEquals(366, last(9999, plan("1111111", 1, true)));
        assertEquals(Stock.NO_PLAN, Stock.lastDay(5, FRIDAY, Collections.emptyList()));
        assertEquals(2, last(0.3, plan("1111111", 0.1, true))); // 소수 오차
    }

    @Test
    public void tellsWhenPillsRunOut() {
        assertEquals("3개 남음 · 1월 4일까지", new Stock(3, 3).text(NEW_YEAR));
        assertEquals("0.5개 남음 · 오늘까지", new Stock(0.5, 0).text(NEW_YEAR));
        assertEquals("1개 남음 · 곧 부족", new Stock(1, -1).text(NEW_YEAR));
        assertEquals("남은 약 없음", new Stock(0, -1).text(NEW_YEAR));
        assertEquals("24개 남음", new Stock(24, 24).text(NEW_YEAR));
        assertEquals("5개 남음", new Stock(5, Stock.NO_PLAN).text(NEW_YEAR));
        assertTrue(new Stock(3, 3).soon());
        assertFalse(new Stock(4, 4).soon());
        assertTrue(new Stock(0, Stock.NO_PLAN).soon());
    }

    @Test
    public void findsSamePill() {
        assertTrue(Stock.samePill(1, "가정", "아침", 1, "가정", "저녁"));
        assertFalse(Stock.samePill(1, "가정", "약", 2, "가정", "약"));
        assertTrue(Stock.samePill(0, "가정", "", 1, "가정", "")); // 예전 알람은 번호가 없음
        assertFalse(Stock.samePill(0, "", "약", 1, "가정", "약"));
        assertTrue(Stock.samePill(0, "", "약", 0, "", "약"));
        assertFalse(Stock.samePill(0, "", "약", 0, "", "다른 약"));
    }

    @Test
    public void joinsCareReasons() {
        PillCare care = new PillCare();
        assertEquals(null, care.banner());
        care.add(PillCare.PREGNANT, "가", "위험");
        care.add(PillCare.PREGNANT, "나", "");
        assertEquals("임산부 주의", care.banner());
        assertEquals("고령자 주의 정보 미확인\n의사 또는 약사와 상담 필요", PillCare.notChecked(care));
        care.similar.add(PillCare.SENIOR);
        assertEquals("임산부 주의 · 고령자 상담 필요", care.banner());
        assertEquals(null, PillCare.notChecked(care));
        care.similar.clear();
        assertEquals("가: 위험\n나: 자료에 사유 미기재", care.reasons.get(PillCare.PREGNANT));
        care.add(PillCare.SENIOR, "가", "");
        assertEquals("임산부·고령자 주의", care.banner());
        assertEquals("", care.unknown());

        PillCare missing = new PillCare();
        assertEquals("임산부·고령자 주의 정보 미확인\n의사 또는 약사와 상담 필요", PillCare.notChecked(missing));
        assertEquals("임산부·고령자 주의 정보 미확인\n의사 또는 약사와 상담 필요", PillCare.notChecked(null));
        assertEquals("임부금기·노인주의", missing.unknown());
        missing.similar.add(PillCare.SENIOR);
        assertEquals("고령자 상담 필요", missing.banner());
    }

    private static double mark(IntakeLog.Dose dose, boolean done, double left, double amount, long counted) {
        dose.done = done;
        return left + Stock.change(dose, "2027-01-01", amount, counted, "2027-01-01");
    }

    @Test
    public void keepsCountWhenCheckIsToggled() {
        IntakeLog.Dose dose = new IntakeLog.Dose(1, "08:00", "약", "", false);
        assertEquals(9, mark(dose, true, 10, 1, 7), 0);
        // 표시한 뒤 한 번에 2개로 바꿔도 그때 뺀 1개를 그대로 씀
        assertEquals(10, mark(dose, false, 9, 2, 7), 0);
        assertEquals(9, mark(dose, true, 10, 2, 7), 0);
        // 표시해 둔 채 30개로 새로 적음
        assertEquals(30, mark(dose, false, 30, 2, 8), 0);
        assertEquals(30, mark(dose, true, 30, 2, 8), 0);
        // 표시를 풀어 둔 채 새로 적으면 다음 표시부터 뺌
        assertEquals(30, mark(dose, false, 30, 2, 8), 0);
        assertEquals(18, mark(dose, true, 20, 2, 9), 0);

        // 1개 남았을 때 둘 다 표시하고 하나만 풀면 0개
        IntakeLog.Dose morning = new IntakeLog.Dose(1, "08:00", "약", "", false);
        IntakeLog.Dose evening = new IntakeLog.Dose(2, "20:00", "약", "", false);
        double left = mark(evening, true, mark(morning, true, 1, 1, 7), 1, 7);
        assertEquals("남은 약 없음", new Stock(left, -1).text(NEW_YEAR));
        assertEquals(0, mark(morning, false, left, 1, 7), 0);

        // 개수를 적기 전날 것은 빼지 않음
        IntakeLog.Dose yesterday = new IntakeLog.Dose(1, "08:00", "약", "", true);
        assertEquals(0, Stock.change(yesterday, "2026-12-31", 1, 7, "2027-01-01"), 0);
    }

    @Test
    public void keepsUsedCountWhenAlarmIsEdited() {
        IntakeLog.Dose old = new IntakeLog.Dose(1, "08:00", "약", "", true);
        old.used = 2;
        old.counted = 7;
        IntakeLog.Dose merged = IntakeLog.merge(Collections.singletonList(old),
                Collections.singletonList(new IntakeLog.Dose(1, "09:00", "약", "", false))).get(0);
        assertEquals(2, merged.used, 0);
        assertEquals(7, merged.counted);

        old.done = false; // 표시를 풀어도 뺐던 개수는 남음
        merged = IntakeLog.merge(Collections.singletonList(old),
                Collections.singletonList(new IntakeLog.Dose(1, "08:00", "약", "", false))).get(0);
        assertFalse(merged.done);
        assertEquals(2, merged.used, 0);
    }

    @Test
    public void doesNotWarnWhenEnoughUntilTheEnd() {
        assertEquals(Stock.ENOUGH, last(6, new Stock.Plan("1111111", 2, true, 2)));   // 오늘, 내일, 모레 2개씩
        assertEquals(1, last(5, new Stock.Plan("1111111", 2, true, 2)));              // 하나 모자람
        assertEquals(Stock.ENOUGH, last(0, new Stock.Plan("1111111", 2, false, 0)));  // 마지막 날 다 먹음
        assertEquals(Stock.ENOUGH, last(0, new Stock.Plan("1111111", 2, false, -3))); // 이미 끝남
        assertEquals(3, last(5, new Stock.Plan("1111111", 1, false, 2), plan("1111111", 1, false)));
        assertFalse(new Stock(0, Stock.ENOUGH).soon());
    }
}
