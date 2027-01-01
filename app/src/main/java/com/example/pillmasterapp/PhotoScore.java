package com.example.pillmasterapp;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 사진 한 장에 대한 모델의 모든 점수. 가장 그럴듯한 글자 하나만 쓰지 않고,
 * 식약처 자료의 약마다 사진과 얼마나 맞는지 재서 비슷한 순서로 늘어놓는다.
 */
public class PhotoScore {

    private static final String CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final List<String> SHAPES = Arrays.asList("원형", "타원형", "장방형", "사각형", "삼각형", "오각형", "마름모형", "육각형", "팔각형", "기타");
    private static final List<String> COLORS = Arrays.asList("하양", "노랑", "주황", "분홍", "파랑", "갈색", "초록", "빨강", "보라", "회색", "청록", "검정");
    private static final int LENGTH = 12;
    // 모양과 색은 조명에 따라 잘 틀리므로 글자보다 훨씬 약하게 본다. work/r4.py로 고른 값
    private static final double LOOK = .2, WORST_LOOK = -4, WORST_CHAR = -7, UNREADABLE = -21;

    private static final Pattern MARKS = Pattern.compile("십자|분할선|마크"), HANGUL = Pattern.compile("[가-힣]");
    private static final Pattern OTHER = Pattern.compile("[^0-9A-Z]");

    private final double[][][] views, halves;
    private final double[] shape, color;

    /** 모델이 낸 값 그대로. halves는 긴 약의 {왼쪽, 오른쪽, 뒤집은 왼쪽, 뒤집은 오른쪽}이고 없으면 null */
    PhotoScore(float[][][] views, float[][][] halves, float[][] shapes, float[][] colors) {
        this.views = logs(views);
        this.halves = halves == null ? null : logs(halves);
        shape = logSoftmax(mean(shapes));
        color = mean(colors);
        for (int i = 0; i < color.length; i++) color[i] = -Math.log1p(Math.exp(-color[i]));
    }

    /** 사진과 비슷한 약부터 품목 번호를 최대 limit개. wrong은 사용자가 틀렸다고 지운 글자로, 없으면 "" */
    public List<String> rank(List<PillMatcher.Pill> pills, String wrong, int limit) throws IOException {
        Map<String, Double> sides = new HashMap<>(); // 글자가 같은 약이 많아 한 번만 잰다
        double[] score = new double[pills.size()];
        Integer[] order = new Integer[score.length];
        for (int i = 0; i < score.length; i++) {
            PillReader.stopIfCancelled();
            PillMatcher.Pill p = pills.get(i);
            double front = side(sides, p.printFront, wrong), back = side(sides, p.printBack, wrong), top = Math.max(front, back);
            score[i] = top + Math.log1p(Math.exp(Math.min(front, back) - top)) + LOOK * (shapeOf(p) + colorOf(p));
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Double.compare(score[b], score[a]));
        LinkedHashSet<String> ids = new LinkedHashSet<>(); // 모양이 여럿인 약은 한 번만
        for (int i = 0; i < order.length && ids.size() < limit; i++) ids.add(pills.get(order[i]).itemSeq);
        return new ArrayList<>(ids);
    }

    private double shapeOf(PillMatcher.Pill p) {
        int i = SHAPES.indexOf(p.shape);
        return Math.max(WORST_LOOK, shape[i < 0 ? SHAPES.size() - 1 : i]);
    }

    private double colorOf(PillMatcher.Pill p) {
        double sum = 0;
        int n = 0;
        for (String c : p.color.split(",")) {
            int i = COLORS.indexOf(c.equals("남색") ? "파랑" : c.equals("연두") ? "초록" : c.equals("자주") ? "보라" : c);
            if (i >= 0) {
                sum += color[i];
                n++;
            }
        }
        return n == 0 ? 0 : Math.max(WORST_LOOK, sum / n);
    }

    private double side(Map<String, Double> done, String print, String wrong) {
        Double d = done.get(print);
        if (d == null) done.put(print, d = side(print, wrong));
        return d;
    }

    /** 한쪽 면에 이 글자가 있을 때 사진의 점수가 나올 만한 정도 */
    private double side(String print, String wrong) {
        String text = print.toUpperCase(Locale.ROOT).replace('Λ', 'A').replace('∧', 'A');
        if (HANGUL.matcher(MARKS.matcher(text).replaceAll("")).find()) return UNREADABLE;
        String t = OTHER.matcher(text).replaceAll("");
        if (t.length() > LENGTH || !t.isEmpty() && t.equals(wrong)) return UNREADABLE;
        double sum = 0;
        for (double[][] v : views) sum += Math.exp(fit(v, t)) / views.length;
        double best = Math.log(sum);
        if (halves == null || t.isEmpty()) return best;
        for (int flip = 0; flip < 4; flip += 2) { // 반쪽씩 읽은 글자가 어디서 나뉘는지 모르므로 모든 자리를 본다
            for (int cut = 0; cut <= t.length(); cut++) best = Math.max(best, fit(halves[flip], t.substring(0, cut)) + fit(halves[flip + 1], t.substring(cut)));
        }
        return best;
    }

    private static double fit(double[][] view, String text) {
        double sum = text.length() < LENGTH ? view[text.length()][0] : 0;
        for (int i = 0; i < text.length(); i++) sum += view[i][CHARS.indexOf(text.charAt(i)) + 1];
        return sum;
    }

    private static double[][][] logs(float[][][] raw) {
        double[][][] out = new double[raw.length][LENGTH][];
        for (int i = 0; i < raw.length; i++) {
            for (int j = 0; j < LENGTH; j++) {
                double[] v = new double[raw[i][j].length];
                for (int k = 0; k < v.length; k++) v[k] = raw[i][j][k];
                out[i][j] = logSoftmax(v);
                for (int k = 0; k < v.length; k++) out[i][j][k] = Math.max(WORST_CHAR, out[i][j][k]);
            }
        }
        return out;
    }

    private static double[] logSoftmax(double[] v) {
        double top = Arrays.stream(v).max().getAsDouble(), sum = 0;
        for (double x : v) sum += Math.exp(x - top);
        double[] out = new double[v.length];
        for (int i = 0; i < v.length; i++) out[i] = v[i] - top - Math.log(sum);
        return out;
    }

    private static double[] mean(float[][] rows) {
        double[] out = new double[rows[0].length];
        for (float[] r : rows) for (int i = 0; i < out.length; i++) out[i] += r[i] / rows.length;
        return out;
    }
}
