package com.example.pillmasterapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.style.LeadingMarginSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TabHost;
import android.widget.TextView;

import com.google.firebase.auth.FirebaseAuth;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

/** 여러 화면이 같이 쓰는 모양 */
class Ui {

    /** 화면에 보여 줄 사진의 긴 쪽 최대 크기 */
    static final int PHOTO_SIZE = 2048;

    static final long HOUR = 60 * 60 * 1000;

    /** 로그인 상태에 맞는 첫 화면 */
    static Intent home(Context context) {
        boolean loggedIn = FirebaseAuth.getInstance().getCurrentUser() != null;
        return new Intent(context, loggedIn ? after_login.class : MainActivity.class);
    }

    /** 세로로 찍은 사진은 바로 세우고, 긴 쪽이 max보다 큰 사진은 줄여서 엶. 사진이 아니면 null */
    static Bitmap loadPhoto(Context context, Uri uri, int max) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, options);
        }
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > max) options.inSampleSize *= 2;
        Bitmap photo;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            photo = BitmapFactory.decodeStream(in, null, options);
        }
        if (photo == null) return null;

        int turn;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            turn = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0);
        }
        int angle = turn == ExifInterface.ORIENTATION_ROTATE_90 ? 90
                : turn == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                : turn == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        if (angle == 0) return photo;
        Matrix matrix = new Matrix();
        matrix.postRotate(angle);
        return Bitmap.createBitmap(photo, 0, 0, photo.getWidth(), photo.getHeight(), matrix, true);
    }

    /** 새로 찍을 사진 파일 */
    static File newPhotoFile(Context context) throws IOException {
        cleanCaptures(context, HOUR);
        File dir = captures(context);
        dir.mkdirs();
        return File.createTempFile("JPEG_", ".jpg", dir);
    }

    /** 공유할 PDF 파일. 찍은 사진과 같은 때에 지움 */
    static File newPdfFile(Context context, String name) {
        cleanCaptures(context, HOUR);
        File dir = captures(context);
        dir.mkdirs();
        return new File(dir, name);
    }

    /** 다른 앱이 볼 수 없는 앱 안쪽 폴더. file_paths.xml과 같아야 함 */
    private static File captures(Context context) {
        return new File(context.getCacheDir(), "captures");
    }

    /** 찍고 난 원본과 공유한 PDF가 쌓이지 않게 age밀리초 넘게 지난 것은 지움 */
    static void cleanCaptures(Context context, long age) {
        long limit = System.currentTimeMillis() - age;
        // 두 번째는 예전 버전이 저장하던 곳
        for (File dir : new File[]{captures(context), context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)}) {
            File[] old = dir == null ? null : dir.listFiles((d, name) -> name.startsWith("JPEG_") || name.endsWith(".pdf"));
            if (old == null) continue;
            for (File file : old) if (file.lastModified() <= limit) file.delete();
        }
    }

    static void loading(Activity activity, String text) {
        state(activity, 0, text, null);
    }

    /** 화면 가운데에 그림과 글을 표시. retry가 있으면 "다시 시도" 버튼도 표시 */
    static void state(Activity activity, int icon, String text, Runnable retry) {
        activity.findViewById(R.id.state_box).setVisibility(View.VISIBLE);
        show(activity.findViewById(R.id.state_progress), icon == 0);
        ImageView image = activity.findViewById(R.id.state_icon);
        show(image, icon != 0);
        image.setImageResource(icon);
        ((TextView) activity.findViewById(R.id.state_text)).setText(headline(text));
        View button = activity.findViewById(R.id.state_retry);
        show(button, retry != null);
        button.setOnClickListener(v -> retry.run());
    }

    static void hideState(Activity activity) {
        activity.findViewById(R.id.state_box).setVisibility(View.GONE);
    }

    /** 무엇을 지우는지 보여 주고 확인받기. 다른 휴대폰에서 만든 알람은 시각을 몰라 alarm이 null */
    static void confirmDelete(Activity activity, String name, JSONObject alarm, Runnable delete) {
        confirm(activity, "약 삭제", alarm == null ? name : name + "\n복용 알림 " + PillAlarm.timeText(alarm),
                "약, 복용 알림, 사진 모두 삭제\n삭제 후에는 복구할 수 없음", delete);
    }

    static void confirm(Activity activity, String title, String target, String body, Runnable delete) {
        View view = activity.getLayoutInflater().inflate(R.layout.dialog_delete, null);
        ((TextView) view.findViewById(R.id.dialog_title)).setText(title);
        ((TextView) view.findViewById(R.id.dialog_target)).setText(target);
        ((TextView) view.findViewById(R.id.dialog_body)).setText(body);
        AlertDialog dialog = new AlertDialog.Builder(activity).setView(view).create();
        view.findViewById(R.id.dialog_cancel).setOnClickListener(b -> dialog.dismiss());
        view.findViewById(R.id.dialog_ok).setOnClickListener(b -> {
            dialog.dismiss();
            delete.run();
        });
        dialog.show();
    }

    /** appOff: 앱 알림 전체가 꺼져 있는지. 아니면 복용 알람 종류의 설정을 엶 */
    static void openNotificationSettings(Activity activity, boolean appOff) {
        activity.startActivity(Build.VERSION.SDK_INT >= 26
                ? new Intent(appOff ? Settings.ACTION_APP_NOTIFICATION_SETTINGS
                : Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName())
                .putExtra(Settings.EXTRA_CHANNEL_ID, AlarmReceiver.CHANNEL)
                : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", activity.getPackageName(), null)));
    }

    static void addTab(TabHost host, String text, int content) {
        TextView tab = (TextView) LayoutInflater.from(host.getContext())
                .inflate(R.layout.tab_item, host.getTabWidget(), false);
        tab.setText(text);
        host.addTab(host.newTabSpec(text).setContent(content).setIndicator(tab));
    }

    /** 약 설명 화면의 세 탭 채우기. 자료에 없는 약이면 pill은 null */
    static void showPill(Activity activity, String name, Pill pill, LinearLayout effect, LinearLayout caution) {
        text(activity, R.id.detail_pill_name, name);
        effect.removeAllViews();
        caution.removeAllViews();
        showCareLines(activity, pill == null ? null : pill.care);
        if (pill == null) {
            text(activity, R.id.volumn, Pill.NO_INFO);
            addEmpty(effect);
            addEmpty(caution);
            return;
        }
        text(activity, R.id.company, pill.company);
        // 성분 칸은 자료에 따로 없고 약 이름의 괄호 안에 들어 있음
        text(activity, R.id.ingredient, "제품명 참고");
        text(activity, R.id.volumn, pill.howToUseText());

        showCare(activity, pill.care, caution);

        List<PillCards.Card> effects = PillCards.effect(pill);
        if (effects.isEmpty()) addEmpty(effect);
        for (PillCards.Card card : effects) addCard(effect, card);

        if (!PillCards.hasCaution(pill)) addEmpty(caution);
        for (PillCards.Card card : PillCards.caution(pill)) addCard(caution, card);
    }

    /** 기본 정보 탭의 임부금기, 노인주의 줄 */
    private static void showCareLines(Activity activity, PillCare care) {
        TextView banner = activity.findViewById(R.id.careBanner);
        String title = care == null ? null : care.banner();
        show(banner, title != null);
        banner.setText(title);
        banner.setOnClickListener(v -> {
            TabHost tabs = activity.findViewById(R.id.tabHost1);
            if (tabs == null) tabs = activity.findViewById(R.id.saved_tabHost1);
            tabs.setCurrentTab(2);
        });
        TextView unknown = activity.findViewById(R.id.careUnknown);
        unknown.setText(PillCare.notChecked(care));
        show(unknown, unknown.length() > 0);
    }

    /** 주의 탭의 임부금기와 노인주의. care가 null이면 자료를 읽지 못한 것 */
    private static void showCare(Activity activity, PillCare care, LinearLayout caution) {
        if (care == null) {
            addNote(caution, "임부금기·노인주의 확인 실패\n임산부·고령자는 의사·약사와 상담 필요");
            return;
        }
        for (Map.Entry<String, String> entry : care.reasons.entrySet()) {
            View view = LayoutInflater.from(activity).inflate(R.layout.conflict_item, caution, false);
            ((TextView) view.findViewById(R.id.conflictKind)).setText(entry.getKey());
            ((TextView) view.findViewById(R.id.conflictPills)).setText(PillCare.title(entry.getKey()));
            ((TextView) view.findViewById(R.id.conflictReason)).setText(entry.getValue());
            caution.addView(view);
        }
        for (String kind : care.similar) {
            PillCards.Card card = new PillCards.Card(kind + " 여부 미확인");
            card.lines.add("식약처 " + kind + " 자료에 없어 미확인\n동일 성분의 다른 약은 자료에 있음\n바르는 약, 안약은 예외일 수 있음\n의사 또는 약사와 상담 필요");
            card.warning = true;
            addCard(caution, card);
        }
        String unknown = care.unknown();
        addNote(caution, "임의로 복용 중단 금지\n의사 또는 약사와 먼저 상담 필요\n"
                + (unknown.isEmpty() ? "" : unknown + " 여부 미확인\n자료에 없어도 안전하다는 의미는 아님\n")
                + "자료: 식약처, " + care.made + " 기준");
    }

    /** 첫 줄을 굵게 해서 긴 안내의 요점이 먼저 보이게 함 */
    static CharSequence headline(String text) {
        SpannableString styled = new SpannableString(text);
        int end = text.indexOf('\n');
        styled.setSpan(new StyleSpan(Typeface.BOLD), 0, end < 0 ? text.length() : end, 0);
        return styled;
    }

    private static void addNote(LinearLayout parent, String text) {
        TextView note = (TextView) LayoutInflater.from(parent.getContext()).inflate(R.layout.detail_note, parent, false);
        note.setText(headline(text));
        parent.addView(note);
    }

    private static void text(Activity activity, int id, String text) {
        ((TextView) activity.findViewById(id)).setText(text);
    }

    private static void addEmpty(LinearLayout parent) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.detail_empty, parent, false);
        ((TextView) view.findViewById(R.id.empty_text)).setText(headline(Pill.NO_INFO));
        parent.addView(view);
    }

    private static void addCard(LinearLayout parent, PillCards.Card card) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (card.notice) {
            addNote(parent, card.lines.get(0));
            return;
        }

        View view = inflater.inflate(R.layout.detail_card, parent, false);
        View head = view.findViewById(R.id.card_head);
        TextView title = view.findViewById(R.id.card_title);
        LinearLayout body = view.findViewById(R.id.card_body);
        show(head, card.title != null);
        show(view.findViewById(R.id.card_arrow), card.folds);
        title.setText(card.title);
        if (card.warning) {
            view.setBackgroundResource(R.drawable.card_warn);
            title.setTextColor(parent.getResources().getColor(R.color.warn_text));
        }
        if (card.title == null) body.setPadding(body.getPaddingLeft(), dp(parent, 6), body.getPaddingRight(), 0);

        if (card.folds) {
            fold(view, card, card.open);
            head.setOnClickListener(v -> fold(view, card, body.getVisibility() != View.VISIBLE));
        } else {
            addLines(body, card.lines);
        }
        parent.addView(view);
    }

    private static void fold(View view, PillCards.Card card, boolean open) {
        LinearLayout body = view.findViewById(R.id.card_body);
        // 긴 글이 많아 처음 펼칠 때 글을 넣음
        if (open && body.getChildCount() == 0) addLines(body, card.lines);
        show(body, open);
        view.findViewById(R.id.card_arrow).setRotation(open ? 180 : 0);
        view.findViewById(R.id.card_head).setContentDescription(card.title + (open ? " 접기" : " 펼치기"));
    }

    private static void addLines(LinearLayout body, List<String> lines) {
        LayoutInflater inflater = LayoutInflater.from(body.getContext());
        for (String line : lines) {
            TextView view = (TextView) inflater.inflate(R.layout.detail_line, body, false);
            int level = PillCards.level(line);
            SpannableString text = new SpannableString(line);
            if (level > 0) {
                text.setSpan(new LeadingMarginSpan.Standard(dp(body, level == 1 ? 0 : 22), dp(body, level == 1 ? 22 : 48)),
                        0, text.length(), 0);
            }
            if (level == 2) view.setTextColor(body.getResources().getColor(R.color.text_deep));
            view.setText(text);
            if (body.getChildCount() == 0) { // 첫 줄은 제목에 붙임
                ((LinearLayout.LayoutParams) view.getLayoutParams()).topMargin = dp(body, 8);
            }
            body.addView(view);
        }
    }

    private static void show(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private static int dp(ViewGroup view, int dp) {
        return Math.round(dp * view.getResources().getDisplayMetrics().density);
    }
}
