package com.example.pillmasterapp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 약봉투에서 읽은 글자에서 약 이름과 먹는 법을 찾는다. 확실하지 않은 것은 비워 두고 사용자가 고르게 한다. */
class BagText {

    /** 읽은 글 한 줄과 사진 안의 자리 */
    static class Line {
        final String text;
        final int left, top, bottom;

        Line(String text, int left, int top, int bottom) {
            this.text = text;
            this.left = left;
            this.top = top;
            this.bottom = bottom;
        }
    }

    static class Found {
        String read; // 봉투에서 읽은 줄
        List<Pill> candidates; // 이름이 맞는 약. 번호, 이름, 회사만 있음
        boolean guessed; // 한 글자가 다른 이름이라 맞는지 확인 필요
        boolean unsure; // 용량이나 제형이 맞는 약이 없어 사용자가 직접 골라야 함
        boolean uncompared; // 앱의 약 이름에 용량이 없어 봉투의 용량과 견줄 수 없음
        boolean notDaily; // 매일 먹는 약이 아닐 수 있음
        String use = ""; // 먹는 법을 읽은 줄
        double amount; // 1회 개수. 못 읽었으면 0
        int days; // 며칠분인지. 못 읽었으면 0
        boolean[] slots = new boolean[4]; // 아침, 점심, 저녁, 취침 전. 못 읽었으면 모두 false

        private String before, after; // 같은 줄에서 이름 앞과 이름, 용량 뒤에 남은 글
        private String[] dose; // 봉투에 적힌 용량의 숫자와 단위. 없으면 null

        private boolean settled() {
            return candidates.size() == 1 && !unsure;
        }
    }

    /** 약 이름이 나온 자리. 같은 약이 두 번 나오면 둘 다 */
    private static class Mark {
        final Found found;
        final Line line;
        final String before, after;

        Mark(Found found, Line line, String before, String after) {
            this.found = found;
            this.line = line;
            this.before = before;
            this.after = after;
        }
    }

    static final String[] SLOTS = {"아침", "점심", "저녁", "취침 전"};

    private static final int MIN_NAME = 3;
    private static final Pattern FORM = Pattern.compile("(정|캡슐|캅셀|시럽|액|산|과립|연고|크림|겔|패취|패치|로션|스프레이)$");
    private static final Pattern DOSE = Pattern.compile("[\\d.,/]+(?=mg|g|ml|mcg|µg|μg|㎍|마이크로|%|퍼센트|밀리|단위|iu|$)");
    private static final Pattern STRENGTH = Pattern.compile("\\d+(?:\\.\\d+)?(?:/\\d+(?:\\.\\d+)?)*");
    private static final String UNITS = "mg|mcg|[µμu]g|㎍|마이크로(?:그램)?|ml|g|그램|%|퍼센트|밀리|단위|iu";
    private static final Pattern WITH_UNIT = Pattern.compile("(" + STRENGTH + ")\\s*(" + UNITS + ")");
    private static final Pattern MAYBE_UNIT = Pattern.compile("(" + STRENGTH + ")\\s*(" + UNITS + ")?");
    // 단위 없이 이름 바로 뒤에 적은 용량. "1정", "30일", "1/2알"의 숫자는 아님
    private static final Pattern NO_UNIT = Pattern.compile("^\\s*(" + STRENGTH + ")(?![\\d./])(?!\\s*(?:[~-]|\\d+\\s*/|½|정|캡슐|캅셀|포|알|개|[회일번tc]))");
    // "2 5mg"처럼 띄어 읽힌 용량. 25mg일 수 있음
    private static final Pattern SPLIT = Pattern.compile("^\\s*\\d+(?:\\s*\\.\\s+|\\s+\\.?)\\d[\\d.]*\\s*(?:" + UNITS + ")");
    private static final Pattern THREE_NUMBERS = Pattern.compile("^\\s*[\\d.]+\\s+\\d+\\s+\\d+(?!\\s*\\d)");
    // 이름이 같아도 이 말이 더 붙으면 다른 약
    private static final Pattern OTHER_KIND = Pattern.compile("서방|장용|확산|속붕|속효|붕해|[츄추]어블|현탁|플러스|포르테|듀오|이알|에스알|(?:[xsce]r|od)(?![a-z])");
    private static final Pattern WORD_AFTER = Pattern.compile("^(\\s*)([가-힣a-z]+)");
    private static final Pattern USE_WORD = Pattern.compile("^(?:아침|점심|저녁|취침|자기|식전|식후|식사|하루|매일|매|필요|반|씩|총|일|회|주|격일)");

    // "1 1/2정"이나 "1½정"은 헷갈려서 읽지 않음
    private static final String NUMBER = "(?<![\\d./½]\\s{0,2})(\\d\\s*/\\s*\\d|½|(?<![가-힣&&[^회]])반|\\d{1,2}(?:\\.\\d{1,2})?)";
    private static final String UNIT = "\\s*(?:정|캡슐|캅셀|포|알|개(?!월)|[TtCc])(?!\\s*(?:반|½|\\d\\s*/))";
    private static final String DAY = "(?:(?<!\\d)1\\s*일|하루)";
    private static final Pattern[] AMOUNT = {
            Pattern.compile("(?<!\\d)1\\s*회(?:\\s*에)?\\s*" + NUMBER + UNIT),
            Pattern.compile(NUMBER + UNIT + "\\s*씩"),
            Pattern.compile(NUMBER + UNIT + "\\s*(?:" + DAY + "\\s*)?[1-4]\\s*[회번]"),
            Pattern.compile("(?:아침|점심|저녁|전)\\s*(?:식[전후]\\s*)?" + NUMBER + UNIT)};
    private static final Pattern TIMES = Pattern.compile(DAY + "\\s*([1-4])\\s*[회번]");
    private static final Pattern TIMES_ONLY = Pattern.compile("(?<![\\d./])([2-4])\\s*[회번]");
    // 단위 없이 "1  3  7"처럼 1회 개수, 하루 횟수, 일수만 적은 표
    private static final Pattern TABLE = Pattern.compile(NUMBER + "\\s+([1-4])\\s+(\\d{1,3})(?![\\d./])(?!\\s*[회번])");
    private static final Pattern NOT_DAILY = Pattern.compile("(?<!\\d\\s?)(?<![가-힣])주\\s*\\d|(?:일주일|\\d\\s*주일?)\\s*(?:에|마다|간격|\\d\\s*[회번])|매주|격일|이틀"
            + "|(?<!\\d)[2-9]\\s*일\\s*(?:에\\s*)?(?:1\\s*[회번]|한\\s*번|마다|간격)|[월화수목금토일]요일|한\\s*달에|필요\\s*(?:시|할)|(?:통증|발열|아플|심할)\\s*(?:시|때)|(?i:p\\.?r\\.?n)|휴약|쉬고");
    // 괄호 안의 성분 이름. 먹는 법이나 제형이 적힌 괄호는 남김
    private static final Pattern INGREDIENT = Pattern.compile("\\((?![^)]*(?:" + NOT_DAILY + "|" + OTHER_KIND
            + "|아침|점심|저녁|취침|자기|식[전후]|매일|하루|총|반\\s*[정알]|\\d\\s*[정알포회번일주]))[가-힣][^)]*\\)?", Pattern.CASE_INSENSITIVE);
    // 뜻을 아는 표현. 모두 지운 뒤에도 LEFT가 남으면 모르는 지시가 있는 것
    private static final String LONG = "\\d{1,2}\\s*(?:분(?!의)|시간)";
    private static final Pattern[] KNOWN = {TABLE, AMOUNT[0], AMOUNT[1], AMOUNT[2], AMOUNT[3], NOT_DAILY, TIMES,
            Pattern.compile("(?<![\\d./])1\\s*[회번]"), TIMES_ONLY,
            Pattern.compile("(?<![\\d./])\\d{1,3}\\s*(?:일|주일?|개월)\\s*(?:분|치|간(?!격)|동안)"),
            Pattern.compile("(?<![\\d./])\\d{1,3}\\s*[일주](?!\\s*(?:\\d+\\s*[회번]|에|마다|간격|일))"),
            Pattern.compile("(?:식[전후]|식사|취침|자기|전|후)\\s*" + LONG + "(?:\\s*[~-]\\s*" + LONG + ")?"),
            Pattern.compile("(?i)\\d[\\d.,/]*\\s*(?:" + UNITS + "|㎎|㎖|그람)(?![a-z])"),
            Pattern.compile("(?<!\\d)\\d{6,}")}; // 보험 코드
    private static final Pattern LEFT = Pattern.compile("[\\d½~]|총|최대|또는|(?<![가-힣])(?:주(?!\\))|과|반)(?![가-힣&&[^정알]])"
            + "|(?<![가-힣])[한두세네]\\s*(?:정|알|캡슐|캅셀|포|개|번|회)");
    // 먹는 법 사이에 있어도 뜻이 바뀌지 않는 말
    private static final Pattern SAFE = Pattern.compile("아침|점심|저녁|취침\\s*전|자기\\s*전|취침|식사|식[전후간]|직[전후]|하루|매일|매|마다|동안"
            + "|복용(?:하세요|하십시오|합니다|법)?|드세요|물과|함께|에|[전후]|와|및|씩");
    // 조건이 붙은 말. 그 약의 어느 줄에 있어도 비움
    private static final Pattern CONDITION = Pattern.compile("분복|분할|나누어|나눠|때|[가-힣]\\s*시(?:에만|에는|에|만)?(?=\\s*(?:[)\\]]|$|복용|\\d)|\\s{2})|에만|평일|주말|제외|까지만"
            // "통증이 있으면 복용". "이상이 있으면 복용 중단" 같은 주의 문구는 뺌
            + "|(?:(?:있으|아프|나|심하|심해지|필요하)(?:시)?면|경우(?:에만|에는|에)?)(?=\\s*(?:[)\\]]|$|복용(?!을?\\s*(?:중[지단]|전|하지|금지))|드세요|드십|먹(?!지)|\\d)|\\s{2})"
            + "|(?<![가-힣])[월화수목금토일](?:\\s*[,·./]?\\s*[월화수목금토일])+(?![가-힣])");
    private static final Pattern LETTER = Pattern.compile("[가-힣A-Za-z]");
    private static final Pattern DAYS = Pattern.compile("(?<![\\d./~-]\\s?)(\\d{1,3})\\s*(일|주일?)\\s*(?:분|치|간(?!격)|동안)");
    // "3회 7일"처럼 횟수 바로 뒤에 적고 끝난 일수
    private static final Pattern DAYS_LAST = Pattern.compile("[회번]\\s*,?\\s*(\\d{1,3})\\s*일(?=\\s*(?:$|[,)]|\\s{2}(?!\\s*[후뒤])))");
    // 모르는 표현이라도 이런 말이 있으면 먹는 법을 적은 글
    private static final Pattern MEANT = Pattern.compile("\\d\\s*(?:정|캡슐|캅셀|포|알|개(?!월)|회|번)|[총주]\\s*\\d");
    static final int MOST_DAYS = 365;
    private static final int MOST = 4; // 한 번에 이보다 많이 먹는다고 읽으면 총 개수일 수 있어 버림
    // 앱이 모르는 약으로 보이는 줄. 그 아래의 먹는 법은 그 약의 것
    private static final Pattern PILL_LIKE = Pattern.compile("[가-힣]{2,}\\s*(?:정|캡슐|캅셀|시럽|현탁액|과립|연고|크림|패[취치])(?:[\\s(\\d]|$)|[가-힣A-Za-z]{2,}\\s*\\d[\\d./]*\\s*(?:[Mm][Gg]|㎎|밀리그)");
    private static final Pattern LOOK = Pattern.compile("색|원형|방형|코팅|모양|각형");

    private final Map<String, List<Pill>> names = new HashMap<>();
    private int longest;

    BagText(List<Pill> pills) {
        for (Pill pill : pills) {
            String name = stem(PillDb.simple(plain(pill.name)));
            add(name, pill);
            // 봉투에는 "아모잘탄 5/50mg"처럼 "정"을 빼고 적기도 함
            String bare = FORM.matcher(name).replaceFirst("");
            if (!bare.equals(name)) add(bare, pill);
        }
    }

    private void add(String name, Pill pill) {
        if (name.length() < MIN_NAME) return;
        List<Pill> same = names.get(name);
        if (same == null) names.put(name, same = new ArrayList<>());
        same.add(pill);
        longest = Math.max(longest, name.length());
    }

    /** 괄호 앞 이름에서 용량 숫자 앞까지. "이지엔6이브"처럼 숫자 뒤에 이름이 이어지면 거기까지 */
    private static String stem(String name) {
        name = name.split("[(\\[{]")[0];
        Matcher m = DOSE.matcher(name);
        return m.find() && m.start() > 0 ? name.substring(0, m.start()) : name;
    }

    /** 이름에 적힌 용량의 숫자와 단위. 없으면 null */
    private static String[] strength(Pill pill) {
        String name = PillDb.simple(plain(pill.name)).split("[(\\[{]")[0];
        Matcher m = MAYBE_UNIT.matcher(together(name.substring(stem(name).length())));
        return m.find() ? new String[]{m.group(1), m.group(2)} : null;
    }

    /** "5mg/10mg"을 "5/10mg"으로, "1,000"을 "1000"으로 */
    private static String together(String dose) {
        return dose.replaceAll("(?<=\\d),(?=\\d{3})", "").replaceAll("(?:mcg|[µμu]g|㎍|mg|ml|g)\\s*(?:/|,(?=\\s*[\\d.]+\\s*(?:" + UNITS + ")))\\s*(?=\\d[\\d.]*(?![\\d.])(?!\\s*(?:정|캡슐|캅셀|포|알)))", "/");
    }

    private static boolean sameDose(String[] one, String[] other) {
        boolean units = one[1] != null && other[1] != null; // 한쪽에 단위가 없으면 숫자만 비교
        return inMicrograms(one[0], units ? one[1] : "").equals(inMicrograms(other[0], units ? other[1] : ""));
    }

    private static String inMicrograms(String numbers, String unit) {
        boolean micro = unit.matches("mcg|[µμu]g|㎍|마이크로.*"), gram = unit.equals("g") || unit.equals("그램");
        double times = unit.equals("mg") ? 1e3 : gram ? 1e6 : 1;
        StringBuilder text = new StringBuilder();
        for (String number : numbers.split("/")) text.append(Math.round(Double.parseDouble(number) * times * 1000)).append('/');
        if (micro || times > 1) return text + "무게";
        return text + unit.replace("퍼센트", "%").replace("iu", "단위");
    }

    /** "１정"처럼 넓은 글자를 보통 글자로 */
    private static String plain(String text) {
        StringBuilder plain = new StringBuilder();
        for (char c : text.toCharArray()) {
            plain.append(c >= '！' && c <= '～' ? (char) (c - '！' + '!') : c == '\u3000' ? ' ' : c == '⁄' ? '/' : c == '∼' || c == '〜' ? '~' : c);
        }
        return plain.toString();
    }

    List<Found> find(List<Line> lines) {
        List<Line> read = lines;
        lines = new ArrayList<>();
        for (Line line : read) lines.add(new Line(plain(line.text), line.left, line.top, line.bottom));
        Collections.sort(lines, (a, b) -> a.top != b.top ? Integer.compare(a.top, b.top) : Integer.compare(a.left, b.left));
        List<Found> result = new ArrayList<>();
        List<Mark> marks = new ArrayList<>();
        for (Line line : lines) {
            List<Found> here = new ArrayList<>();
            match(withoutIngredient(line.text), here);
            if (here.isEmpty()) {
                Found similar = similar(line.text);
                if (similar != null) here.add(similar);
            }
            for (Found found : here) {
                found.read = line.text.trim();
                marks.add(new Mark(merge(result, found), line, found.before, found.after));
            }
        }
        for (int i = 0; i < marks.size(); i++) readUse(marks, i, lines);
        return result;
    }

    /** 봉투와 복약 안내에 같은 약이 두 번 적히면 하나로. 용량까지 적힌 쪽을 씀 */
    private static Found merge(List<Found> result, Found found) {
        for (Found before : result) {
            if (before.settled() && found.settled() ? before.candidates.get(0).id != found.candidates.get(0).id
                    : !shares(before.candidates, found.candidates)) continue;
            if (before.dose != null && found.dose != null && !sameDose(before.dose, found.dose)) continue;
            if (before.dose == null && found.dose != null || found.settled() && (!before.settled() || before.guessed && !found.guessed)) {
                before.candidates = found.candidates;
                before.guessed = found.guessed;
                before.read = found.read;
                before.dose = found.dose;
            }
            before.unsure |= found.unsure;
            before.uncompared |= found.uncompared;
            return before;
        }
        result.add(found);
        return found;
    }

    private static boolean shares(List<Pill> some, List<Pill> others) {
        for (Pill pill : some) for (Pill other : others) if (pill.id == other.id) return true;
        return false;
    }

    /** 한 줄에 적힌 약을 모두 찾음 */
    private void match(String text, List<Found> result) {
        Found best = null;
        int bestLength = 0;
        for (int start = 0; start < text.length(); start++) {
            // 낱말 가운데부터는 보지 않음. "위장약"의 "장약" 같은 것을 약으로 보지 않게
            if (!Character.isLetterOrDigit(text.charAt(start)) || start > 0 && Character.isLetter(text.charAt(start - 1))) continue;
            String original = text.substring(start), rest = PillDb.simple(original);
            int length = nameLength(rest, original);
            if (length <= bestLength) continue;
            bestLength = length;
            String name = rest.substring(0, length);
            best = choose(names.get(name), name, original.substring(end(original, length)));
            best.before = text.substring(0, start);
        }
        if (best == null) return;
        match(best.before, result);
        result.add(best);
        match(best.after, result);
    }

    /** 이름과 용량 사이에 다른 약 이름이 있는지 */
    private boolean hasName(String between) {
        for (String word : between.trim().split("\\s+")) if (!word.isEmpty() && nameLength(word, word) > 0) return true;
        return false;
    }

    private int nameLength(String rest, String original) {
        for (int length = Math.min(longest, rest.length()); length >= MIN_NAME; length--) {
            String name = rest.substring(0, length);
            if (!names.containsKey(name)) continue;
            int end = end(original, length);
            if (length == rest.length() || !Character.isLetter(rest.charAt(length)) || FORM.matcher(name).find()
                    || end < original.length() && original.charAt(end) == ' ') return length;
        }
        return 0;
    }

    /** simple로 바꾼 글의 앞 length자가 원래 글에서 끝나는 자리 */
    private static int end(String original, int length) {
        for (int i = 1; i < original.length(); i++) if (PillDb.simple(original.substring(0, i)).length() == length) return i;
        return original.length();
    }

    /** 이름이 같은 약에서 용량과 제형까지 맞는 약을 고름. 맞는 것이 없으면 모두 보여 주고 직접 고르게 함 */
    private Found choose(List<Pill> pills, String name, String after) {
        StringBuilder words = new StringBuilder(); // 띄어쓰기는 두고 단위만 한 가지로
        for (String word : after.split("\\s")) words.append(words.length() == 0 ? "" : " ").append(PillDb.simple(word));
        String rest = together(words.toString());
        Found found = new Found();
        found.candidates = pills;
        found.after = rest;

        Matcher word = WORD_AFTER.matcher(rest);
        found.unsure = word.find() && !USE_WORD.matcher(word.group(2)).find() && !word.group(2).startsWith("mg")
                && (word.group(1).isEmpty() || !FORM.matcher(name).find());
        for (Matcher kind = OTHER_KIND.matcher(rest); kind.find(); ) {
            List<Pill> same = new ArrayList<>();
            for (Pill pill : found.candidates) if (PillDb.simple(plain(pill.name)).contains(kind.group())) same.add(pill);
            if (same.isEmpty()) found.unsure = true;
            else found.candidates = same;
        }

        Matcher number = WITH_UNIT.matcher(rest);
        // 이름 바로 뒤의 용량만. 멀리 있으면 다른 약의 것일 수 있음
        boolean read = number.find() && number.start() <= 8 && rest.substring(0, number.start()).matches("\\D*")
                && !USE_WORD.matcher(rest.substring(0, number.start()).trim()).find() && !hasName(rest.substring(0, number.start()));
        if (!read) {
            number = NO_UNIT.matcher(rest);
            read = number.find() && !THREE_NUMBERS.matcher(rest).find();
        }
        boolean split = SPLIT.matcher(rest).find();
        if (!read) {
            if (split) for (Pill pill : found.candidates) found.unsure |= strength(pill) != null;
            return found;
        }
        found.after = rest.substring(number.end());
        found.dose = new String[]{number.group(1), number.groupCount() > 1 ? number.group(2) : null};
        List<Pill> same = new ArrayList<>();
        boolean written = false; // 이름에 용량이 적힌 약이 있는지
        for (Pill pill : found.candidates) {
            String[] strength = strength(pill);
            written |= strength != null;
            if (strength != null && sameDose(strength, found.dose)) same.add(pill);
        }
        if (!same.isEmpty()) found.candidates = same;
        else if (written) found.unsure = true;
        else found.uncompared = found.dose[1] != null;
        found.unsure |= written && split;
        return found;
    }

    /** 한 글자만 잘못 읽은 이름. */
    private Found similar(String text) {
        Found found = new Found();
        found.guessed = true;
        found.candidates = new ArrayList<>();
        found.before = "";
        String original = text.replaceFirst("^[^\\p{L}]+", ""), rest = PillDb.simple(original);
        for (Map.Entry<String, List<Pill>> entry : names.entrySet()) {
            String name = entry.getKey();
            if (name.length() < 5 || name.length() > rest.length()) continue;
            int wrong = 0;
            for (int i = 0; i < name.length() && wrong < 2; i++) if (name.charAt(i) != rest.charAt(i)) wrong++;
            if (wrong != 1 || !FORM.matcher(name).find()) continue;
            Found one = choose(entry.getValue(), name, original.substring(end(original, name.length())));
            // 용량까지 맞는 이름이 있으면 그것만
            if (found.candidates.isEmpty() || found.unsure && !one.unsure) {
                found.candidates = new ArrayList<>(one.candidates);
                found.unsure = one.unsure;
                found.uncompared = one.uncompared;
                found.dose = one.dose;
                found.after = one.after;
            } else if (found.unsure == one.unsure) {
                found.candidates.addAll(one.candidates);
                found.uncompared |= one.uncompared;
            }
        }
        return found.candidates.isEmpty() ? null : found;
    }

    /** 약 이름과 같은 줄, 없으면 다음 약이 나오기 전까지의 가까운 줄에서 먹는 법을 읽음. 다른 약의 것일 수 있으면 비워 둠 */
    private static void readUse(List<Mark> marks, int index, List<Line> lines) {
        Mark mark = marks.get(index);
        Line line = mark.line;
        for (Mark other : marks) if (other != mark && (other.line == line || inRow(line, other.line))) return;
        if (otherPill(mark.after) || otherPill(mark.before)) return;
        List<Line> row = new ArrayList<>();
        List<String> below = new ArrayList<>();
        int height = line.bottom - line.top;
        for (Line other : lines) {
            if (other == line) continue;
            boolean unknown = otherPill(other.text);
            if (inRow(line, other)) {
                if (unknown) return;
                if (other.left > line.left || !other.text.trim().matches("\\d{1,2}[.)]?")) row.add(other); // 줄 번호는 뺌
            } else if (middle(other) >= line.bottom) {
                if (unknown || other.top >= line.bottom + 4 * height
                        || index + 1 < marks.size() && middle(other) >= marks.get(index + 1).line.top) break;
                below.add(other.text);
            }
        }
        Collections.sort(row, (a, b) -> Integer.compare(a.left, b.left));
        List<String> same = new ArrayList<>();
        if (parseUse(new Found(), mark.before)) same.add(mark.before);
        same.add(mark.after);
        for (Line other : row) same.add(other.text);
        Found read = new Found();
        boolean here = parseUse(read, join(same));
        // 모양이나 효능을 적은 줄은 뺌
        List<String> use = new ArrayList<>();
        for (String text : below) if (parseUse(new Found(), text)) use.add(text);
        if (!here && use.isEmpty()) return;
        if (!use.isEmpty()) {
            Found under = new Found(), first = read;
            parseUse(under, join(use));
            if (here) same.addAll(use);
            parseUse(read = new Found(), join(here ? same : use));
            // 같은 줄과 아래 줄이 서로 다른 때를 말하면 어느 쪽인지 알 수 없음
            if (here && saysSlot(first.use) && saysSlot(under.use) && !Arrays.equals(first.slots, under.slots)) read.slots = new boolean[SLOTS.length];
        }
        Found found = mark.found;
        if (found.use.isEmpty()) {
            found.use = read.use;
            found.amount = read.amount;
            found.days = read.days;
            found.slots = read.slots;
            found.notDaily = read.notDaily;
            return;
        }
        // 같은 약이 두 번 나왔는데 먹는 법이 다르면 어느 쪽인지 알 수 없음
        if (found.amount != read.amount) found.amount = 0;
        if (found.days != read.days) found.days = 0;
        if (!Arrays.equals(found.slots, read.slots)) found.slots = new boolean[SLOTS.length];
        found.notDaily |= read.notDaily;
        if (!found.use.equals(read.use)) found.use += " / " + read.use;
    }

    /** 앱이 모르는 약으로 보이는 말이 있는지. "필름코팅정" 같은 모양 설명은 아님 */
    private static boolean otherPill(String text) {
        for (Matcher m = PILL_LIKE.matcher(text); m.find(); ) if (!LOOK.matcher(m.group()).find()) return true;
        return false;
    }

    /** 성분 이름만 적힌 괄호를 뺌 */
    private static String withoutIngredient(String text) {
        StringBuffer result = new StringBuffer();
        Matcher m = INGREDIENT.matcher(text);
        while (m.find()) m.appendReplacement(result, Matcher.quoteReplacement(CONDITION.matcher(m.group()).find() ? m.group() : " "));
        return m.appendTail(result).toString();
    }

    private static boolean saysSlot(String text) {
        for (String slot : SLOTS) if (slots(text).contains(slot)) return true;
        return false;
    }

    private static String slots(String text) {
        return text.replaceAll("(취침|자기)\\s*전", "취침 전");
    }

    private static int middle(Line line) {
        return (line.top + line.bottom) / 2;
    }

    private static boolean inRow(Line line, Line other) {
        return middle(other) > line.top && middle(other) < line.bottom;
    }

    private static String join(List<String> texts) {
        StringBuilder all = new StringBuilder();
        for (String text : texts) all.append(text.trim()).append("  ");
        return all.toString().trim();
    }

    /** 하나라도 읽었으면 true */
    static boolean parseUse(Found found, String text) {
        found.use = text;
        found.notDaily = NOT_DAILY.matcher(text).find();
        Set<Double> amounts = new HashSet<>();
        Set<Integer> times = new HashSet<>();
        Set<Integer> days = new HashSet<>();
        Matcher table = TABLE.matcher(text);
        if (table.find()) {
            amounts.add(number(table.group(1)));
            times.add(Integer.parseInt(table.group(2)));
            days.add(Integer.parseInt(table.group(3)));
        }
        for (Pattern pattern : AMOUNT) {
            for (Matcher m = pattern.matcher(text); m.find(); ) amounts.add(number(m.group(1)));
        }
        for (Pattern pattern : new Pattern[]{TIMES, TIMES_ONLY}) {
            for (Matcher m = pattern.matcher(text); m.find(); ) times.add(Integer.parseInt(m.group(1)));
        }
        boolean saysDays = false;
        for (Matcher m = DAYS.matcher(text); m.find(); saysDays = true) days.add(Integer.parseInt(m.group(1)) * (m.group(2).equals("일") ? 1 : 7));
        for (Matcher m = DAYS_LAST.matcher(text); m.find(); ) days.add(Integer.parseInt(m.group(1)));
        // 서로 다른 값이 나오면 어느 쪽인지 알 수 없어 비워 둠
        if (amounts.size() == 1 && amounts.iterator().next() <= MOST) found.amount = amounts.iterator().next();
        if (days.size() == 1 && !found.notDaily && days.iterator().next() <= MOST_DAYS) found.days = days.iterator().next();

        String words = slots(text);
        int said = 0;
        for (int i = 0; i < SLOTS.length; i++) if (found.slots[i] = words.contains(SLOTS[i])) said++;
        int count = times.size() == 1 ? times.iterator().next() : 0;
        // 하루 한 번은 언제인지 알 수 없어 비워 둠
        if (said == 0 && count > 1) {
            found.slots[0] = found.slots[2] = true;
            found.slots[1] = count > 2;
            found.slots[3] = count > 3;
        }
        if (found.notDaily || times.size() > 1 || said > 0 && count > 0 && said != count) found.slots = new boolean[SLOTS.length];
        boolean condition = CONDITION.matcher(text).find(), unknown = condition || LEFT.matcher(withoutKnown(text)).find();
        // 먹는 법을 적은 토막에 모르는 말이 섞여 있으면 뜻이 다를 수 있음
        for (String part : text.split("\\s{2,}")) {
            String left = withoutKnown(part);
            unknown |= !left.equals(part) && LETTER.matcher(SAFE.matcher(left).replaceAll(" ")).find();
        }
        if (unknown) {
            found.amount = 0;
            found.days = 0;
            found.slots = new boolean[SLOTS.length];
        }
        return condition || saysDays || unknown && MEANT.matcher(text).find() || said > 0 || !times.isEmpty() || !amounts.isEmpty() || found.notDaily;
    }

    private static String withoutKnown(String text) {
        for (Pattern pattern : KNOWN) text = pattern.matcher(text).replaceAll(" ; ");
        return text;
    }

    private static double number(String text) {
        if (text.equals("반") || text.equals("½")) return .5;
        String[] parts = text.split("/");
        double number = Double.parseDouble(parts[0].trim());
        return parts.length == 1 ? number : Math.round(number / Double.parseDouble(parts[1].trim()) * 100) / 100.0;
    }
}
