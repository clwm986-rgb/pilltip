package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PillTest {

    @Test
    public void missingInfoSaysSo() {
        Pill p = new Pill();
        assertEquals(Pill.NO_INFO, p.effectText());
        assertEquals(Pill.NO_INFO, p.howToUseText());
        assertEquals(Pill.NO_INFO, p.cautionText());

        // 보관법만 있어도 주의사항이 없다는 안내는 남는다
        p.storage = "실온 보관";
        assertTrue(p.cautionText().startsWith(Pill.NO_INFO));

        p.warning = "경고문";
        assertEquals("[경고]\n경고문\n\n[보관법]\n실온 보관", p.cautionText());
    }
}
