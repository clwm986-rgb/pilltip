package com.example.pillmasterapp;


import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.FileProvider;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

public class add_pill_user extends AppCompatActivity {

    /** 내 알약에 올리는 동안 화면을 돌려도 끝나면 첫 화면으로 가게 남겨 둠 */
    public static class Saving extends ViewModel {
        /** 저장이 끝났을 때 보여 줄 글 */
        final MutableLiveData<String> done = new MutableLiveData<>();
    }

    private Saving saving;

    private Switch alarmSwitch;
    CheckBox Mon_rb, Sun_rb, Tue_rb, Wed_rb, Thu_rb, Fri_rb, Sat_rb;

    final Context context = this;
    File img_internal_dir;
    String img_file_name;
    String pill_name;
    static final String TAG = "add_pill_user";
    private Bitmap img;
    private ImageView mImageView;
    final static int PICK_IMAGE = 1;
    final static int CAPTURE_IMAGE = 2;
    private String mCurrentPhotoPath;
    EditText et_nickname;
    private EditText stockLeft, stockAmount;
    private String endDay = ""; // 마지막으로 울릴 날. 없으면 ""
    private String shownLeft = ""; // 화면을 열 때 적혀 있던 개수
    private int stockId; // 그 개수를 가져온 알람
    private double openedLeft; // 그때 실제 개수. 모자라면 0보다 작고 화면에는 0으로 보임
    TextView pill_name_info;
    static String nickname;
    String pill_comp;
    private int alarmId = 0;
    private long itemSeq = 0; // 품목기준코드. 모르면 0
    private boolean asked = false; // 고칠 알람을 이미 골랐는지
    private boolean removePhoto = false;
    private Uri photoUri; // 새로 고른 사진
    public static BitmapDrawable pill_img;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ContextWrapper cw = new ContextWrapper(getApplicationContext());
        img_internal_dir = cw.getDir("imgageDir", context.MODE_PRIVATE);

        setContentView(R.layout.add_pill_user);
        pill_name_info = findViewById(R.id.textView6);
        mImageView = findViewById(R.id.imageView);
        mImageView.setClipToOutline(true);

        Button photoBtn = findViewById(R.id.button);
        photoBtn.setOnClickListener(v -> photoDialogRadio());

        final TimePicker picker = findViewById(R.id.timePicker);
        picker.setIs24HourView(false);
        et_nickname = findViewById(R.id.nick);
        stockLeft = findViewById(R.id.stock_left);
        stockAmount = findViewById(R.id.stock_amount);
        findViewById(R.id.end_day).setOnClickListener(v -> pickEndDay());

        alarmSwitch = findViewById(R.id.switch1);
        Mon_rb = findViewById(R.id.Button_Mon);
        Sun_rb = findViewById(R.id.Button_Sun);
        Tue_rb = findViewById(R.id.Button_Tue);
        Wed_rb = findViewById(R.id.Button_Wed);
        Thu_rb = findViewById(R.id.Button_Thu);
        Fri_rb = findViewById(R.id.Button_Fri);
        Sat_rb = findViewById(R.id.Button_Sat);

        Button saveBtn = findViewById(R.id.button2);
        saveBtn.setOnClickListener(v -> {
            nickname = et_nickname.getText().toString().trim();

            picker.clearFocus(); // 키보드로 치던 숫자까지 반영
            int hour_24, minute;
            if (Build.VERSION.SDK_INT >= 23) {
                hour_24 = picker.getHour();
                minute = picker.getMinute();
            } else {
                hour_24 = picker.getCurrentHour();
                minute = picker.getCurrentMinute();
            }

            Calendar calendar = Calendar.getInstance();
            calendar.set(Calendar.HOUR_OF_DAY, hour_24);
            calendar.set(Calendar.MINUTE, minute);
            diaryNotification(calendar);
        });

        TextView company = findViewById(R.id.textView5);
        pill_name = getIntent().getStringExtra("pillName");
        if (pill_name != null) {
            ((TextView) findViewById(R.id.add_title)).setText("약 등록");
            pill_comp = getIntent().getStringExtra("company");
            itemSeq = getIntent().getLongExtra("itemSeq", 0);
            pill_name_info.setText(pill_name);
            if (pill_img != null) {
                mImageView.setImageDrawable(pill_img);
                img = pill_img.getBitmap();
            }
            if (pill_comp != null) {
                company.setText(pill_comp);
            }
        }
        if (pill_comp == null) company.setVisibility(View.GONE);

        if (savedInstanceState == null) {
            alarmSwitch.setChecked(true);
            int opened = getIntent().getIntExtra(PillAlarm.EXTRA_ID, 0);
            JSONObject alarm = PillAlarm.load(this, opened);
            if (alarm != null && PillAlarm.isMine(alarm)) {
                asked = true;
                showAlarm(opened, alarm, picker);
            } else {
                openSavedAlarm(picker);
            }
        } else {
            // 화면이 다시 만들어져도 고치던 알람을 이어서 저장
            alarmId = savedInstanceState.getInt("alarmId");
            shownLeft = savedInstanceState.getString("shownLeft", "");
            showEndDay(savedInstanceState.getString("endDay", ""));
            stockId = savedInstanceState.getInt("stockId");
            openedLeft = savedInstanceState.getDouble("openedLeft");
            mCurrentPhotoPath = savedInstanceState.getString("photoPath");
            photoUri = savedInstanceState.getParcelable("photoUri");
            removePhoto = savedInstanceState.getBoolean("removePhoto");
            if (photoUri != null) img = loadPhoto(photoUri);
            if (img != null) mImageView.setImageBitmap(img);
            else if (!removePhoto) showSavedPhoto();
            if (pill_name == null) {
                pill_name = savedInstanceState.getString("pillName");
                if (pill_name != null) pill_name_info.setText(pill_name);
            }
            itemSeq = savedInstanceState.getLong("itemSeq");
            asked = savedInstanceState.getBoolean("asked");
            if (!asked) openSavedAlarm(picker);
        }

        findViewById(R.id.delete_alarm).setOnClickListener(v -> deleteAlarm());
        showDeleteButton();

        saving = new ViewModelProvider(this).get(Saving.class);
        saving.done.observe(this, text -> {
            Toast.makeText(getApplicationContext(), text, Toast.LENGTH_LONG).show();
            openAfterLogin();
        });

        // Android 13부터 알림 권한을 직접 요청해야 알람이 보임
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("alarmId", alarmId);
        outState.putString("shownLeft", shownLeft);
        outState.putString("endDay", endDay);
        outState.putInt("stockId", stockId);
        outState.putDouble("openedLeft", openedLeft);
        outState.putString("pillName", pill_name);
        outState.putLong("itemSeq", itemSeq);
        outState.putBoolean("asked", asked);
        outState.putString("photoPath", mCurrentPhotoPath);
        outState.putParcelable("photoUri", photoUri);
        outState.putBoolean("removePhoto", removePhoto);
    }

    // 저장된 알람을 고칠지, 새 알람을 만들지 고르기. 알약을 골라 들어왔으면 그 알약의 알람만 표시
    private void openSavedAlarm(TimePicker picker) {
        List<Integer> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (String key : new TreeSet<>(PillAlarm.prefs(this).getAll().keySet())) {
            int id = Integer.parseInt(key);
            JSONObject alarm = PillAlarm.load(this, id);
            if (alarm == null || !PillAlarm.isMine(alarm)) continue;
            if (pill_name != null) {
                if (!isSamePill(alarm)) continue;
                names.add("등록된 알림 수정 (" + PillAlarm.timeText(alarm) + ")" + phoneOnly(id));
            } else {
                String name = alarm.optString("nickname");
                if (name.isEmpty()) name = alarm.optString("pillName");
                if (name.isEmpty()) name = "이름 없음";
                names.add(name + " " + PillAlarm.timeText(alarm) + phoneOnly(id));
            }
            ids.add(id);
        }
        if (ids.isEmpty()) {
            asked = true;
            return;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        if (pill_name != null) {
            names.add("시간 추가");
            builder.setTitle("이미 등록된 약").setOnCancelListener(dialog -> finish());
        } else {
            builder.setTitle("등록된 알림").setNegativeButton("새 알림", (dialog, which) -> asked = true)
                    .setOnCancelListener(dialog -> asked = true);
        }
        builder.setItems(names.toArray(new String[0]), (dialog, which) -> {
            asked = true;
            if (which < ids.size()) {
                showAlarm(ids.get(which), PillAlarm.load(this, ids.get(which)), picker);
            } else {
                // 같은 약이므로 별칭과 사진은 그대로 가져옴
                int from = ids.get(0);
                for (int id : ids) {
                    if (phoneOnly(id).isEmpty()) { // 남은 개수를 같이 쓰는 내 알람을 먼저 고름
                        from = id;
                        break;
                    }
                }
                et_nickname.setText(PillAlarm.load(this, from).optString("nickname"));
                showStock(from);
                // 로그인 전 알람과는 개수를 같이 쓰지 않으므로, 보이는 개수를 새로 적은 것으로 저장
                if (!phoneOnly(from).isEmpty()) shownLeft = "";
                File photo = PillAlarm.photoFile(this, from);
                if (photo.exists()) {
                    photoUri = Uri.fromFile(photo);
                    img = loadPhoto(photoUri);
                }
                if (img != null) mImageView.setImageBitmap(img);
            }
        });
        AlertDialog dialog = builder.create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
    }

    /** 로그인한 동안, 내 알약에는 나오지 않는 알람 표시 */
    private String phoneOnly(int id) {
        return FirebaseAuth.getInstance().getCurrentUser() != null && PillAlarm.isShared(this, id)
                ? "\n이 휴대폰 전용 알림" : "";
    }

    /** 저장된 알람을 고칠 때만 표시. 동의 전이거나 서버 저장이 거절된 알람은 복용중인 알약에 없어 여기서만 지울 수 있음 */
    private void showDeleteButton() {
        findViewById(R.id.delete_alarm).setVisibility(
                PillAlarm.load(this, alarmId) != null ? View.VISIBLE : View.GONE);
    }

    private void deleteAlarm() {
        JSONObject alarm = PillAlarm.load(this, alarmId);
        if (alarm == null) return;
        String name = alarm.optString("nickname");
        if (name.isEmpty()) name = alarm.optString("pillName");
        Ui.confirmDelete(this, name, alarm, () -> {
            if (locked()) return;
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            boolean shared = PillAlarm.isShared(this, alarmId);
            if (!PillAlarm.delete(this, alarmId)) {
                Toast.makeText(getApplicationContext(), "알림 삭제 실패, 저장 공간 확인 필요", Toast.LENGTH_LONG).show();
                return;
            }
            IntakeLog.today(this); // 안 먹은 오늘 것이 달력에 남지 않게
            // 계정에 올렸을 수도 있으므로 같이 지움. 인터넷이 없으면 연결된 뒤 이어짐
            if (user != null && !shared) {
                Context app = getApplicationContext();
                FirebaseFirestore.getInstance().collection("Users").document(user.getUid())
                        .collection("Pills").document(String.valueOf(alarmId)).delete()
                        .addOnFailureListener(e -> {
                            // 서버에 없던 약일 수도 있어 알람은 되살리지 않음
                            Log.e(TAG, "내 알약 삭제 실패", e);
                            Toast.makeText(app, "계정에서 삭제 실패\n‘복용 중인 약’에서 다시 삭제", Toast.LENGTH_LONG).show();
                        });
            }
            Toast.makeText(getApplicationContext(), "알림 삭제 완료", Toast.LENGTH_SHORT).show();
            after_back(null);
        });
    }

    /** 계정을 지우는 중이거나 고치는 사이 계정이 바뀌었으면 알리고 true */
    private boolean locked() {
        JSONObject alarm = PillAlarm.load(this, alarmId);
        boolean other = alarm != null && !PillAlarm.isMine(alarm);
        if (!delete_account.erasing && !other) return false;
        Toast.makeText(this, other ? "로그인 계정 변경됨, 알림 다시 열기 필요" : "계정 삭제 중에는 저장·삭제 불가",
                Toast.LENGTH_SHORT).show();
        return true;
    }

    private boolean isSamePill(JSONObject alarm) {
        long saved = alarm.optLong("itemSeq");
        if (saved != 0 && itemSeq != 0) return saved == itemSeq;
        return pill_name.equals(alarm.optString("pillName"));
    }

    /** 사진이 없거나 열 수 없으면 null */
    private Bitmap loadPhoto(Uri uri) {
        try {
            return Ui.loadPhoto(this, uri, Ui.PHOTO_SIZE);
        } catch (IOException | SecurityException e) {
            Log.e(TAG, "사진 열기 실패", e);
            return null;
        }
    }

    private void showAlarm(int id, JSONObject alarm, TimePicker picker) {
        alarmId = id;
        showDeleteButton();
        showSavedPhoto();
        et_nickname.setText(alarm.optString("nickname"));
        showStock(id);
        showEndDay(alarm.optString("end"));
        String savedPill = alarm.optString("pillName");
        if (!savedPill.isEmpty()) {
            pill_name = savedPill;
            pill_name_info.setText(savedPill);
        }
        if (itemSeq == 0) itemSeq = alarm.optLong("itemSeq");
        alarmSwitch.setChecked(alarm.optBoolean("on"));
        picker.setCurrentHour(alarm.optInt("hour"));
        picker.setCurrentMinute(alarm.optInt("minute"));

        CheckBox[] boxes = {Sun_rb, Mon_rb, Tue_rb, Wed_rb, Thu_rb, Fri_rb, Sat_rb};
        String days = alarm.optString("days");
        for (int i = 0; i < boxes.length; i++) boxes[i].setChecked(days.charAt(i) == '1');
    }

    private void showEndDay(String day) {
        endDay = day;
        ((Button) findViewById(R.id.end_day)).setText("종료일 " + (day.isEmpty() ? "없음" : PillAlarm.dayText(day)));
    }

    private void pickEndDay() {
        Calendar today = Calendar.getInstance(), shown = endDay.isEmpty() ? today : PillAlarm.day(endDay);
        DatePickerDialog dialog = new DatePickerDialog(this, (view, year, month, day) ->
                showEndDay(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)),
                shown.get(Calendar.YEAR), shown.get(Calendar.MONTH), shown.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(today.getTimeInMillis());
        dialog.setButton(DialogInterface.BUTTON_NEUTRAL, "종료일 없음", (d, which) -> showEndDay(""));
        dialog.show();
    }

    /** 켜도 한 번도 울리지 않는 끝나는 날인지. 오늘 마지막 알람이 울린 뒤 다른 것만 고치는 경우는 아님 */
    private boolean neverRings(int hour, int minute, String days) {
        if (endDay.isEmpty()) return false;
        JSONObject old = PillAlarm.load(this, alarmId);
        if (old != null && old.optBoolean("on") && old.optInt("hour") == hour && old.optInt("minute") == minute && days.equals(old.optString("days"))
                && endDay.equals(old.optString("end")) && endDay.equals(IntakeLog.key(Calendar.getInstance()))) return false;
        return IntakeLog.key(PillAlarm.nextTime(Calendar.getInstance(), hour, minute, days, 0)).compareTo(endDay) > 0;
    }

    private void showStock(int id) {
        JSONObject alarm = PillAlarm.load(this, id);
        stockId = id;
        openedLeft = alarm.optDouble("left", 0);
        shownLeft = alarm.has("left") ? Stock.number(Math.max(0, openedLeft)) : "";
        stockLeft.setText(shownLeft);
        stockAmount.setText(Stock.number(alarm.optDouble("amount", 1)));
    }

    /** 적은 개수. 비어 있으면 empty, 숫자가 아니면 null */
    private static Double count(EditText field, double empty) {
        String text = field.getText().toString().trim();
        if (text.isEmpty()) return empty;
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) { // "."만 적은 경우
            return null;
        }
    }

    // 뒤로가기 버튼 클릭 시
    public void after_back(View v) {
        if (isTaskRoot()) {
            startActivity(Ui.home(this));
        }
        finish();
    }

    void diaryNotification(Calendar calendar) {
        // 일요일부터 토요일 순서 (Calendar.DAY_OF_WEEK - 1)
        CheckBox[] boxes = {Sun_rb, Mon_rb, Tue_rb, Wed_rb, Thu_rb, Fri_rb, Sat_rb};
        StringBuilder days = new StringBuilder();
        for (CheckBox box : boxes) days.append(box.isChecked() ? '1' : '0');

        boolean on = alarmSwitch.isChecked();
        if (on && days.indexOf("1") < 0) {
            Toast.makeText(this, "알림 요일을 1개 이상 선택", Toast.LENGTH_SHORT).show();
            return;
        }

        if (nickname.isEmpty() && (pill_name == null || pill_name.isEmpty())) {
            Toast.makeText(this, "약 별칭 입력 필요", Toast.LENGTH_SHORT).show();
            return;
        }

        Double amount = count(stockAmount, 1);
        if (count(stockLeft, -1) == null || amount == null || amount <= 0) {
            Toast.makeText(this, "입력한 약 개수 확인 필요", Toast.LENGTH_SHORT).show();
            return;
        }

        if (on && neverRings(calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), days.toString())) {
            Toast.makeText(this, "종료일까지 알림 없음, 종료일 확인 필요", Toast.LENGTH_LONG).show();
            return;
        }

        if (on && PillAlarm.hasSame(this, alarmId, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE),
                days.toString(), itemSeq, pill_name == null ? "" : pill_name, nickname)) {
            Toast.makeText(this, "같은 약의 같은 시간 알림이 이미 있음", Toast.LENGTH_LONG).show();
            return;
        }

        boolean appOff = !NotificationManagerCompat.from(this).areNotificationsEnabled();
        if (on && (appOff || AlarmReceiver.channelOff(this))) {
            String dayText = days.toString();
            new AlertDialog.Builder(this)
                    .setTitle("알림이 꺼진 상태")
                    .setMessage("복용 시간이 되어도 알림이 오지 않음\n휴대폰 설정에서 약팁 알림 허용 필요")
                    .setPositiveButton("설정 열기", (dialog, which) -> Ui.openNotificationSettings(this, appOff))
                    .setNegativeButton("그대로 저장", (dialog, which) -> saveAlarm(calendar, true, dayText))
                    .show();
            return;
        }
        saveAlarm(calendar, on, days.toString());
    }

    private void saveAlarm(Calendar calendar, boolean on, String days) {
        if (locked()) return;
        // 저장을 다시 눌러도 같은 알람을 고쳐 쓰도록 번호를 유지
        if (alarmId == 0) alarmId = (int) (System.currentTimeMillis() & 0x7fffffff);
        if (!PillAlarm.save(this, alarmId, on, calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE), days, endDay, nickname, pill_name, itemSeq)) {
            Toast.makeText(this, "알림 저장 실패, 저장 공간 확인 필요", Toast.LENGTH_LONG).show();
            return;
        }
        showDeleteButton(); // 서버 저장이 거절되면 이 화면에 남음
        // 안 고쳤으면 화면을 연 뒤에 위젯에서 체크해 줄어든 개수를 그대로 둠
        boolean sameLeft = stockLeft.getText().toString().trim().equals(shownLeft);
        // 모자란 채 0으로 보이던 것은 0 그대로 저장해도 새로 적은 것. 그사이 체크가 바뀌었으면 바뀐 개수를 둠
        // 새 시간을 추가할 때는 고친 것이 아니므로 모자란 개수를 그대로 이어받음
        JSONObject stock = PillAlarm.load(this, stockId);
        if (stockId == alarmId && openedLeft < 0 && stock != null && stock.optDouble("left", 0) == openedLeft) sameLeft = false;
        Stock.set(this, alarmId, sameLeft ? null : count(stockLeft, -1), count(stockAmount, 1));
        // 이 화면에서 바로 또 저장하면 방금 저장한 개수와 비교
        shownLeft = stockLeft.getText().toString().trim();
        stockId = alarmId;
        openedLeft = 0;
        PillAlarm.schedule(this, alarmId);
        NotificationManagerCompat.from(this).cancel(alarmId); // 고치기 전 이름으로 떠 있는 알림

        save();
    }

    private void photoDialogRadio() {
        final CharSequence[] PhotoModels = {"갤러리에서 선택", "카메라로 촬영", "기본 사진 사용"};
        AlertDialog.Builder alt_bld = new AlertDialog.Builder(this);
        alt_bld.setTitle("약 사진 등록");
        alt_bld.setSingleChoiceItems(PhotoModels, -1, (dialog, item) -> {
            dialog.dismiss();
            if (item == 0) {
                Intent intent = new Intent();
                intent.setType("image/*");
                intent.setAction(Intent.ACTION_GET_CONTENT);
                startActivityForResult(intent, PICK_IMAGE);
            } else if (item == 1) {
                takePictureFromCameraIntent();
            } else {
                mImageView.setImageResource(R.drawable.pill_placeholder);
                img = null;
                photoUri = null;
                removePhoto = true;
            }
        });
        alt_bld.show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK) return;
        Uri uri = null;
        if (requestCode == PICK_IMAGE && data != null) {
            uri = data.getData();
        } else if (requestCode == CAPTURE_IMAGE && mCurrentPhotoPath != null) {
            uri = Uri.fromFile(new File(mCurrentPhotoPath));
        }
        Bitmap photo = uri == null ? null : loadPhoto(uri);
        if (photo == null) {
            Toast.makeText(this, "사진을 열 수 없음", Toast.LENGTH_SHORT).show();
            return;
        }
        img = photo;
        photoUri = uri;
        removePhoto = false;
        mImageView.setImageBitmap(img);
    }

    private void takePictureFromCameraIntent() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 2);
            Toast.makeText(this, "카메라 권한 허용 필요", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
            File photoFile;
            try {
                photoFile = createImageFile();
            } catch (IOException ex) {
                return;
            }
            if (photoFile != null) {
                Uri photoURI = FileProvider.getUriForFile(this,
                        getPackageName() + ".provider", photoFile);
                takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoURI);
                startActivityForResult(takePictureIntent, CAPTURE_IMAGE);
            }
        }
    }

    private File createImageFile() throws IOException {
        File image = Ui.newPhotoFile(this);
        mCurrentPhotoPath = image.getAbsolutePath();
        return image;
    }

    // 직접 찍은 원본은 저장할 때 따로 복사하므로 화면을 닫으면 지움
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing() && mCurrentPhotoPath != null) new File(mCurrentPhotoPath).delete();
    }

    private void save() {
        nickname = et_nickname.getText().toString().trim();

        try {
            savePhoto();
        } catch (IOException e) {
            Log.e(TAG, "사진 저장 실패", e);
            Toast.makeText(this, "사진 저장 실패, 다시 시도 필요", Toast.LENGTH_SHORT).show();
        }

        // 로그인 없이 만든 알람은 계정에 올리지 않고 이 휴대폰에만 저장
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || PillAlarm.isShared(this, alarmId)) {
            Toast.makeText(this, alarmSwitch.isChecked() ? "알림 저장 완료" : "저장 완료, 알림은 꺼진 상태",
                    Toast.LENGTH_SHORT).show();
            if (user == null) after_back(null);
            else openAfterLogin();
            return;
        }

        // 먹는 약 정보는 동의한 뒤에만 서버에 저장
        if (!privacy_consent.given(this)) {
            Toast.makeText(this, "개인정보 동의 전, 이 휴대폰에만 저장", Toast.LENGTH_LONG).show();
            openAfterLogin();
            return;
        }

        Map<String, Object> pillData = pillData(pill_name, nickname, pill_comp, itemSeq,
                photoFile().exists() ? Uri.fromFile(photoFile()).toString() : "");

        // 화면을 돌리면 이 화면은 사라지므로 아래에서는 화면 대신 saving을 씀
        MutableLiveData<String> done = saving.done;
        Context app = getApplicationContext();

        // 같은 알람을 다시 저장해도 내 알약이 두 개가 되지 않게 알람 번호로 저장
        // 인터넷이 없으면 Firestore가 답하지 않음. 저장은 연결된 뒤 자동으로 이어짐
        Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(() -> done.setValue("휴대폰에 저장 완료\n인터넷 연결 후 ‘복용 중인 약’에 표시"), 7000);

        FirebaseFirestore.getInstance().collection("Users").document(user.getUid())
                .collection("Pills").document(String.valueOf(alarmId))
                .set(pillData, SetOptions.merge())
                .addOnSuccessListener(saved -> {
                    handler.removeCallbacksAndMessages(null);
                    done.setValue("약 저장 완료");
                })
                .addOnFailureListener(e -> {
                    handler.removeCallbacksAndMessages(null);
                    Log.e(TAG, "내 알약 저장 실패", e);
                    Toast.makeText(app, "‘복용 중인 약’에 저장 실패\n알림은 휴대폰에 저장 완료", Toast.LENGTH_LONG).show();
                });
    }

    /** 내 알약에 올리는 내용 */
    static Map<String, Object> pillData(String pillName, String nickname, String company, long itemSeq, String imageUrl) {
        Map<String, Object> pillData = new HashMap<>();
        pillData.put("pill_name", pillName);
        pillData.put("nickname", nickname);
        if (company != null) pillData.put("company", company);
        if (itemSeq != 0) pillData.put("item_seq", itemSeq);
        pillData.put("imageUrl", imageUrl);
        pillData.put("alarmTime", System.currentTimeMillis());
        return pillData;
    }

    private void openAfterLogin() {
        // 등록하는 동안 거친 화면을 닫고, 찍은 사진이 떠 있어도 첫 화면이 나오게 새로 엶
        startActivity(Ui.home(this).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        overridePendingTransition(R.transition.anim_slide_in_left, R.transition.anim_slide_out_right);
        finish();
    }

    private File photoFile() {
        return PillAlarm.photoFile(this, alarmId);
    }

    private void savePhoto() throws IOException {
        File file = photoFile();
        if (img != null) {
            file.getParentFile().mkdirs();
            // 저장 공간이 모자라도 원래 사진이 깨지지 않게 다 쓴 뒤 이름을 바꿈
            File part = new File(file.getPath() + ".part");
            boolean done;
            try (FileOutputStream out = new FileOutputStream(part)) {
                done = img.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            if (!done || !part.renameTo(file)) {
                part.delete();
                throw new IOException("사진 쓰기 실패");
            }
        } else if (removePhoto) {
            file.delete();
        }
    }

    private void showSavedPhoto() {
        if (photoFile().exists()) {
            mImageView.setImageBitmap(loadPhoto(Uri.fromFile(photoFile())));
        }
    }
}
