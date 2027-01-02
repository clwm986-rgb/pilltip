package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.List;

public class VisitListTest {

    @Test
    public void writesTimes() {
        assertEquals("08:05 1개, 매일", VisitList.timeText("1111111", 8, 5, 1, true, ""));
        assertEquals("08:05 1개, 매일, 1월 9일까지", VisitList.timeText("1111111", 8, 5, 1, true, "2027-01-09"));
        assertEquals("20:00 0.5개, 월·수·일 (알림 꺼짐)", VisitList.timeText("1101000", 20, 0, 0.5, false, ""));
    }

    @Test
    public void listsCurrentAndPastPills() {
        VisitList.Med now = new VisitList.Med(1, "가정", "혈압약");
        now.current = true;
        now.times.add("08:00 1개, 매일");
        now.noLogin = true;
        now.planned = 10;
        now.taken = 8;
        VisitList.Med past = new VisitList.Med(2, "나정", "");
        past.planned = past.taken = 3;
        past.noLoginLog = true;
        VisitList.Med never = new VisitList.Med(3, "다정", "");
        never.planned = 3;
        List<VisitList.Row> rows = VisitList.rows(Arrays.asList(now, past, never), 10, false, new GregorianCalendar(2027, 0, 2));
        assertEquals(6, rows.size());
        assertEquals("2027년 1월 2일 작성", rows.get(0).sub);
        assertEquals("별칭 혈압약\n로그인 없이 등록한 약\n08:00 1개, 매일\n최근 30일 기록: 10회 중 8회 복용", rows.get(2).sub);
        assertEquals("나정", rows.get(4).text);
        assertEquals("로그인 없이 남긴 기록 포함\n최근 30일 기록: 3회 중 3회 복용", rows.get(4).sub);
        // 계정의 약을 못 읽었으면 비어 있어도 그렇다고 알림
        assertTrue(VisitList.rows(Collections.emptyList(), 0, false, new GregorianCalendar()).isEmpty());
        assertEquals(VisitList.Kind.NOTE, VisitList.rows(Collections.emptyList(), 0, true, new GregorianCalendar()).get(1).kind);
    }
}
