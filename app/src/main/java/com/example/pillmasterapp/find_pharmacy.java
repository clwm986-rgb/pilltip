package com.example.pillmasterapp;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.os.Parcelable;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.location.LocationListenerCompat;
import androidx.core.location.LocationManagerCompat;
import androidx.core.location.LocationRequestCompat;

import java.util.ArrayList;
import java.util.List;

/** 지금 있는 곳에서 가까운 약국. 위치는 화면을 보는 동안만 읽고, 휴대폰 안에서만 쓰고 어디에도 보내지 않는다. */
public class find_pharmacy extends AppCompatActivity {

    private static final int FAR = 50_000; // 이보다 멀면 한국 밖으로 봄

    private static final int NEAR = 3_000; // 이 안에 없으면 먼 약국만 나온 까닭을 알림

    private static final int EVERY = 5_000; // 위치를 읽는 간격
    private static final int WAIT = 40_000; // 이만큼 기다려도 위치가 없으면 알림
    private static final int ROUGH_NOW = 11 * 60_000;
    private static final int ROUGH = 300; // 오차가 이보다 크면 거리가 많이 틀릴 수 있음
    private static final int MOVED = 20; // 이만큼 움직이면 거리와 순서를 바꿈

    private ListView list;
    private TextView note, farNote;
    private RadioGroup filter;
    private Location here; // 가장 최근에 읽은 위치
    private Location listed; // 보이는 목록을 찾은 위치
    private TextView from;
    private ArrayAdapter<Pharmacy> adapter;
    private long started; // 위치를 읽기 시작한 때
    private boolean touching = false;
    private Parcelable place; // 다녀와서 되돌릴 목록 자리
    private List<Pharmacy> shown; // 보이는 약국. 찾는 중이거나 못 찾았으면 null
    private final Runnable tick = this::tick, watch = this::watch;
    private final LocationListenerCompat listener = new LocationListenerCompat() {
        @Override
        public void onLocationChanged(@NonNull Location location) {
            moved(location);
        }

        @Override
        public void onProviderDisabled(@NonNull String provider) {
            if (!LocationManagerCompat.isLocationEnabled(manager())) showOff();
        }

        @Override
        public void onProviderEnabled(@NonNull String provider) {
            if (here == null) locate();
        }
    };
    private boolean openedSettings = false;
    private int request = 0; // 늦게 온 예전 결과를 버리기 위한 번호

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.find_pharmacy);
        list = findViewById(R.id.pharmacyList);
        note = (TextView) getLayoutInflater().inflate(R.layout.detail_note, list, false);
        list.addFooterView(note, null, false);
        farNote = (TextView) getLayoutInflater().inflate(R.layout.detail_note, list, false);
        farNote.setText("3km 이내 영업 중인 약국 없음\n가까운 약국은 ‘전체’ 목록에서 확인");
        from = findViewById(R.id.pharmacyFrom);
        filter = findViewById(R.id.pharmacyFilter);
        filter.setOnCheckedChangeListener((group, id) -> {
            if (here == null) return;
            place = null; // 다른 목록이므로 처음부터
            adapter = null;
            load();
        });
        if (hasPermission()) return; // onStart에서 읽기 시작
        if (savedInstanceState == null) askPermission();
        else showNoPermission();
    }

    // 지도나 전화를 쓰고 돌아와도 그사이 움직였을 수 있어 위치를 새로 읽음. 보던 자리는 그대로
    @Override
    protected void onStart() {
        super.onStart();
        waitMinute();
        if (hasPermission()) locate();
    }

    @Override
    protected void onStop() {
        stopLocating();
        list.removeCallbacks(tick);
        if (shown != null) place = list.onSaveInstanceState();
        super.onStop();
    }

    private void waitMinute() {
        list.postDelayed(tick, 60_000 - System.currentTimeMillis() % 60_000);
    }

    /** 화면을 켜 둔 채 여닫는 시각이 지나면 영업 중인지 다시 표시 */
    private void tick() {
        if (shown != null) load(true);
        waitMinute();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!openedSettings) return;
        openedSettings = false;
        if (hasPermission() && here == null) locate();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        touching = action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL;
        return super.dispatchTouchEvent(event);
    }

    private boolean hasPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** 정확한 위치까지 허용했는지 */
    private boolean exact() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void askPermission() {
        ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, @NonNull String[] permissions, @NonNull int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (hasPermission()) locate();
        else showNoPermission();
    }

    private void showNoPermission() {
        boolean canAsk = ActivityCompat.shouldShowRequestPermissionRationale(
                this, Manifest.permission.ACCESS_COARSE_LOCATION);
        message("약국 찾기에 위치 권한 필요", canAsk ? "권한 허용" : "설정 열기", () -> {
            if (canAsk) askPermission();
            else openAppSettings();
        });
    }

    private void openAppSettings() {
        openSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
    }

    private void openSettings(Intent intent) {
        openedSettings = true;
        startActivity(intent);
    }

    private void message(String text, String button, Runnable action) {
        shown = null;
        adapter = null;
        list.setAdapter(null);
        hideList();
        Ui.state(this, R.drawable.ic_info, text, action);
        ((Button) findViewById(R.id.state_retry)).setText(button);
    }

    private LocationManager manager() {
        return (LocationManager) getSystemService(LOCATION_SERVICE);
    }

    private void hideList() {
        list.setVisibility(View.GONE);
        from.setVisibility(View.GONE);
    }

    private void showOff() {
        request++;
        here = null;
        listed = null;
        started = 0; // 꺼져 있다는 안내를 "위치 확인 실패"로 덮지 않게
        message("휴대폰 위치 기능 꺼짐", "설정 열기",
                () -> openSettings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
    }

    /** 지금 위치를 읽기 시작해 화면을 나갈 때까지 계속 읽음 */
    private void locate() {
        stopLocating();
        // 예전 위치와 그 결과는 더 쓰지 않음
        request++;
        here = null;
        listed = null;
        shown = null;
        started = SystemClock.elapsedRealtime();
        LocationManager manager = manager();
        if (LocationManagerCompat.isLocationEnabled(manager)) {
            hideList();
            Ui.loading(this, "현재 위치 확인 중");
            list.postDelayed(watch, EVERY);
        } else {
            showOff();
        }
        LocationRequestCompat every = new LocationRequestCompat.Builder(EVERY)
                .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY).build();
        // 꺼져 있는 방법도 넣어 두어야 켜지는 것을 앎
        for (String provider : new String[]{"fused", LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            if (!manager.getAllProviders().contains(provider)) continue;
            try {
                LocationManagerCompat.requestLocationUpdates(manager, provider, every, listener, Looper.getMainLooper());
                Location last = manager.getLastKnownLocation(provider); // 방금 읽은 것이면 기다리지 않게
                if (last != null) moved(last);
            } catch (SecurityException e) {
                // 대략적인 위치만 허용하면 못 쓰는 방법이 있음
            }
        }
    }

    private void stopLocating() {
        list.removeCallbacks(watch);
        try {
            LocationManagerCompat.removeUpdates(manager(), listener);
        } catch (SecurityException e) {
            Log.w("find_pharmacy", "위치 권한 없음", e); // 권한을 끄면 읽기도 이미 멈춤
        }
    }

    private static long age(Location location) {
        return (SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos()) / 1_000_000;
    }

    private void moved(Location location) {
        // 예전 위치가 먼저 오기도 함. 대략적인 위치는 안드로이드가 10분에 한 번만 주므로 몇 분 전 것인지 적고 씀
        if (isFinishing() || age(location) > (exact() ? Pharmacy.NOW : ROUGH_NOW)) return;
        if (here != null && !Pharmacy.better(here.getAccuracy(), location.getAccuracy(), age(here) - age(location))) return;
        here = location;
        if (shown == null) {
            if (listed == null) load();
        } else if (listed == null || listed.distanceTo(here) >= MOVED) {
            load(true);
        }
        showFrom();
    }

    /** 위치가 오지 않는 동안을 살핌 */
    private void watch() {
        list.postDelayed(watch, EVERY);
        showFrom();
        // 알린 뒤에도 계속 읽어, 위치가 오면 바로 보여 줌
        if (here == null && started != 0 && SystemClock.elapsedRealtime() - started > WAIT) {
            started = 0;
            message("현재 위치 확인 실패", "다시 시도", this::locate);
        }
    }

    /** 지금 위치가 아니거나 정확하지 않으면 목록 위에 적음 */
    private void showFrom() {
        if (here == null || shown == null) return;
        long minutes = age(here) / 60_000;
        boolean exact = exact();
        from.setVisibility(shown.isEmpty() ? View.GONE : View.VISIBLE);
        String before = minutes > 0 ? minutes + "분 전 " : "";
        from.setText(!exact ? before + "대략적인 위치 기준, 눌러서 변경"
                : minutes > 0 ? before + "위치 기준, 현재 위치 확인 중"
                : here.getAccuracy() > ROUGH ? "대략적인 위치 기준, 정확한 위치 확인 중" : "현재 위치 기준");
        from.setOnClickListener(exact ? null : v -> openAppSettings());
        from.setClickable(!exact);
    }

    private void load() {
        load(false);
    }

    /** quiet면 보이는 목록을 두고 찾아, 달라졌을 때만 바꿈 */
    private void load(boolean quiet) {
        int mine = ++request;
        Location at = here;
        listed = at;
        boolean onlyOpen = filter.getCheckedRadioButtonId() == R.id.filterOpen;
        if (!quiet) {
            shown = null;
            hideList();
            Ui.loading(this, "약국 검색 중");
        }
        new Thread(() -> {
            List<Pharmacy> found = null;
            try {
                found = Pharmacy.near(getApplicationContext(), at.getLatitude(), at.getLongitude(), onlyOpen);
            } catch (Exception e) {
                Log.e("find_pharmacy", "약국 찾기 실패", e);
            }
            List<Pharmacy> result = found;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || mine != request) return;
                if (quiet) {
                    if (result == null || shown == null || states(result).equals(states(shown))) return;
                    if (touching) { // 누르는 사이 다른 약국으로 바뀌지 않게 다음 위치 때 바꿈
                        listed = null;
                        return;
                    }
                }
                show(result, onlyOpen);
            });
        }).start();
    }

    private static String states(List<Pharmacy> pharmacies) {
        StringBuilder text = new StringBuilder();
        for (Pharmacy p : pharmacies) {
            if (p.meters <= FAR) text.append(p.name).append(p.meters).append(p.state).append(p.hours).append('\n');
        }
        return text.toString();
    }

    private void show(List<Pharmacy> found, boolean onlyOpen) {
        if (found == null) {
            message("약국 검색 실패", "다시 시도", this::load);
            return;
        }
        while (!found.isEmpty() && found.get(found.size() - 1).meters > FAR) found.remove(found.size() - 1);
        if (found.isEmpty()) {
            message(onlyOpen ? "영업 중으로 확인된 약국 없음\n‘전체’ 목록에서 전화로 확인 필요" : "주변 약국 없음", "다시 시도", this::locate);
            shown = found;
            place = null;
            return;
        }
        shown = found;
        Ui.hideState(this);
        list.setVisibility(View.VISIBLE);
        note.setText(Ui.headline("방문 전 전화로 영업시간 확인 필요\n자료: 국립중앙의료원, " + Pharmacy.made + " 기준"));
        list.removeHeaderView(farNote);
        if (onlyOpen && found.get(0).meters > NEAR) list.addHeaderView(farNote, null, false);
        showFrom();
        if (adapter != null) { // 움직여서 바뀐 것이면 보던 자리 그대로
            adapter.clear();
            adapter.addAll(found);
            place = null;
            return;
        }
        adapter = new ArrayAdapter<Pharmacy>(this, 0, new ArrayList<>(found)) {
            @NonNull
            @Override
            public View getView(int position, View old, @NonNull ViewGroup parent) {
                View view = old != null ? old : getLayoutInflater().inflate(R.layout.pharmacy_item, parent, false);
                bind(view, getItem(position));
                return view;
            }
        };
        list.setAdapter(adapter);
        if (place != null) list.onRestoreInstanceState(place);
        place = null;
    }

    private void bind(View view, Pharmacy p) {
        ((TextView) view.findViewById(R.id.pharmacyName)).setText(p.name);
        ((TextView) view.findViewById(R.id.pharmacyDistance)).setText(p.distanceText());
        ((TextView) view.findViewById(R.id.pharmacyAddress)).setText(p.address);
        String state = new String[]{"영업 중", "영업 전", "영업 종료", "오늘 휴무 또는 정보 없음"}[p.state];
        SpannableString hours = new SpannableString(p.hours.isEmpty() ? state : state + "  오늘 " + p.hours);
        hours.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0, state.length(), 0);
        hours.setSpan(new ForegroundColorSpan(getResources().getColor(
                p.state == Pharmacy.OPEN ? R.color.secondary_text : R.color.text_sub)), 0, state.length(), 0);
        ((TextView) view.findViewById(R.id.pharmacyHours)).setText(hours);

        View call = view.findViewById(R.id.pharmacyCall);
        call.setVisibility(p.phone == null ? View.GONE : View.VISIBLE);
        call.setOnClickListener(v -> open(Uri.fromParts("tel", p.phone, null), Intent.ACTION_DIAL, null));
        // 지도 앱이 없으면 카카오맵 웹으로
        String name = Uri.encode(p.name);
        view.findViewById(R.id.pharmacyWay).setOnClickListener(v -> open(
                Uri.parse("geo:" + p.lat + "," + p.lon + "?q=" + p.lat + "," + p.lon + "(" + name + ")"),
                Intent.ACTION_VIEW,
                Uri.parse("https://map.kakao.com/link/to/" + name + "," + p.lat + "," + p.lon)));
    }

    private void open(Uri uri, String action, Uri other) {
        try {
            startActivity(new Intent(action, uri));
        } catch (ActivityNotFoundException e) {
            if (other != null) open(other, action, null);
            else Toast.makeText(this, "연결할 수 있는 앱 없음", Toast.LENGTH_SHORT).show();
        }
    }

    public void after_back(View v) {
        finish();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.transition.anim_slide_a, R.transition.anim_slide_b);
    }
}
