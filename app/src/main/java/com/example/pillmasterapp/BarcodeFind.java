package com.example.pillmasterapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;
import android.widget.Toast;

import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 약 상자의 바코드로 약을 찾음. 자료는 assets/barcode.db */
class BarcodeFind {

    // 전문의약품의 네모난 바코드(GS1)는 "01" 뒤 14자리가 약 번호이고 그 뒤에 유효기간 등이 이어짐
    private static final Pattern GS1 = Pattern.compile("^(?:\\][A-Za-z]\\d)?\\u001d?\\(?01\\)?\\d(\\d{13})");
    private static final Pattern EAN = Pattern.compile("^(\\d{13})$");

    static void start(Activity activity) {
        GmsBarcodeScanning.getClient(activity, new GmsBarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_CODE_128)
                        .enableAutoZoom().build())
                .startScan()
                .addOnSuccessListener(barcode -> find(activity, barcode.getRawValue()))
                .addOnFailureListener(e -> {
                    Log.e("BarcodeFind", "바코드 스캔 실패", e);
                    Toast.makeText(activity.getApplicationContext(),
                            "바코드 스캔 준비 중, 인터넷 연결 확인 후 재시도 필요", Toast.LENGTH_LONG).show();
                });
    }

    /** 나라 3자리, 회사 4자리, 품목 4자리. 뒤의 포장 단위는 뺌. 우리나라 약 바코드가 아니면 0 */
    static long product(String raw) {
        if (raw == null) return 0;
        for (Pattern pattern : new Pattern[]{EAN, GS1}) {
            Matcher m = pattern.matcher(raw);
            if (m.find() && m.group(1).startsWith("880")) return Long.parseLong(m.group(1).substring(0, 11));
        }
        return 0;
    }

    private static void find(Activity activity, String raw) {
        new Thread(() -> {
            long item = 0;
            boolean failed = false;
            try (SQLiteDatabase db = AssetDb.open(activity, "barcode.db");
                 Cursor c = db.rawQuery("SELECT item FROM code WHERE code = ?", new String[]{String.valueOf(product(raw))})) {
                if (c.moveToFirst()) item = c.getLong(0);
            } catch (IOException | RuntimeException e) {
                Log.e("BarcodeFind", "바코드 자료 읽기 실패", e);
                failed = true;
            }
            long found = item;
            boolean error = failed;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (found != 0) {
                    activity.startActivity(new Intent(activity, show_detail.class).putExtra("pillId", found));
                    return;
                }
                new AlertDialog.Builder(activity).setTitle(error ? "바코드 검색 실패" : "검색 결과 없음")
                        .setMessage(error ? "이름으로 검색 필요" : "식약처 자료에서 찾지 못한 바코드")
                        .setPositiveButton("이름으로 검색", (dialog, which) ->
                                activity.startActivity(new Intent(activity, name_search.class)))
                        .setNegativeButton("닫기", null).show();
            });
        }).start();
    }
}
