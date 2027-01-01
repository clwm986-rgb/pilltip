package com.example.pillmasterapp;

import java.util.Arrays;

public class TextNormalizeUtil {

    public static String normalizeText(String s) {
        if (s == null) {
            return "";
        }

        s = s.trim().toUpperCase();

        char[] arr = s.toCharArray();
        Arrays.sort(arr);

        return new String(arr);
    }
}