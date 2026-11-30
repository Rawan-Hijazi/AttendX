package com.attendx.app.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.attendx.app.R;
import com.attendx.app.data.Room;

import java.util.List;

/** Adapter for the room picker popup. */
public class RoomAdapter extends ArrayAdapter<Room> {

    public RoomAdapter(Context context, List<Room> items) {
        super(context, 0, items);
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_room, parent, false);
        }
        Room r = getItem(position);
        if (r != null) {
            ((TextView) convertView.findViewById(R.id.tvRoomName)).setText(r.name);
            ((TextView) convertView.findViewById(R.id.tvRoomSub)).setText(
                    getContext().getString(R.string.room_seats_fmt, r.building, r.getSeatCount()));
        }
        return convertView;
    }
}
