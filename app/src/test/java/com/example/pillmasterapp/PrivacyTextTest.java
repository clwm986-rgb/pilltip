package com.example.pillmasterapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

public class PrivacyTextTest {

    private static String asset(String name) throws IOException {
        return new String(Files.readAllBytes(Paths.get("src/main/assets/privacy", name)), StandardCharsets.UTF_8);
    }

    private static List<PrivacyText.Line> lines(String name) throws IOException {
        return PrivacyText.lines(PrivacyText.fill(asset(name), PrivacyText.blanks(asset("blanks.txt"))));
    }

    @Test
    public void leavesNoMarks() throws IOException {
        for (String name : new String[]{"policy.md", "consent.md"}) {
            List<PrivacyText.Line> lines = lines(name);
            assertTrue(lines.size() > 10);
            for (PrivacyText.Line line : lines) {
                assertFalse(line.text, line.text.contains("|") || line.text.contains("**")
                        || line.text.contains("{{") || line.text.contains("---") || line.text.startsWith("#"));
            }
        }
    }

    @Test
    public void unfoldsTables() {
        List<PrivacyText.Line> lines = PrivacyText.lines(
                "## 표\n| 구분 | 가 | 나 |\n| --- | --- | --- |\n| **항목** | 하나 | **둘** |\n\n## 다음\n글");
        assertEquals("항목", lines.get(1).text);
        assertEquals("가: 하나", lines.get(2).text);
        assertEquals("나: 둘", lines.get(3).text);
        assertEquals(PrivacyText.Kind.STRONG, lines.get(3).kind);
        assertEquals(3, PrivacyText.part(lines, "표").size());
    }

    @Test
    public void findsBothConsents() throws IOException {
        assertEquals(12, PrivacyText.part(lines("consent.md"), "내용 보기: 개인정보 수집·이용 동의").size());
        assertEquals(10, PrivacyText.part(lines("consent.md"), "내용 보기: 민감정보 수집·이용 동의").size());
    }

    @Test
    public void fillsBlanks() throws IOException {
        Map<String, String> values = PrivacyText.blanks("# 설명 = 아님\n이름 = 약팁\n날짜 =\n");
        assertEquals("약팁 [날짜]", PrivacyText.fill("{{이름}} {{날짜}}", values));
        assertEquals(2, values.size());

        String lines = "가\n- 이메일: {{문의 이메일}}\n나\n";
        assertEquals("가\n나\n", PrivacyText.fill(lines, PrivacyText.blanks("문의 이메일 =")));
        assertEquals("가\n- 이메일: a@b.c\n나\n", PrivacyText.fill(lines, PrivacyText.blanks("문의 이메일 = a@b.c")));
        assertFalse(PrivacyText.blanks(asset("blanks.txt")).get("동의 글 버전").isEmpty());
    }
}
