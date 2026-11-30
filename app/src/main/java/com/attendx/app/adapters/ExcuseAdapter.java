package com.attendx.app.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.attendx.app.R;
import com.attendx.app.data.Excuse;
import com.attendx.app.ui.Ui;

import java.util.ArrayList;
import java.util.List;

/** RecyclerView adapter for the student's excuses (History tab). */
public class ExcuseAdapter extends RecyclerView.Adapter<ExcuseAdapter.Holder> {

    // the fragment decides what happens when the delete button is pressed
    public interface OnDelete {
        void onDelete(Excuse e);
    }

    private final OnDelete listener;
    private List<Excuse> items = new ArrayList<>();

    public ExcuseAdapter(OnDelete listener) {
        this.listener = listener;
    }

    public void setItems(List<Excuse> items) {
        this.items = items;
        notifyDataSetChanged();
    }

    // ViewHolder keeps the views of one row so findViewById runs only once
    static class Holder extends RecyclerView.ViewHolder {
        final TextView course, sub, status;
        final ImageButton delete;

        Holder(View v) {
            super(v);
            course = v.findViewById(R.id.tvExcCourse);
            sub = v.findViewById(R.id.tvExcSub);
            status = v.findViewById(R.id.tvExcStatus);
            delete = v.findViewById(R.id.btnExcDelete);
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_excuse, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Context c = h.itemView.getContext();
        Excuse e = items.get(position);
        h.course.setText(e.courseName);
        h.sub.setText(c.getString(R.string.excuse_sub_fmt, Ui.dayLabel(e.day), e.reason));
        h.status.setText(Ui.excuseLabel(c, e.status));
        Ui.chip(h.status, Ui.excuseTone(e.status));
        // only a pending excuse can be taken back
        boolean pending = Excuse.PENDING.equals(e.status);
        h.delete.setVisibility(pending ? View.VISIBLE : View.INVISIBLE);
        h.delete.setOnClickListener(v -> listener.onDelete(e));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }
}
