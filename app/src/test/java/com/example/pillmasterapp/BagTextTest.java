package com.example.pillmasterapp;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class BagTextTest {

    private static List<BagText.Found> find(BagText.Line... lines) {
        List<Pill> pills = new ArrayList<>();
        for (String name : new String[]{"타이레놀정500밀리그람(아세트아미노펜)", "타이레놀정160밀리그램(아세트아미노펜)",
                "아모잘탄정5/50밀리그램", "아모잘탄정5/100밀리그램", "아모잘탄큐정5/50/10밀리그램", "이지엔6이브연질캡슐", "가스모틴정5밀리그램(모사프리드)", "장약정"}) {
            Pill pill = new Pill();
            pill.id = pills.size() + 1;
            pill.name = name;
            pills.add(pill);
        }
        return new BagText(pills).find(Arrays.asList(lines));
    }

    private static BagText.Line line(String text, int left, int top) {
        return new BagText.Line(text, left, top, top + 20);
    }

    private static String ids(List<Pill> pills) {
        StringBuilder ids = new StringBuilder();
        for (Pill pill : pills) ids.append(pill.id);
        return ids.toString();
    }

    @Test
    public void findsNamesWithStrength() {
        List<BagText.Found> found = find(line("홍길동님 조제일 2027-01-02", 0, 0), line("1) 타이레놀정 500mg", 0, 50),
                line("[위장약] 가스모틴정5mg", 0, 100), line("아모잘탄 5/50mg", 0, 150), line("이지엔6이브 연질캡슐", 0, 200));
        assertEquals(4, found.size());
        assertEquals("1", ids(found.get(0).candidates));
        assertEquals("7", ids(found.get(1).candidates));
        assertEquals("3", ids(found.get(2).candidates));
        assertEquals("6", ids(found.get(3).candidates));
    }

    @Test
    public void leavesChoiceWhenUnsure() {
        List<BagText.Found> found = find(line("타이레놀정 1정 3회 3일", 0, 0), line("가스모팀정5mg", 0, 50));
        assertEquals("12", ids(found.get(0).candidates));
        assertEquals("7", ids(found.get(1).candidates));
        assertTrue(found.get(1).guessed);
    }

    @Test
    public void readsUseNearName() {
        List<BagText.Found> found = find(line("타이레놀정500mg", 0, 0), line("1정씩 3회 7일분", 300, 2),
                line("아모잘탄정5/50mg", 0, 50), line("1일 1회 아침 식후 30분", 0, 75), line("이지엔6이브연질캡슐", 0, 120), line("0.5  2  5", 300, 121));
        assertEquals(1, found.get(0).amount, 0);
        assertArrayEquals(new boolean[]{true, true, true, false}, found.get(0).slots);
        assertEquals(0, found.get(1).amount, 0);
        assertArrayEquals(new boolean[]{true, false, false, false}, found.get(1).slots);
        assertEquals(0.5, found.get(2).amount, 0);
        assertArrayEquals(new boolean[]{true, false, true, false}, found.get(2).slots);
    }

    @Test
    public void doesNotGuessWhenOnceADay() {
        BagText.Found found = new BagText.Found();
        assertTrue(BagText.parseUse(found, "1회 2정 1일 1회 30일분"));
        assertEquals(2, found.amount, 0);
        assertArrayEquals(new boolean[4], found.slots);
    }

    /** 타이레놀정500mg 아래에 use를 적은 봉투에서 읽은 개수와 시간. 예: "0.5 OO--" */
    private static String use(String use) {
        BagText.Found found = find(line("타이레놀정500mg", 0, 0), line(use, 0, 25)).get(0);
        StringBuilder text = new StringBuilder(Stock.number(found.amount)).append(' ');
        for (boolean slot : found.slots) text.append(slot ? 'O' : '-');
        return found.notDaily ? "매일 아님 " + text.substring(text.length() - 4) : text.toString();
    }

    @Test
    public void readsAmountOnlyWhenClear() {
        assertEquals("0.5 O-O-", use("1/2정씩 2회"));
        assertEquals("0.5 O-O-", use("½정씩 2회"));
        assertEquals("0.5 OOO-", use("반정씩 1일 3회"));
        assertEquals("0 O---", use("1일 1회 7 일분 아침"));
        assertEquals("0 ----", use("1 1/2정씩 2회"));
        assertEquals("0 O-O-", use("아침 1정 저녁 2정"));
        assertEquals("0 ----", use("1일 1회 30정"));
    }

    @Test
    public void leavesTimesEmptyWhenUnclearOrNotDaily() {
        assertEquals("0 ----", use("1일 3회 아침 식후"));
        assertEquals("1 OOO-", use("1정씩 3회 2주분"));
        for (String text : new String[]{"일주일에 2회 1정씩", "주 2회 1정씩", "격일 1정씩 아침", "2일 1회 1정 아침", "1정씩 필요시"}) {
            assertEquals(text, "매일 아님 ----", use(text));
        }
    }

    @Test
    public void asksWhenStrengthOrKindDiffers() {
        for (String name : new String[]{"가스모틴정25mg", "가스모틴 서방정15mg", "가스모틴정 서방정 5mg"}) {
            BagText.Found found = find(line(name, 0, 0)).get(0);
            assertEquals(name, "7", ids(found.candidates));
            assertTrue(name, found.unsure);
        }
        assertFalse(find(line("가스모틴정5mg 아침 1정", 0, 0)).get(0).unsure);
    }

    @Test
    public void doesNotTakeUseOfOtherPill() {
        List<BagText.Found> found = find(line("가스모틴정5mg", 0, 0), line("모르는약정10mg", 0, 25), line("1정씩 3회", 0, 50));
        assertEquals(0, found.get(0).amount, 0);
        assertArrayEquals(new boolean[4], found.get(0).slots);

        // 나란히 적힌 두 약
        for (BagText.Found one : find(line("가스모틴정5mg", 0, 0), line("타이레놀정500mg", 300, 0), line("아침 1정", 0, 25), line("저녁 2정", 300, 25))) {
            assertEquals(0, one.amount, 0);
            assertArrayEquals(new boolean[4], one.slots);
        }
        assertEquals(2, find(line("가스모틴정5mg 아침 1정 타이레놀정500mg 저녁 2정", 0, 0)).size());
    }

    @Test
    public void usesLaterLineWithStrength() {
        List<BagText.Found> found = find(line("타이레놀정", 0, 0), line("타이레놀정500mg", 0, 60), line("1정씩 2회", 0, 85));
        assertEquals(1, found.size());
        assertEquals("1", ids(found.get(0).candidates));
        assertEquals(1, found.get(0).amount, 0);
    }

    @Test
    public void leavesEverythingEmptyWhenSomethingIsUnknown() {
        for (String text : new String[]{"총 7정 1일 1회 아침", "1회 1~2정씩 1일 3회", "1회 1과 1/2정씩 2회", "1회 1정 1일 2~3회",
                "1회 0.5 1일 2회", "1정씩 3회 총 21정", "아침 1정 저녁 두 알", "1일 3회 8시간마다 1정씩"}) {
            assertEquals(text, "0 ----", use(text));
        }
        assertEquals("0 O---", use("1일 1회 7정 아침")); // 총 개수일 수 있음
        assertEquals("매일 아님 ----", use("1정씩 주 2회"));
        for (String text : new String[]{"1회 1정씩 1일 3회 식후 30분 7일분", "１정씩　３회 ７일분", "1회 1정 1일 3회 아침, 점심, 저녁 식후 30분 2주분", "1 3 7"}) {
            assertEquals(text, "1 OOO-", use(text));
        }
    }

    @Test
    public void readsParenthesesAndNextLine() {
        String name = "타이레놀정500mg";
        assertUse("매일 아님 ----", find(line(name + " (필요시) 1정씩 3회", 0, 0)));
        assertUse("매일 아님 ----", find(line("필요시 " + name + " 1정씩 3회", 0, 0)));
        assertUse("1 OO--", find(line(name + "(아세트아미노펜) 1정씩 2회 (아침, 점심)", 0, 0)));
        assertUse("매일 아님 ----", find(line(name + " 1정씩 2회", 0, 0), line("격일", 0, 25)));
        assertUse("1 OO--", find(line(name + " 1정씩 2회", 0, 0), line("아침 점심", 0, 25)));
        assertUse("1 ----", find(line(name + " 1정씩 아침", 0, 0), line("저녁", 0, 25)));
    }

    private static void assertUse(String expected, List<BagText.Found> found) {
        assertEquals(1, found.size());
        StringBuilder text = new StringBuilder(Stock.number(found.get(0).amount)).append(' ');
        for (boolean slot : found.get(0).slots) text.append(slot ? 'O' : '-');
        assertEquals(expected, found.get(0).notDaily ? "매일 아님 " + text.substring(text.length() - 4) : text.toString());
    }

    @Test
    public void doesNotTakeUseOfUnknownPillInSameLine() {
        assertUse("0 ----", find(line("가스모틴정5mg 모르는약정10mg 저녁 2정", 0, 0)));
        assertUse("1 OOO-", find(line("가스모틴정5mg 흰색 필름코팅정", 0, 0), line("1정씩 3회", 300, 2)));
    }

    @Test
    public void keepsWarningWhenStrengthOrKindDiffers() {
        List<BagText.Found> found = find(line("가스모틴정25mg 아침 2정", 0, 0), line("가스모틴정5mg", 0, 25));
        assertEquals(2, found.size());
        assertTrue(found.get(0).unsure);
        assertFalse(found.get(1).unsure);
        assertEquals(0, found.get(1).amount, 0);

        assertTrue(find(line("가스모틴정(서방정)5mg", 0, 0)).get(0).unsure);
        assertTrue(find(line("가스모틴정 서방정", 0, 0), line("가스모틴정5mg", 0, 25)).get(0).unsure);
        assertTrue(find(line("가스모틴정5mcg", 0, 0)).get(0).unsure);
        assertTrue(find(line("가스모틴정2 5mg", 0, 0)).get(0).unsure);
        assertFalse(find(line("가스모틴정5000mcg", 0, 0)).get(0).unsure);
        assertFalse(find(line("가스모틴정0.005g", 0, 0)).get(0).unsure);
    }

    private static int days(String use) {
        return find(line("타이레놀정500mg", 0, 0), line(use, 0, 25)).get(0).days;
    }

    @Test
    public void readsDaysOnlyWhenClear() {
        for (String text : new String[]{"1회 1정 1일 3회 7일분", "1정씩 3회 7일", "1 3 7", "7일분 1정씩 3회", "1정씩 3회 7일간", "1정씩 3회 1주분"}) {
            assertEquals(text, 7, days(text));
        }
        for (String text : new String[]{"1정씩 3회", "1정씩 3회 총 7일분", "1정씩 3회 5~7일분", "1정씩 3회 3일분 7일분", "격일 1정씩 7일분",
                "1정씩 3회 7일분 통증 시", "1정씩 3회 1개월분", "3일 1정씩 3회", "1정씩 3회 400일분", "1정씩 3회 7일  후 재방문"}) {
            assertEquals(text, 0, days(text));
        }
    }

    @Test
    public void leavesEmptyWhenWordsAreUnknown() {
        for (String text : new String[]{"1일 3정 3회 분복", "1회 1정 1일 3회 (두통 시)", "1회 1정 1일 3회 (열날 때)", "1일 1회 아침 1정 (월·수·금)",
                "1회 1정 1일 3회 평일만", "1회 1정 1일 3회 증상이 있을 때만"}) {
            assertEquals(text, "0 ----", use(text));
            assertUse("0 ----", find(line("타이레놀정500mg " + text, 0, 0)));
        }
        assertUse("0 ----", find(line("타이레놀정500mg 1정씩 3회", 0, 0), line("통증이 있을 때만 복용", 0, 25)));
        assertUse("0 ----", find(line("타이레놀정500mg", 0, 0), line("두통 시", 0, 25), line("1정씩 3회 7일분", 0, 50)));
        for (String text : new String[]{"통증이 있으면 복용", "아프면 복용", "열이 나면 복용하세요", "필요하면 복용", "두통이 있는 경우 복용",
                "통증이 있을 시에는 복용", "증상이 심하면 드세요", "통증이 있으시면 복용", "(아프면)", "통증이 있을 경우에는 1정"}) {
            assertEquals(text, "0 ----", use("1회 1정 1일 3회 3일분 " + text));
            BagText.Found below = find(line("타이레놀정500mg", 0, 0), line("1회 1정 1일 3회 3일분", 0, 25), line(text, 0, 50)).get(0);
            assertUse("0 ----", Collections.singletonList(below));
            assertEquals(text, 0, below.days);
        }
        for (String text : new String[]{"이상이 있으면 의사와 상의", "증상이 심하면 내원", "두드러기가 있으면 복용을 중단하세요", "위장장애가 있으면 복용 중지",
                "임신 중인 경우 복용 전 상의", "졸음이 있는 경우 운전 주의", "간질환이 있는 경우 복용하지 마세요"}) {
            assertUse("1 OOO-", find(line("타이레놀정500mg", 0, 0), line("1회 1정 1일 3회 3일분", 0, 25), line(text, 0, 50)));
        }
        assertEquals("1 OOO-", use("1일 3회 매 식후 30분에 물과 함께 1정씩 복용하세요"));
    }

    @Test
    public void readsStrengthOnlyRightAfterName() {
        List<BagText.Found> found = find(line("가스모틴정 아침 1정 타이레놀정500mg 저녁 1정", 0, 0));
        assertEquals(2, found.size());
        for (BagText.Found one : found) assertEquals(0, one.amount, 0);
        assertEquals(2, find(line("가스모틴정 타이레놀정500mg 저녁 1정", 0, 0)).size());
        assertEquals("0 ----", use("1-2정씩 1일 2회"));
        assertTrue(find(line("가스모틴정2 .5mg", 0, 0)).get(0).unsure);
        assertUse("1 OOO-", find(line("가스모틴정5mg, 1일 3회 1정씩", 0, 0)));
    }

    @Test
    public void readsTimesBeforeName() {
        assertUse("1 OO--", find(line("아침 점심 식후 가스모틴정5mg 1정씩 1일 2회", 0, 0)));
    }
}
