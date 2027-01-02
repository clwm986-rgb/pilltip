package com.example.pillmasterapp;

/** 식약처 자료의 알약 하나. 자료에 없는 칸은 null. */
class Pill {

    static final String NO_INFO = "식약처 자료에 설명 없음\n의사 또는 약사와 상담 필요";

    long id; // 품목기준코드
    String name, company, imageUrl, rxType;
    PillCare care; // 임부금기와 노인주의. 읽지 못했으면 null
    String effect, howToUse, warning, caution, interaction, sideEffect, storage;

    String effectText() {
        return effect != null ? effect : NO_INFO;
    }

    String howToUseText() {
        return howToUse != null ? howToUse : NO_INFO;
    }

    String cautionText() {
        StringBuilder sb = new StringBuilder();
        add(sb, "경고", warning);
        add(sb, "주의", caution);
        add(sb, "함께 먹으면 안 되는 약과 음식", interaction);
        add(sb, "부작용", sideEffect);
        // 보관법만 있으면 주의사항이 있는 것처럼 보이지 않게 안내를 먼저 표시
        if (sb.length() == 0) sb.append(NO_INFO);
        add(sb, "보관법", storage);
        return sb.toString();
    }

    private static void add(StringBuilder sb, String title, String text) {
        if (text == null) return;
        if (sb.length() > 0) sb.append("\n\n");
        sb.append("[").append(title).append("]\n").append(text);
    }
}
