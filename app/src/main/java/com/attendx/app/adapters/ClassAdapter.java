package com.attendx.app.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.attendx.app.R;
import com.attendx.app.data.Course;
import com.attendx.app.ui.Ui;

import java.util.List;

/** ListView adapter for the professor's classes today. */
public class ClassAdapter extends ArrayAdapter<Course> {

    public ClassAdapter(Context context, List<Course> items) {
        super(context, 0, items);
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_class, parent, false);
        }
        Course c = getItem(position);
        if (c != null) {
            ((TextView) convertView.findViewById(R.id.tvClassRowName)).setText(c.name);
            ((TextView) convertView.findViewById(R.id.tvClassRowSub)).setText(
                    getContext().getString(R.string.class_row_sub, c.section, c.room, c.startTime));
            TextView chip = convertView.findViewById(R.id.tvClassRowChip);
            chip.setText(position == 0 ? R.string.next : R.string.later);
            Ui.chip(chip, position == 0 ? "cyan" : "neutral");
        }
        return convertView;
    }
}
