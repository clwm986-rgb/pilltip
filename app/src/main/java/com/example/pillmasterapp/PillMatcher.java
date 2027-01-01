package com.example.pillmasterapp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** 글자, 모양, 색으로 식약처 자료(pills.db)에서 후보 약을 고른다. */
public class PillMatcher {

    public static class Pill {
        public final String itemSeq, name;
        final String front, back, shape, color, printFront, printBack;

        /** pills.db의 칸을 그대로 넣는다. null이어도 된다. */
        public Pill(String itemSeq, String name, String printFront, String printBack,
                    String shape, String color1, String color2) {
            this.itemSeq = itemSeq;
            this.name = name;
            this.printFront = printFront == null ? "" : printFront;
            this.printBack = printBack == null ? "" : printBack;
            front = norm(printFront);
            back = norm(printBack);
            this.shape = shape == null ? "" : shape;
            color = color1 + "," + color2;
        }
    }

    public static class Match {
        public final Pill pill;
        public final double score;

        Match(Pill pill, double score) {
            this.pill = pill;
            this.score = score;
        }
    }

    /**
     * 점수가 높은 순서로 최대 limit개. 모르는 칸은 null이나 ""로 둔다.
     * shape와 color는 "노랑,주황"처럼 여러 개를 넣을 수 있다.
     * twoColors는 사용자가 두 색을 직접 골랐을 때만 "하양,파랑"처럼 넣는다.
     * 모양과 색은 틀릴 수 있어서 후보를 지우지 않고 점수만 더한다.
     */
    public static List<Match> find(List<Pill> pills, String front, String back,
                                   String shape, String color, String twoColors, int limit) {
        String f = norm(front), b = norm(back);
        boolean hasText = !f.isEmpty() || !b.isEmpty();
        List<Match> found = new ArrayList<>();
        for (Pill p : pills) {
            double text = textScore(f, b, p);
            if (hasText && text < 0.5) continue;
            double score = text + (hasAny(shape, p.shape) ? 0.15 : 0) + (hasAny(color, p.color) ? 0.15 : 0)
                    + (hasBoth(twoColors, p.color) ? 0.05 : 0);
            if (score > 0) found.add(new Match(p, score));
        }
        found.sort((x, y) -> Double.compare(y.score, x.score));
        return new ArrayList<>(found.subList(0, Math.min(limit, found.size())));
    }

    /** 사진에서 읽은 글자가 어느 약의 앞면, 뒷면, 앞뒤를 이은 글자와 똑같은지. 없는 글자면 잘못 읽은 것으로 본다 */
    public static boolean hasPrint(List<Pill> pills, String text) {
        String t = norm(text);
        if (t.isEmpty()) return false;
        for (Pill p : pills) {
            if (t.equals(p.front) || t.equals(p.back) || t.equals(p.front + p.back)) return true;
        }
        return false;
    }

    // 약 2만 5천 개를 읽을 때마다 새로 만들지 않도록 한 번만 준비
    private static final Pattern MARKS = Pattern.compile("십자분할선|분할선|마크");
    private static final Pattern OTHER = Pattern.compile("[^0-9A-Z가-힣]");

    static String norm(String text) {
        if (text == null) return "";
        String t = text.toUpperCase(Locale.ROOT).replace('Λ', 'A').replace('∧', 'A');
        return OTHER.matcher(MARKS.matcher(t).replaceAll("")).replaceAll("");
    }

    private static boolean hasAny(String wanted, String actual) {
        if (wanted == null) return false;
        for (String w : wanted.split(",")) {
            if (w.trim().isEmpty()) continue;
            for (String a : actual.split(",")) if (w.trim().equals(a.trim())) return true;
        }
        return false;
    }

    /** 두 가지 색 약의 색이 둘 다 맞는지 */
    private static boolean hasBoth(String wanted, String actual) {
        String[] two = actual.split(",");
        return two.length == 2 && !two[0].trim().isEmpty() && !two[1].trim().isEmpty()
                && !two[0].trim().equals(two[1].trim()) && hasAny(wanted, two[0]) && hasAny(wanted, two[1]);
    }

    private static double textScore(String f, String b, Pill p) {
        if (!f.isEmpty() && !b.isEmpty()) { // 어느 쪽이 앞면인지 모르므로 뒤집어서도 본다
            return Math.max(similar(f, p.front) + similar(b, p.back),
                    similar(f, p.back) + similar(b, p.front)) / 2;
        }
        String one = f + b;
        // 앞뒤를 이어 붙인 글자는 일부만 같으면 우연일 수 있어 전체로만 비교
        return Math.max(whole(one, p.front + p.back), Math.max(similar(one, p.front), similar(one, p.back)));
    }

    private static double whole(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        return 1 - distance(a, b) / Math.max(a.length(), b.length());
    }

    private static double similar(String a, String b) {
        double same = whole(a, b);
        // "Naxozol500/20"에서 "50020"만 읽은 것처럼 일부만 읽은 글자. 다 맞은 약보다는 낮게 준다
        return a.length() >= 3 && b.contains(a) ? Math.max(same, Math.min(0.9, 0.4 + 0.07 * a.length())) : same;
    }

    /** 글자를 몇 개 고쳐야 같아지는지. 알약에서 헷갈리는 글자끼리는 0.3개로 친다. */
    private static double distance(String a, String b) {
        double[] row = new double[b.length() + 1];
        for (int j = 0; j < row.length; j++) row[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            double prev = row[0];
            row[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                char x = a.charAt(i - 1), y = b.charAt(j - 1);
                double swap = x == y ? 0 : alike(x) == alike(y) ? 0.3 : 1;
                double next = Math.min(Math.min(row[j], row[j - 1]) + 1, prev + swap);
                prev = row[j];
                row[j] = next;
            }
        }
        return row[b.length()];
    }

    private static char alike(char c) {
        int i = "OQDILZSBG".indexOf(c);
        return i < 0 ? c : "000112586".charAt(i);
    }
}
