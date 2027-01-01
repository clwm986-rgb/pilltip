package com.example.pillmasterapp;

import android.content.Context;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 개인정보 처리방침과 동의 글. 글과 빈칸에 들어갈 값은 assets/privacy */
class PrivacyText {

    enum Kind { TITLE, HEADING, LABEL, TEXT, STRONG }

    static class Line {
        final Kind kind;
        final String text;

        Line(Kind kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    /** 사용자가 동의하는 글의 버전 */
    static String version(Context context) {
        return blanks(read(context, "blanks.txt")).get("동의 글 버전");
    }

    /** 글 전체를 list에 넣음 */
    static void show(ViewGroup list, String file) {
        add(list, lines(text(list.getContext(), file)));
    }

    /** "## 제목" 아래 글만 list에 넣음. 제목은 뺌 */
    static void showPart(ViewGroup list, String file, String title) {
        add(list, part(lines(text(list.getContext(), file)), title));
    }

    private static String text(Context context, String file) {
        return fill(read(context, file), blanks(read(context, "blanks.txt")));
    }

    private static String read(Context context, String file) {
        StringBuilder text = new StringBuilder();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                context.getAssets().open("privacy/" + file), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) text.append(line).append('\n');
        } catch (IOException e) {
            throw new IllegalStateException(e); // 앱에 들어 있는 파일이라 없을 수 없음
        }
        return text.toString();
    }

    /** "이름 = 값" 줄들 */
    static Map<String, String> blanks(String text) {
        Map<String, String> values = new HashMap<>();
        for (String line : text.split("\n")) {
            int at = line.indexOf('=');
            if (at > 0 && !line.startsWith("#")) values.put(line.substring(0, at).trim(), line.substring(at + 1).trim());
        }
        return values;
    }

    /** {{이름}}을 값으로 바꿈. 아직 값이 없으면 [이름]으로 보임. 문의 이메일이 없으면 그 줄을 뺌 */
    static String fill(String text, Map<String, String> values) {
        if ("".equals(values.get("문의 이메일"))) text = text.replaceAll("(?m)^.*\\{\\{문의 이메일\\}\\}.*\\n?", "");
        for (Map.Entry<String, String> blank : values.entrySet()) {
            text = text.replace("{{" + blank.getKey() + "}}",
                    blank.getValue().isEmpty() ? "[" + blank.getKey() + "]" : blank.getValue());
        }
        return text;
    }

    /** 휴대폰 화면은 좁아 표의 한 줄을 "첫 칸 제목 + 나머지 칸" 묶음으로 풀어 씀 */
    static List<Line> lines(String markdown) {
        List<Line> result = new ArrayList<>();
        String[] header = null;
        for (String line : markdown.split("\n")) {
            line = line.trim();
            if (!line.startsWith("|")) header = null;
            if (line.isEmpty()) continue;
            if (line.startsWith("# ")) {
                result.add(new Line(Kind.TITLE, line.substring(2)));
            } else if (line.startsWith("## ")) {
                result.add(new Line(Kind.HEADING, line.substring(3)));
            } else if (line.startsWith("- ")) {
                result.add(new Line(Kind.TEXT, "• " + line.substring(2)));
            } else if (line.startsWith("|")) {
                String[] cells = line.substring(1, line.length() - 1).split("\\|");
                for (int i = 0; i < cells.length; i++) cells[i] = cells[i].trim();
                if (header == null) {
                    header = cells;
                } else if (!cells[0].startsWith("---")) {
                    result.add(new Line(Kind.LABEL, cells[0].replace("**", "")));
                    for (int i = 1; i < cells.length; i++) {
                        result.add(new Line(cells[i].startsWith("**") ? Kind.STRONG : Kind.TEXT,
                                (cells.length > 2 ? header[i] + ": " : "") + cells[i].replace("**", "")));
                    }
                }
            } else {
                result.add(new Line(Kind.TEXT, line));
            }
        }
        return result;
    }

    static List<Line> part(List<Line> lines, String title) {
        List<Line> result = new ArrayList<>();
        boolean in = false;
        for (Line line : lines) {
            if (line.kind == Kind.HEADING) in = line.text.equals(title);
            else if (in) result.add(line);
        }
        return result;
    }

    private static void add(ViewGroup list, List<Line> lines) {
        Context context = list.getContext();
        float dp = context.getResources().getDisplayMetrics().density;
        for (Line line : lines) {
            TextView view = new TextView(context, null, 0,
                    line.kind == Kind.TITLE || line.kind == Kind.HEADING ? R.style.Text_Title : R.style.Text);
            int size = line.kind == Kind.TITLE ? 22 : line.kind == Kind.HEADING ? 19 : 16, top = 6;
            if (line.kind == Kind.HEADING) top = 28;
            if (line.kind == Kind.LABEL) {
                top = 16;
                view.setTextColor(context.getResources().getColor(R.color.text_sub));
                view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
            }
            if (line.kind == Kind.STRONG) { // 법에 따라 다른 내용보다 잘 보여야 함
                size = 20;
                view.setTextColor(context.getResources().getColor(R.color.secondary_text));
                view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
            }
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
            view.setAutoLinkMask(Linkify.WEB_URLS | Linkify.EMAIL_ADDRESSES);
            view.setText(line.text);
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (list.getChildCount() > 0) place.topMargin = Math.round(top * dp);
            list.addView(view, place);
        }
    }
}
