package com.attendx.app.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.attendx.app.R;
import com.attendx.app.data.CheckIn;
import com.attendx.app.ui.Ui;

import java.util.List;

/** ListView adapter for the check-in history (History tab). */
public class CheckInAdapter extends ArrayAdapter<CheckIn> {

    public CheckInAdapter(Context context, List<CheckIn> items) {
        super(context, 0, items);
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        // reuse old rows when scrolling
        if (convertView == null) {
            convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_checkin, parent, false);
        }
        CheckIn k = getItem(position);
        TextView course = convertView.findViewById(R.id.tvHistCourse);
        TextView sub = convertView.findViewById(R.id.tvHistSub);
        TextView status = convertView.findViewById(R.id.tvHistStatus);
        if (k != null) {
            course.setText(k.courseName);
            sub.setText(getContext().getString(R.string.checkin_sub_fmt, Ui.dayLabel(k.day),
                    k.seat == null ? "–" : k.seat, k.timeIn == null ? "–" : k.timeIn));
            status.setText(Ui.statusLabel(getContext(), k));
            Ui.chip(status, Ui.toneFor(k.status));
        }
        return convertView;
    }
}
