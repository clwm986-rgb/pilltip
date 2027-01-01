package com.example.pillmasterapp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 약 설명 글을 화면에 보여 줄 카드로 나눈다. 글은 빼거나 고치지 않는다. */
class PillCards {

    /** 자료에 부작용 대신 들어 있는 안내 글 */
    static final String LEFT_OUT = "나머지 내용은 앱에 담지 않았";
    static final String LEFT_OUT_NOTICE =
            "이상반응, 일반적 주의 등 나머지 내용은 앱에 없음\n약 설명서 또는 의사, 약사에게 확인 필요";

    // "1. 제목", "1.1. 제목". "2.5 mg"처럼 점 뒤가 숫자인 줄은 제목이 아님
    private static final Pattern HEAD = Pattern.compile("(\\d+)\\.(\\d+\\.)*\\s*(?!\\d)\\S.*");
    private static final int HEAD_LENGTH = 60;
    private static final Pattern STUCK = Pattern.compile("(?<=[다오]\\.)(?=[가-힣])");
    private static final Pattern MUST_SEE = Pattern.compile("(투여|복용|사용)(\\(.*?\\))?하지 ?말|금기");

    static class Card {
        String title; // 없으면 null
        List<String> lines = new ArrayList<>();
        boolean warning, notice, folds, open = true;

        Card(String title) {
            this.title = title;
        }
    }

    static List<Card> effect(Pill pill) {
        return pill.effect == null ? new ArrayList<>() : split(pill.effect, null);
    }

    /** 주의할 점을 알려 주는 글이 하나라도 있는지. 보관법과 안내만 있으면 없는 것으로 본다. */
    static boolean hasCaution(Pill pill) {
        return pill.warning != null || pill.caution != null || pill.interaction != null
                || (pill.sideEffect != null && !pill.sideEffect.contains(LEFT_OUT));
    }

    static List<Card> caution(Pill pill) {
        List<Card> cards = new ArrayList<>();
        if (pill.warning != null) cards.add(warning(pill.warning));

        List<Card> body = new ArrayList<>();
        if (pill.caution != null) body.addAll(split(pill.caution, "주의"));
        if (pill.interaction != null) body.addAll(split(pill.interaction, "같이 먹으면 안 되는 약과 음식"));
        boolean numbered = false;
        for (Card card : body) numbered |= number(card) > 0;
        if (numbered) {
            Collections.sort(body, (a, b) -> Integer.compare(number(a), number(b)));
        }

        boolean leftOut = pill.sideEffect != null && pill.sideEffect.contains(LEFT_OUT);
        if (pill.sideEffect != null && !leftOut) body.add(whole("부작용", pill.sideEffect));
        if (pill.storage != null) body.add(whole("보관법", pill.storage));

        // 긴 글은 첫 카드와 먹으면 안 되는 경우만 펼쳐 둠
        for (int i = 0; numbered && i < body.size(); i++) {
            Card card = body.get(i);
            card.folds = !card.lines.isEmpty();
            card.open = i == 0 || MUST_SEE.matcher(card.title).find();
        }
        cards.addAll(body);

        if (leftOut) {
            Card notice = new Card(null);
            notice.notice = true;
            notice.lines.add(LEFT_OUT_NOTICE);
            cards.add(notice);
        }
        return cards;
    }

    private static Card warning(String text) {
        Card all = new Card("경고");
        List<Card> parts = split(text, null);
        for (int i = 0; i < parts.size(); i++) {
            Card part = parts.get(i);
            if (i == 0 && part.title != null) all.title = part.title;
            else if (part.title != null) all.lines.add(part.title);
            all.lines.addAll(part.lines);
        }
        all.warning = true;
        return all;
    }

    private static Card whole(String title, String text) {
        Card card = new Card(title);
        card.lines.addAll(lines(text));
        return card;
    }

    /** "1. 제목" 줄마다 나눈다. 제목 앞의 글은 firstTitle 카드가 된다. */
    static List<Card> split(String text, String firstTitle) {
        List<Card> cards = new ArrayList<>();
        for (String line : lines(text)) {
            if (line.length() <= HEAD_LENGTH && HEAD.matcher(line).matches()) {
                cards.add(new Card(line));
            } else {
                if (cards.isEmpty()) cards.add(new Card(firstTitle));
                cards.get(cards.size() - 1).lines.add(line);
            }
        }
        return cards;
    }

    private static List<String> lines(String text) {
        List<String> lines = new ArrayList<>();
        for (String line : STUCK.matcher(text).replaceAll("\n").split("\n")) {
            if (!line.trim().isEmpty()) lines.add(line.trim());
        }
        return lines;
    }

    private static int number(Card card) {
        Matcher m = HEAD.matcher(card.title == null ? "" : card.title);
        return m.matches() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** 들여쓰기 단계: "(1)"은 2, "1)"과 "-", "가."는 1, 나머지는 0 */
    static int level(String line) {
        if (line.matches("(?s)\\(\\d+\\).*")) return 2;
        return line.matches("(?s)(\\d+\\)|-|[가나다라마바사아자차카타파하]\\. ).*") ? 1 : 0;
    }
}
