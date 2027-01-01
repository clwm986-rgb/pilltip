package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PillDbTest {

    @Test
    public void treatsSameNamesAlike() {
        assertEquals(PillDb.simple("타이레놀정500밀리그람"), PillDb.simple("타이레놀정 500밀리그램"));
        assertEquals(PillDb.simple("이지엔6 400mg"), PillDb.simple("이지엔6 400㎎"));
        assertEquals(PillDb.simple("쎄레브렉스"), PillDb.simple("세레브렉스"));
        assertEquals(PillDb.simple("푸로작"), PillDb.simple("프로작"));
    }
}
