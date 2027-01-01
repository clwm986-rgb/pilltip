package com.example.pillmasterapp;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Parcelable;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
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
import androidx.core.content.ContextCompat;
import androidx.core.util.Consumer;
import androidx.core.location.LocationManagerCompat;

import java.util.ArrayList;
import java.util.List;

/** 내 주변 약국. 위치는 휴대폰 안에서만 쓰고 어디에도 보내지 않는다. */
public class find_pharmacy extends AppCompatActivity {

    private static final int FAR = 50_000; // 이보다 멀면 한국 밖으로 봄

    private static final int NEAR = 3_000; // 이 안에 없으면 먼 약국만 나온 까닭을 알림

    private final CancellationSignal cancel = new CancellationSignal();
    private ListView list;
    private TextView note, farNote;
    private RadioGroup filter;
    private Location here;
    private Parcelable place; // 다녀와서 되돌릴 목록 자리
    private List<Pharmacy> shown; // 보이는 약국. 찾는 중이거나 못 찾았으면 null
    private final Runnable tick = this::tick;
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
        farNote.setText("3km 안에 영업 중인 약국 없음\n가까운 약국은 전체에서 확인");
        filter = findViewById(R.id.pharmacyFilter);
        filter.setOnCheckedChangeListener((group, id) -> {
            if (here != null) load();
        });
        if (hasPermission()) locate();
        else if (savedInstanceState == null) askPermission();
        else showNoPermission();
    }

    // 지도나 전화를 쓰고 돌아오면 영업 중인지 다시 계산. 금방 돌아왔으면 보던 자리는 그대로
    @Override
    protected void onRestart() {
        super.onRestart();
        if (openedSettings) return;
        if (here != null && isFresh(here)) {
            place = list.onSaveInstanceState();
            load();
        } else if (hasPermission()) {
            locate();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        waitMinute();
    }

    @Override
    protected void onStop() {
        list.removeCallbacks(tick);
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
        if (hasPermission()) locate();
    }

    @Override
    protected void onDestroy() {
        cancel.cancel();
        super.onDestroy();
    }

    private boolean hasPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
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
        message("가까운 약국을 찾으려면 위치 권한 필요", canAsk ? "권한 허용" : "설정 열기", () -> {
            if (canAsk) askPermission();
            else openSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)));
        });
    }

    private void openSettings(Intent intent) {
        openedSettings = true;
        startActivity(intent);
    }

    private void message(String text, String button, Runnable action) {
        shown = null;
        list.setAdapter(null);
        list.setVisibility(View.GONE);
        Ui.state(this, R.drawable.ic_info, text, action);
        ((Button) findViewById(R.id.state_retry)).setText(button);
    }

    private void locate() {
        // 예전 위치와 그 결과는 더 쓰지 않음
        request++;
        here = null;
        shown = null;
        LocationManager manager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (!LocationManagerCompat.isLocationEnabled(manager)) {
            message("휴대폰 위치 기능 꺼짐", "설정 열기",
                    () -> openSettings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
            return;
        }
        list.setVisibility(View.GONE);
        Ui.loading(this, "위치 확인 중");
        List<String> providers = new ArrayList<>();
        for (String provider : new String[]{"fused", LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            if (manager.getAllProviders().contains(provider) && manager.isProviderEnabled(provider)) providers.add(provider);
        }
        here = recent(manager, providers);
        if (here != null) load();
        else locate(manager, providers);
    }

    private static boolean isFresh(Location location) {
        return SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos() < 3 * 60 * 1_000_000_000L;
    }

    /** 몇 분 안에 확인한 위치가 있으면 기다리지 않고 씀. 없으면 null */
    private Location recent(LocationManager manager, List<String> providers) {
        for (String provider : providers) {
            try {
                Location last = manager.getLastKnownLocation(provider);
                if (last != null && isFresh(last)) return last;
            } catch (SecurityException e) {
                // 대략적인 위치만 허용하면 못 쓰는 방법이 있음
            }
        }
        return null;
    }

    /** 여러 방법으로 한꺼번에 찾아 가장 먼저 온 위치를 씀 */
    private void locate(LocationManager manager, List<String> providers) {
        int mine = request;
        int[] waiting = {providers.size()};
        Consumer<Location> done = location -> {
            waiting[0]--;
            if (isFinishing() || isDestroyed() || mine != request) return;
            // 예전 위치가 먼저 오기도 해서 버리고, 남은 방법의 답을 기다림
            if (location != null && isFresh(location)) {
                here = location;
                load();
            } else if (waiting[0] <= 0) {
                message("위치 확인 실패", "다시 시도", this::locate);
            }
        };
        if (providers.isEmpty()) done.accept(null);
        for (String provider : providers) {
            try {
                LocationManagerCompat.getCurrentLocation(manager, provider, cancel,
                        ContextCompat.getMainExecutor(this), done);
            } catch (SecurityException e) { // 대략적인 위치만 허용하면 못 쓰는 방법이 있음
                done.accept(null);
            }
        }
    }

    private void load() {
        load(false);
    }

    /** quiet면 보이는 목록을 두고 찾아, 달라졌을 때만 바꿈 */
    private void load(boolean quiet) {
        int mine = ++request;
        Location from = here;
        boolean onlyOpen = filter.getCheckedRadioButtonId() == R.id.filterOpen;
        if (!quiet) {
            shown = null;
            list.setVisibility(View.GONE);
            Ui.loading(this, "검색 중");
        }
        new Thread(() -> {
            List<Pharmacy> found = null;
            try {
                found = Pharmacy.near(getApplicationContext(), from.getLatitude(), from.getLongitude(), onlyOpen);
            } catch (Exception e) {
                Log.e("find_pharmacy", "약국 찾기 실패", e);
            }
            List<Pharmacy> result = found;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || mine != request) return;
                if (quiet) {
                    if (result == null || states(result).equals(states(shown))) return;
                    place = list.onSaveInstanceState();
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
            message("약국 찾기 실패", "다시 시도", this::load);
            return;
        }
        while (!found.isEmpty() && found.get(found.size() - 1).meters > FAR) found.remove(found.size() - 1);
        if (found.isEmpty()) {
            message(onlyOpen ? "영업 중으로 확인된 가까운 약국 없음\n전체에서 골라 전화 확인 필요" : "가까운 약국 없음", "다시 시도", this::locate);
            shown = found;
            place = null;
            return;
        }
        shown = found;
        Ui.hideState(this);
        list.setVisibility(View.VISIBLE);
        note.setText("영업시간은 바뀔 수 있음, 방문 전 전화 확인 필요\n국립중앙의료원 자료, " + Pharmacy.made + " 기준");
        list.removeHeaderView(farNote);
        if (onlyOpen && found.get(0).meters > NEAR) list.addHeaderView(farNote, null, false);
        list.setAdapter(new ArrayAdapter<Pharmacy>(this, 0, found) {
            @NonNull
            @Override
            public View getView(int position, View old, @NonNull ViewGroup parent) {
                View view = old != null ? old : getLayoutInflater().inflate(R.layout.pharmacy_item, parent, false);
                bind(view, getItem(position));
                return view;
            }
        });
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
            else Toast.makeText(this, "열 수 있는 앱 없음", Toast.LENGTH_SHORT).show();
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
