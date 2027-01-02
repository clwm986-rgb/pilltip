package com.example.pillmasterapp;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** 앱에 넣어 둔 자료 파일 열기. 앱이 업데이트되면 새 자료로 다시 복사한다. */
class AssetDb {

    static synchronized SQLiteDatabase open(Context context, String asset) throws IOException {
        long version;
        try {
            version = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException(e);
        }
        File file = context.getDatabasePath(version + "_" + asset);
        if (!file.exists()) {
            file.getParentFile().mkdirs();
            // 복사하다 꺼져도 반쪽 파일을 쓰지 않도록 다 복사한 뒤 이름을 바꾼다
            File temp = new File(file.getPath() + ".tmp");
            try (InputStream in = context.getAssets().open(asset); OutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                out.close();
                if (!temp.renameTo(file)) throw new IOException(asset + " 복사 실패");
            } finally {
                temp.delete(); // 실패했을 때만 남아 있음
            }
            // 새 자료를 다 쓴 뒤에 예전 자료와 쓰다 만 것을 지움
            File[] old = file.getParentFile().listFiles((dir, name) -> name.contains("_" + asset) && !name.equals(file.getName()));
            if (old != null) for (File f : old) f.delete();
        }
        return SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY);
    }

    /** 자료를 받은 날 */
    static String made(SQLiteDatabase db) {
        return DatabaseUtils.stringForQuery(db, "SELECT made FROM info", null)
                .replaceFirst("(\\d+)-0?(\\d+)-0?(\\d+)", "$1년 $2월 $3일");
    }
}
