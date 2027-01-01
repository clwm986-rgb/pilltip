package com.example.pillmasterapp;

import android.content.Context;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.signature.ObjectKey;

import java.io.File;
import java.util.ArrayList;

public class ListViewAdapter extends BaseAdapter {
    // Adapter에 추가된 데이터를 저장하기 위한 ArrayList
    private ArrayList<ListViewItem> listViewItemList = new ArrayList<>();

    // ListViewAdapter의 생성자
    public ListViewAdapter() { }

    // Adapter에 사용되는 데이터의 개수를 리턴
    @Override
    public int getCount() {
        return listViewItemList.size();
    }

    // 지정한 위치(position)에 있는 데이터 리턴
    @Override
    public Object getItem(int position) {
        return listViewItemList.get(position);
    }

    // 지정한 위치(position)에 있는 데이터와 관계된 아이템(row)의 ID를 리턴
    @Override
    public long getItemId(int position) {
        return position;
    }

    public String getPillName(int position) {
        return listViewItemList.get(position).getPill_name();
    }

    // position에 위치한 데이터를 화면에 출력하는데 사용될 View를 리턴
    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        final Context context = parent.getContext();

        if (convertView == null) {
            LayoutInflater inflater = (LayoutInflater) context.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
            convertView = inflater.inflate(R.layout.listview_item, parent, false);
            convertView.findViewById(R.id.imageView1).setClipToOutline(true);
        }

        ImageView pillImageView = convertView.findViewById(R.id.imageView1);
        TextView pillNameTextView = convertView.findViewById(R.id.name);
        TextView nicknameTextView = convertView.findViewById(R.id.name_user);

        ListViewItem listViewItem = listViewItemList.get(position);

        // 별칭이 없으면 약 이름을 크게 표시
        String nickname = listViewItem.getNickname();
        boolean named = nickname != null && !nickname.isEmpty();
        nicknameTextView.setText(named ? nickname : listViewItem.getPill_name());
        String detail = ((named ? listViewItem.getPill_name() + "\n" : "") + listViewItem.getTime()).trim();
        pillNameTextView.setText(detail);
        pillNameTextView.setVisibility(detail.isEmpty() ? View.GONE : View.VISIBLE);

        // 내가 찍은 사진은 사본을 남기지 않고, 식약처 사진만 저장해 둠
        boolean mine = isFile(listViewItem.getImageUrl());
        Glide.with(context)
                .load(listViewItem.getImageUrl())
                .diskCacheStrategy(mine ? DiskCacheStrategy.NONE : DiskCacheStrategy.AUTOMATIC)
                .signature(new ObjectKey(changedAt(listViewItem.getImageUrl()))) // 바꾼 사진이 바로 보이게
                .placeholder(R.drawable.pill_placeholder)
                .error(R.drawable.pill_placeholder)
                .into(pillImageView);

        return convertView;
    }

    static boolean isFile(String imageUrl) {
        return imageUrl != null && imageUrl.startsWith("file:");
    }

    private static long changedAt(String imageUrl) {
        String path = imageUrl == null ? null : Uri.parse(imageUrl).getPath();
        return path == null ? 0 : new File(path).lastModified();
    }

    public void clear() {
        listViewItemList.clear();
    }

    // 아이템 데이터 추가 함수
    public ListViewItem addItem(String pillName, String nickname, String imageUrl, String time) {
        ListViewItem item = new ListViewItem();
        item.setPill_name(pillName == null ? "" : pillName); // 별칭만 넣은 알람
        item.setNickname(nickname);
        item.setImageUrl(imageUrl);
        item.setTime(time);
        listViewItemList.add(item);
        return item;
    }
}
