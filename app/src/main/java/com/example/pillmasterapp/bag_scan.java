package com.example.pillmasterapp;

import android.Manifest;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Point;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.FileProvider;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.function.Consumer;

/** 약봉투를 찍어 여러 약을 한 번에 등록. 사진과 읽은 글자는 휴대폰 안에서만 처리 */
public class bag_scan extends AppCompatActivity {

    private static final int CAPTURE = 1, PICK = 2;

    private boolean searching; // 검색 중에는 등록을 막아 확인 창에서 본 약과 다른 약이 저장되지 않게 함

    /** 등록할 약 하나 */
    static class Item {
        String read = ""; // 봉투에서 읽은 줄. 직접 더한 약이면 ""
        List<Pill> candidates = new ArrayList<>();
        Pill pill; // 아직 고르지 않았으면 null
        boolean guessed;
        boolean unsure; // 용량이나 제형이 봉투와 다름
        boolean uncompared; // 앱의 약 이름에 용량이 없음
        boolean notDaily;
        String use = ""; // 먹는 법을 읽은 줄
        boolean on = true;
        String amount = ""; // 못 읽었으면 비워 두고 사용자가 적게 함
        String days = ""; // 며칠분인지. 비우면 끝나는 날 없음
        boolean[] slots = new boolean[BagText.SLOTS.length];
    }

    /** 화면을 돌려도 이어지는 읽기와 고친 내용 */
    public static class Reading extends ViewModel {
        final MutableLiveData<Integer> state = new MutableLiveData<>(START);
        List<Item> items = new ArrayList<>();
        final Set<String> saved = new HashSet<>(); // 저장하다 멈췄을 때 다시 눌러도 두 번 늘리지 않게
        final int[] minutes = {8 * 60, 12 * 60 + 30, 18 * 60 + 30, 22 * 60};

        void start(Context app, Uri photo, File made) {
            state.setValue(READING);
            new Thread(() -> {
                try (TextRecognizer recognizer = TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build())) {
                    Bitmap bitmap = Ui.loadPhoto(app, photo, 4096);
                    if (bitmap == null) throw new IOException("사진 파일이 깨짐");
                    Text text = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)));
                    List<Item> found = new ArrayList<>();
                    for (BagText.Found f : new BagText(PillDb.all(app)).find(lines(text))) {
                        Item item = item(f);
                        // 짐작한 약과, 두 번 먹을 수 있는 이미 알람이 있는 약은 빼 두고 사용자가 고르게 함
                        item.on = !item.guessed && !hasAlarm(app, item);
                        found.add(item);
                    }
                    items = found;
                    state.postValue(found.isEmpty() ? NOTHING : DONE);
                } catch (Exception | OutOfMemoryError e) {
                    Log.e("bag_scan", "약봉투 읽기 실패", e);
                    state.postValue(FAILED);
                } finally {
                    if (made != null) made.delete(); // 이름과 병원이 적힌 사진이라 읽고 나면 바로 지움
                }
            }).start();
        }

        private static List<BagText.Line> lines(Text text) {
            List<Text.Line> read = new ArrayList<>();
            for (Text.TextBlock block : text.getTextBlocks()) {
                for (Text.Line line : block.getLines()) if (line.getCornerPoints() != null) read.add(line);
            }
            List<BagText.Line> lines = new ArrayList<>();
            if (read.isEmpty()) return lines;
            // 기울게 찍으면 약 이름과 먹는 법의 높이가 어긋나 다른 약의 것과 섞이므로 바로 세움
            List<Float> angles = new ArrayList<>();
            for (Text.Line line : read) angles.add(line.getAngle());
            Collections.sort(angles);
            Matrix level = new Matrix();
            level.setRotate(-angles.get(angles.size() / 2));
            for (Text.Line line : read) {
                Point[] p = line.getCornerPoints(); // 왼쪽 위부터 시계 방향
                float[] xy = {p[0].x, p[0].y, p[1].x, p[1].y, p[2].x, p[2].y, p[3].x, p[3].y};
                level.mapPoints(xy);
                lines.add(new BagText.Line(line.getText(), Math.round(xy[0]),
                        Math.round((xy[1] + xy[3]) / 2), Math.round((xy[5] + xy[7]) / 2)));
            }
            return lines;
        }

        private static Item item(BagText.Found found) {
            Item item = new Item();
            item.read = found.read;
            item.candidates = found.candidates;
            item.guessed = found.guessed;
            item.unsure = found.unsure;
            item.uncompared = found.uncompared;
            item.notDaily = found.notDaily;
            item.use = found.use;
            if (found.days > 0) item.days = String.valueOf(found.days);
            if (found.candidates.size() == 1 && !found.unsure) item.pill = found.candidates.get(0);
            if (found.amount > 0) item.amount = Stock.number(found.amount);
            item.slots = found.slots;
            return item;
        }
    }

    private static final int START = 0, READING = 1, DONE = 2, NOTHING = 3, FAILED = 4;

    private Reading reading;
    private String photoPath;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.bag_scan);
        if (savedInstanceState != null) photoPath = savedInstanceState.getString("photoPath");
        reading = new ViewModelProvider(this).get(Reading.class);
        reading.state.observe(this, this::show);
        // 등록한 알람이 보이려면 Android 13부터 알림 권한 필요
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("photoPath", photoPath);
    }

    private void show(int state) {
        boolean list = state == DONE;
        visible(R.id.bagStart, state != READING && !list);
        visible(R.id.bagResult, list);
        visible(R.id.bagSaveBox, list);
        if (state == READING) Ui.loading(this, "약봉투 분석 중");
        else Ui.hideState(this);
        ((TextView) findViewById(R.id.bagGuide)).setText(state == NOTHING
                ? "약 이름을 찾지 못함, 다시 촬영 필요" : state == FAILED
                ? "약봉투 분석 실패, 다시 촬영 필요" : "약 이름과 복용법이 보이게 촬영");
        if (list) showItems();
    }

    private void visible(int id, boolean visible) {
        findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void showItems() {
        int[] times = {R.id.bagTime0, R.id.bagTime1, R.id.bagTime2, R.id.bagTime3};
        for (int i = 0; i < times.length; i++) {
            int slot = i;
            Button button = findViewById(times[i]);
            button.setText(BagText.SLOTS[i] + " " + clock(reading.minutes[i]));
            button.setOnClickListener(v -> new TimePickerDialog(this, (picker, hour, minute) -> {
                reading.minutes[slot] = hour * 60 + minute;
                showItems();
            }, reading.minutes[slot] / 60, reading.minutes[slot] % 60, false).show());
        }
        ViewGroup box = findViewById(R.id.bagList);
        box.removeAllViews();
        for (Item item : reading.items) box.addView(card(item, box));
        showCount();
    }

    private static String clock(int minutes) {
        return String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private View card(Item item, ViewGroup box) {
        View card = getLayoutInflater().inflate(R.layout.bag_item, box, false);
        CheckBox name = card.findViewById(R.id.bagName);
        name.setSaveEnabled(false); // 카드마다 번호가 같아 화면이 되살아날 때 값이 섞임
        name.setText(item.pill != null ? item.pill.name.replace("(", "\u200B(") : item.candidates.isEmpty() ? "약 선택 필요" : "유사한 약 " + item.candidates.size() + "개, 선택 필요");
        name.setTextColor(getResources().getColor(item.pill == null ? R.color.warn_text : R.color.text));
        name.setChecked(item.on);

        TextView read = card.findViewById(R.id.bagRead);
        String company = item.pill == null || item.pill.company == null ? "" : item.pill.company;
        List<String> lines = new ArrayList<>();
        if (!company.isEmpty()) lines.add(company);
        if (!item.read.isEmpty()) lines.add("인식된 글자: " + item.read);
        if (!item.use.isEmpty()) lines.add("인식된 복용법: " + item.use);
        else if (!item.read.isEmpty()) lines.add("복용법 미확인, 직접 입력 필요");
        read.setText(TextUtils.join("\n", lines));
        visible(read, read.length() > 0);
        TextView caution = card.findViewById(R.id.bagGuessed);
        List<String> cautions = new ArrayList<>();
        if (item.pill == null && item.unsure) cautions.add("용량 또는 제형 불일치, 직접 선택 필요");
        if (item.pill != null && item.guessed) cautions.add("이름이 일부 다름, 확인 필요");
        if (item.pill != null && item.uncompared) cautions.add("용량 비교 불가, 확인 필요");
        if (hasAlarm(this, item)) cautions.add("알림 등록된 약, 추가 수령 시에만 선택");
        if (item.notDaily) cautions.add("매일 복용하는 약인지 확인 필요");
        caution.setText(TextUtils.join("\n", cautions));
        visible(caution, !cautions.isEmpty());

        Button change = card.findViewById(R.id.bagChange);
        change.setText(item.pill == null ? "약 선택" : "약 변경");
        change.setOnClickListener(v -> choose(item));

        View body = card.findViewById(R.id.bagBody);
        visible(body, item.on);
        name.setOnCheckedChangeListener((button, checked) -> {
            item.on = checked;
            visible(body, checked);
            showCount();
        });

        int[] slots = {R.id.bagSlot0, R.id.bagSlot1, R.id.bagSlot2, R.id.bagSlot3};
        for (int i = 0; i < slots.length; i++) {
            int slot = i;
            CheckBox check = card.findViewById(slots[i]);
            check.setSaveEnabled(false);
            check.setChecked(item.slots[i]);
            check.setOnCheckedChangeListener((button, checked) -> item.slots[slot] = checked);
        }
        EditText amount = card.findViewById(R.id.bagAmount);
        amount.setSaveEnabled(false);
        amount.setText(item.amount);
        amount.addTextChangedListener(typed(text -> item.amount = text));
        EditText days = card.findViewById(R.id.bagDays);
        days.setSaveEnabled(false);
        days.setText(item.days);
        days.addTextChangedListener(typed(text -> item.days = text));
        return card;
    }

    private static TextWatcher typed(Consumer<String> changed) {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                changed.accept(s.toString().trim());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };
    }

    private static boolean hasAlarm(Context context, Item item) {
        return item.pill != null && PillAlarm.hasPill(context, item.pill.id, item.pill.name);
    }

    private static void visible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void showCount() {
        int count = 0;
        for (Item item : reading.items) if (item.on) count++;
        Button save = findViewById(R.id.bagSave);
        boolean ready = count > 0 && !searching;
        save.setText(searching ? "약 검색 중" : count == 0 ? "등록할 약 없음" : "약 " + count + "개 등록");
        save.setEnabled(ready);
        save.setAlpha(ready ? 1 : .4f);
    }

    /** 비슷한 약이 여럿이면 그중에서 고르고, 없으면 이름으로 검색 */
    private void choose(Item item) {
        if (item.candidates.size() > 1 || item.pill == null && !item.candidates.isEmpty()) pick("약 선택", item.candidates, item);
        else search(item);
    }

    private void pick(String title, List<Pill> pills, Item item) {
        String[] names = new String[pills.size()];
        for (int i = 0; i < names.length; i++) {
            Pill pill = pills.get(i);
            names[i] = pill.name + (pill.company == null ? "" : "\n" + pill.company);
        }
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(names, (dialog, which) -> {
                    item.pill = pills.get(which);
                    item.guessed = false;
                    item.uncompared = false;
                    item.on = !hasAlarm(this, item);
                    if (!reading.items.contains(item)) reading.items.add(item);
                    showItems();
                })
                .setPositiveButton("이름 검색", (dialog, which) -> search(item))
                .setNegativeButton("닫기", null).show();
    }

    private void search(Item item) {
        if (searching) {
            toast("약 검색 중");
            return;
        }
        View view = getLayoutInflater().inflate(R.layout.bag_search, null);
        EditText input = view.findViewById(R.id.bagQuery);
        new AlertDialog.Builder(this).setTitle("약 이름 검색").setView(view)
                .setPositiveButton("검색", (dialog, which) -> {
                    String query = input.getText().toString().trim();
                    if (query.isEmpty()) return;
                    find(query, pills -> {
                        if (pills == null) toast("약 검색 실패");
                        else if (pills.isEmpty()) toast("검색 결과 없음");
                        else pick(pills.size() == PillDb.LIMIT ? "검색 결과 " + PillDb.LIMIT + "개까지 표시" : "검색 결과", pills, item);
                    });
                })
                .setNegativeButton("닫기", null).show();
    }

    private void find(String query, Consumer<List<Pill>> done) {
        searching = true;
        showCount();
        new Thread(() -> {
            List<Pill> found = null;
            try {
                found = PillDb.searchByName(this, query);
            } catch (IOException | RuntimeException e) {
                Log.e("bag_scan", "검색 실패", e);
            }
            List<Pill> pills = found;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                searching = false;
                showCount();
                done.accept(pills);
            });
        }).start();
    }

    private void toast(String text) {
        Toast.makeText(getApplicationContext(), text, Toast.LENGTH_LONG).show();
    }

    public void add_click(View v) {
        search(new Item());
    }

    public void save_click(View v) {
        List<Long> seen = new ArrayList<>();
        for (Item item : reading.items) {
            if (!item.on) continue;
            if (item.pill == null) {
                toast("선택하지 않은 약 확인 필요");
                return;
            }
            if (seen.contains(item.pill.id)) {
                toast("중복된 약 확인 필요\n" + item.pill.name);
                return;
            }
            seen.add(item.pill.id);
            List<Integer> times = new ArrayList<>();
            for (int i = 0; i < item.slots.length; i++) {
                if (!item.slots[i]) continue;
                if (times.contains(reading.minutes[i])) {
                    toast("복용 시간 중복 선택됨\n" + item.pill.name);
                    return;
                }
                times.add(reading.minutes[i]);
            }
            if (times.isEmpty()) {
                toast("복용 시간 선택 필요\n" + item.pill.name);
                return;
            }
            if (amount(item) <= 0) {
                toast("1회 개수 확인 필요\n" + item.pill.name);
                return;
            }
            if (!item.days.isEmpty() && (days(item) < 1 || days(item) > BagText.MOST_DAYS)) {
                toast("복용 일수 확인 필요\n" + item.pill.name);
                return;
            }
        }
        confirm();
    }

    /** 화면 아래쪽 약을 보지 않고 등록하지 않게 모두 모아 한 번 보여 줌 */
    private void confirm() {
        StringBuilder text = new StringBuilder();
        int count = 0;
        boolean ends = false, goesOn = false;
        for (Item item : reading.items) {
            if (!item.on) continue;
            count++;
            if (item.days.isEmpty()) goesOn = true;
            else ends = true;
            text.append(item.pill.name).append('\n');
            for (int i = 0; i < item.slots.length; i++) {
                if (!item.slots[i]) continue;
                text.append(BagText.SLOTS[i]).append(' ').append(clock(reading.minutes[i])).append(slotText(item, i)).append('\n');
            }
            text.append(stockText(item)).append('\n');
        }
        if (ends) text.append("종료일 이후에는 알림 없음");
        if (goesOn) text.append(ends ? "\n" : "").append(ends ? "나머지 약은 " : "").append("직접 끌 때까지 매일 알림");
        new AlertDialog.Builder(this).setTitle("약 " + count + "개 등록 확인").setMessage(text)
                .setPositiveButton("등록", (dialog, which) -> checkNotification())
                .setNegativeButton("다시 확인", null).show();
    }

    private String slotText(Item item, int slot) {
        if (reading.saved.contains(key(item, slot))) return ", 등록됨";
        String end = endDay(item, slot);
        List<Integer> same = findSame(item, slot, "1111111");
        if (same.isEmpty()) return ", " + Stock.number(amount(item)) + "개" + (end.isEmpty() ? "" : ", " + PillAlarm.dayText(end) + "까지");
        // 더 받아 온 약이면 먼저 있던 알람이 그만큼 더 울려야 함
        String later = PillAlarm.laterEnd(this, same, Calendar.getInstance(), days(item));
        Set<String> changes = new LinkedHashSet<>();
        String name = "";
        for (int id : same) {
            JSONObject alarm = PillAlarm.load(this, id);
            // 로그인 없이 만든 식구의 알람일 수도 있어 별칭을 보여 줌
            name = alarm.optString("nickname").isEmpty() ? "" : "(" + alarm.optString("nickname") + ")";
            if (!alarm.optString("end").isEmpty()) {
                changes.add("\n기존 알림" + name + (later.isEmpty() ? " 종료일 삭제" : " 종료일 " + PillAlarm.dayText(later) + "로 연장"));
            }
            double amount = alarm.optDouble("amount", 1);
            if (amount != amount(item)) {
                changes.add("\n기존 알림" + name + " 1회 " + Stock.number(amount) + "개에서 " + Stock.number(amount(item)) + "개로 변경");
            }
        }
        StringBuilder text = new StringBuilder(!everyDay(item, slot) ? "\n기존 알림" + name + " 있음, 나머지 요일도 등록되지 않음"
                : changes.isEmpty() ? ", 기존 알림" + name + "이 있어 제외" : "");
        for (String change : changes) text.append(change);
        return text.toString();
    }

    /** 적어 둔 남은 개수가 어떻게 바뀌는지. 그대로면 "" */
    private String stockText(Item item) {
        double got = 0;
        for (int i = 0; i < item.slots.length; i++) {
            if (!item.slots[i] || reading.saved.contains(key(item, i))) continue;
            List<Integer> same = findSame(item, i, "1111111");
            if (same.isEmpty() ? !Stock.counts(this, item.pill.id, item.pill.name) : counted(same) == 0) continue;
            if (days(item) > 0) got += days(item) * amount(item);
            else if (same.isEmpty() || PillAlarm.laterEnd(this, same, Calendar.getInstance(), 0) != null) return "남은 개수 삭제됨, 다시 입력 필요\n";
        }
        return got == 0 ? "" : "남은 개수에 " + Stock.number(got) + "개 추가\n";
    }

    /** 남은 개수를 적어 둔 알람. 없으면 0 */
    private int counted(List<Integer> ids) {
        for (int id : ids) if (PillAlarm.load(this, id).has("left")) return id;
        return 0;
    }

    private String key(Item item, int slot) {
        return item.pill.id + "/" + reading.minutes[slot];
    }

    /** 이 시각에 마지막으로 울릴 날. 시각마다 일수만큼 울리게 따로 셈 */
    private String endDay(Item item, int slot) {
        return item.days.isEmpty() ? "" : PillAlarm.endDay(Calendar.getInstance(), reading.minutes[slot] / 60, reading.minutes[slot] % 60, days(item));
    }

    private static int days(Item item) {
        return item.days.matches("\\d{1,3}") ? Integer.parseInt(item.days) : 0;
    }

    /** 같은 시각 알람이 모든 요일에 있는지 */
    private boolean everyDay(Item item, int slot) {
        for (int i = 0; i < 7; i++) if (!hasSame(item, slot, "0000000".substring(i + 1) + "1" + "0000000".substring(7 - i))) return false;
        return true;
    }

    private boolean hasSame(Item item, int slot, String days) {
        return !findSame(item, slot, days).isEmpty();
    }

    private List<Integer> findSame(Item item, int slot, String days) {
        return PillAlarm.findSame(this, 0, reading.minutes[slot] / 60, reading.minutes[slot] % 60,
                days, item.pill.id, item.pill.name, "");
    }

    private void checkNotification() {
        boolean appOff = !NotificationManagerCompat.from(this).areNotificationsEnabled();
        if (!appOff && !AlarmReceiver.channelOff(this)) {
            save();
            return;
        }
        new AlertDialog.Builder(this).setTitle("알림이 꺼진 상태")
                .setMessage("복용 시간이 되어도 알림이 오지 않음\n휴대폰 설정에서 약팁 알림 허용 필요")
                .setPositiveButton("설정 열기", (dialog, which) -> Ui.openNotificationSettings(this, appOff))
                .setNegativeButton("그대로 등록", (dialog, which) -> save()).show();
    }

    /** 숫자가 아니면 0 */
    private static double amount(Item item) {
        try {
            return Double.parseDouble(item.amount);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void save() {
        if (delete_account.erasing) {
            toast("계정 삭제 중에는 저장·삭제 불가");
            return;
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        // 먹는 약 정보는 동의한 뒤에만 서버에 저장
        boolean upload = user != null && privacy_consent.given(this);
        CollectionReference pills = upload ? FirebaseFirestore.getInstance().collection("Users")
                .document(user.getUid()).collection("Pills") : null;
        WriteBatch batch = upload ? FirebaseFirestore.getInstance().batch() : null;

        int saved = 0, same = 0;
        boolean full = false;
        int id = (int) (System.currentTimeMillis() & 0x7fffffff);
        for (Item item : reading.items) {
            boolean added = false, skipped = false;
            for (int i = 0; i < item.slots.length && item.on && !full; i++) {
                if (!item.slots[i]) continue;
                int hour = reading.minutes[i] / 60, minute = reading.minutes[i] % 60;
                if (reading.saved.contains(key(item, i))) {
                    skipped = true;
                    continue;
                }
                double got = days(item) * amount(item);
                List<Integer> before = findSame(item, i, "1111111");
                if (!before.isEmpty()) {
                    String later = PillAlarm.laterEnd(this, before, Calendar.getInstance(), days(item));
                    boolean changed = later != null;
                    for (int old : before) {
                        JSONObject alarm = PillAlarm.load(this, old);
                        if (!alarm.optString("end").isEmpty()) full |= !PillAlarm.setEnd(this, old, later);
                        if (full) break;
                        if (alarm.optDouble("amount", 1) == amount(item)) continue;
                        Stock.set(this, old, null, amount(item));
                        changed = true;
                    }
                    if (full) break;
                    int counted = counted(before);
                    if (counted != 0 && (got > 0 || later != null)) {
                        Stock.refill(this, counted, got);
                        changed = true;
                    }
                    reading.saved.add(key(item, i));
                    if (changed) added = true;
                    else skipped = true;
                    continue;
                }
                do id = id == Integer.MAX_VALUE ? 1 : id + 1; while (PillAlarm.prefs(this).contains(String.valueOf(id)));
                if (!PillAlarm.save(this, id, true, hour, minute, "1111111", endDay(item, i), "", item.pill.name, item.pill.id)) {
                    full = true;
                    break;
                }
                Stock.set(this, id, null, amount(item));
                Stock.refill(this, id, got);
                reading.saved.add(key(item, i));
                PillAlarm.schedule(this, id);
                if (upload) batch.set(pills.document(String.valueOf(id)),
                        add_pill_user.pillData(item.pill.name, "", item.pill.company, item.pill.id, ""));
                added = true;
            }
            if (added) saved++;
            else if (skipped) same++;
        }
        IntakeLog.today(this);
        if (upload && saved > 0) {
            // 인터넷이 없으면 연결된 뒤 자동으로 이어지므로 기다리지 않음
            Context app = getApplicationContext();
            batch.commit().addOnFailureListener(e -> {
                Log.e("bag_scan", "내 알약 저장 실패", e);
                Toast.makeText(app, "‘복용 중인 약’에 저장 실패\n알림은 휴대폰에 저장 완료", Toast.LENGTH_LONG).show();
            });
        }
        if (full) {
            // 이 화면에 남아 다시 누르면 이미 저장한 시간은 건너뜀
            toast("약 " + saved + "개만 등록됨, 저장 공간 확인 필요");
            return;
        }
        toast("약 " + saved + "개 등록 완료" + (same > 0 ? ", " + same + "개는 이미 등록됨" : "")
                + (user != null && !upload ? "\n개인정보 동의 전, 이 휴대폰에만 저장" : ""));
        startActivity(Ui.home(this).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    public void pick_click(View v) {
        startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), PICK);
    }

    public void camera_click(View v) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 1);
            Toast.makeText(this, "카메라 권한 허용 필요", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (camera.resolveActivity(getPackageManager()) == null) {
            toast("카메라 앱 없음");
            return;
        }
        try {
            File file = Ui.newPhotoFile(this);
            photoPath = file.getAbsolutePath();
            startActivityForResult(camera.putExtra(MediaStore.EXTRA_OUTPUT,
                    FileProvider.getUriForFile(this, getPackageName() + ".provider", file)), CAPTURE);
        } catch (IOException e) {
            Log.e("bag_scan", "사진 파일 만들기 실패", e);
            toast("촬영 실패, 저장 공간 확인 필요");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK) {
            if (requestCode == CAPTURE && photoPath != null) new File(photoPath).delete();
            return;
        }
        if (requestCode == CAPTURE && photoPath != null) {
            File file = new File(photoPath);
            reading.start(getApplicationContext(), Uri.fromFile(file), file);
        } else if (requestCode == PICK && data != null && data.getData() != null) {
            reading.start(getApplicationContext(), data.getData(), null);
        }
    }

    public void after_back(View v) {
        onBackPressed();
    }

    // 고친 내용을 실수로 잃지 않게 한 번 물음
    @Override
    public void onBackPressed() {
        if (reading.state.getValue() != DONE) {
            super.onBackPressed();
            return;
        }
        new AlertDialog.Builder(this).setTitle("등록하지 않고 나가기").setMessage("인식된 약 목록이 삭제됨")
                .setPositiveButton("나가기", (dialog, which) -> finish())
                .setNegativeButton("계속 등록", null).show();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
    }
}
