package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BarcodeFindTest {

    @Test
    public void readsProductNumber() {
        assertEquals(88064690257L, BarcodeFind.product("8806469025705"));
        assertEquals(88064690257L, BarcodeFind.product("010880646902570517290101" + "10AB12"));
        assertEquals(88064690257L, BarcodeFind.product("\u001d0118806469025702")); // 묶음 상자
        assertEquals(88064690257L, BarcodeFind.product("]d20108806469025705"));
        assertEquals(0, BarcodeFind.product("4901234567894"));
        assertEquals(0, BarcodeFind.product("https://example.com/8806469025705"));
        assertEquals(0, BarcodeFind.product(null));
    }
}
