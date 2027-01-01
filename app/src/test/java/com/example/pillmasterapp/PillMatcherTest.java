package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class PillMatcherTest {

    private final List<PillMatcher.Pill> pills = Arrays.asList(
            new PillMatcher.Pill("1", "가", "TYLENOL", "500", "장방형", "하양", null),
            new PillMatcher.Pill("2", "나", "AΛ분할선B", null, "원형", "노랑", "주황"));

    private String best(String front, String back, String shape, String color) {
        return PillMatcher.find(pills, front, back, shape, color, "", 20).get(0).pill.itemSeq;
    }

    @Test
    public void findsByTextShapeOrColor() {
        assertEquals("1", best("tylenol", "", "", ""));
        assertEquals("1", best("5OO", "", "", ""));      // O와 0은 헷갈려도 찾음
        assertEquals("2", best("AAB", null, null, null)); // 분할선 표시는 무시
        assertEquals("2", best("", "", "원형", ","));
        assertEquals("2", best("", "", "", "주황,"));
        assertTrue(PillMatcher.find(pills, "ZZZZ", "", "원형", "", "", 20).isEmpty());
    }

    @Test
    public void bothColorsBeatOneColor() {
        PillMatcher.Pill one = new PillMatcher.Pill("1", "한 색", "", "", "원형", "하양", "");
        PillMatcher.Pill two = new PillMatcher.Pill("2", "두 색", "", "", "원형", "하양", "파랑");
        assertEquals("2", PillMatcher.find(java.util.Arrays.asList(one, two), "", "", "", "하양,파랑", "하양,파랑", 5).get(0).pill.itemSeq);
        assertEquals(2, PillMatcher.find(java.util.Arrays.asList(one, two), "", "", "", "하양,", "", 5).size());
        // 사진에서 두 번째로 짐작한 색은 두 색으로 치지 않음
        assertEquals("1", PillMatcher.find(java.util.Arrays.asList(one, two), "", "", "", "하양,파랑,", "", 5).get(0).pill.itemSeq);
    }

    @Test
    public void partOfLongTextIsFoundBelowExact() {
        PillMatcher.Pill part = new PillMatcher.Pill("1", "일부", "Naxozol500/20", "", "", "", "");
        PillMatcher.Pill exact = new PillMatcher.Pill("2", "전부", "50020", "", "", "", "");
        java.util.List<PillMatcher.Match> found = PillMatcher.find(java.util.Arrays.asList(part, exact), "50020", "", "", "", "", 5);
        assertEquals("2", found.get(0).pill.itemSeq);
        assertEquals(2, found.size());

        // 앞면 끝과 뒷면 처음이 우연히 이어진 글자는 찾지 않음
        PillMatcher.Pill joined = new PillMatcher.Pill("3", "우연", "ABCD50", "020WXYZ", "", "", "");
        assertTrue(PillMatcher.find(Arrays.asList(joined), "50020", "", "", "", "", 5).isEmpty());
        assertEquals(1, PillMatcher.find(Arrays.asList(joined), "ABCD50020WXYZ", "", "", "", "", 5).size());
    }

    @Test
    public void onlyWholePrintIsKnown() {
        java.util.List<PillMatcher.Pill> one = Arrays.asList(new PillMatcher.Pill("1", "약", "R분할선10", "AB", "", "", ""));
        for (String t : new String[]{"R10", "AB", "R10AB"}) assertTrue(PillMatcher.hasPrint(one, t));
        for (String t : new String[]{"", null, "R1", "ABR10"}) assertFalse(PillMatcher.hasPrint(one, t));
    }
}
