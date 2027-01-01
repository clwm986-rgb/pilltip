package com.example.pillmasterapp;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.bumptech.glide.Glide;

import java.util.ArrayList;

public class ListViewAdapterResult extends BaseAdapter {

    private ArrayList<ListViewItem> listViewItemList = new ArrayList<>();

    public ListViewAdapterResult() {
    }

    @Override
    public int getCount() {
        return listViewItemList.size();
    }

    @Override
    public Object getItem(int position) {
        return listViewItemList.get(position);
    }

    @Override
    public long getItemId(int position) {
        return listViewItemList.get(position).getId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        final Context context = parent.getContext();

        if (convertView == null) {
            LayoutInflater inflater = (LayoutInflater) context.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
            convertView = inflater.inflate(R.layout.result_item, parent, false);
            convertView.findViewById(R.id.pill_img).setClipToOutline(true);
        }

        ImageView pillImageView = convertView.findViewById(R.id.pill_img);
        TextView pillNameTextView = convertView.findViewById(R.id.pill_name);

        ListViewItem item = listViewItemList.get(position);

        pillNameTextView.setText(item.getPill_name());

        Glide.with(context)
                .load(item.getImageUrl())
                .placeholder(R.drawable.pill_placeholder)
                .error(R.drawable.pill_placeholder)
                .into(pillImageView);

        return convertView;
    }

    public String getPillName(int position) {
        return listViewItemList
                .get(position)
                .getPill_name();
    }

    public void addItem(Long id, String imageUrl, String name) {
        ListViewItem item = new ListViewItem();
        item.setId(id);
        item.setImageUrl(imageUrl);
        item.setPill_name(name);
        listViewItemList.add(item);
    }
}