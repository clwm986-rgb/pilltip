package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class PillCardsTest {

    @Test
    public void splitsAtNumberedTitles() {
        List<PillCards.Card> cards = PillCards.split("앞글\n1. 가\n1) 나\n2.5 mg 복용한다.다음 문장\n2.  다\n라", null);
        assertEquals(3, cards.size());
        assertEquals("앞글", cards.get(0).lines.get(0));
        assertEquals("1. 가", cards.get(1).title);
        assertEquals("[1) 나, 2.5 mg 복용한다., 다음 문장]", cards.get(1).lines.toString());
        assertEquals("2.  다", cards.get(2).title);
    }

    @Test
    public void longCautionFoldsAllButMustSee() {
        Pill p = new Pill();
        p.warning = "1. 경고\n위험";
        p.caution = "2. 다음 환자에는 투여하지 말 것\n가\n6. 임부에 대한 투여\n나\n7. 이 약을 복용(사용)하지 말 것\n다";
        p.interaction = "5. 상호작용\n라";
        p.sideEffect = "이상반응, 일반적 주의 등 나머지 내용은 앱에 담지 않았어요.";
        List<PillCards.Card> cards = PillCards.caution(p);
        assertEquals(6, cards.size());
        assertTrue(cards.get(0).warning && !cards.get(0).folds);
        assertTrue(cards.get(1).open);
        assertEquals("5. 상호작용", cards.get(2).title);
        assertFalse(cards.get(2).open);
        assertFalse(cards.get(3).open);
        assertTrue(cards.get(4).open);
        assertTrue(cards.get(5).notice);
        assertTrue(PillCards.hasCaution(p));
    }

    @Test
    public void shortCautionStaysOpenAndStorageAloneIsNotCaution() {
        Pill p = new Pill();
        p.storage = "실온 보관";
        p.sideEffect = "나머지 내용은 앱에 담지 않았어요.";
        assertFalse(PillCards.hasCaution(p));
        p.caution = "주의 글";
        p.sideEffect = "두통";
        List<PillCards.Card> cards = PillCards.caution(p);
        assertEquals("주의", cards.get(0).title);
        assertEquals("부작용", cards.get(1).title);
        assertFalse(cards.get(1).folds);
    }
}
