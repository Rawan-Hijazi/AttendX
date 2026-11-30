package com.attendx.app.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseExpandableListAdapter;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import com.attendx.app.R;
import com.attendx.app.data.CheckIn;
import com.attendx.app.ui.Ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** ExpandableListView adapter: groups = status, children = students (with their warning level). */
public class AttendanceAdapter extends BaseExpandableListAdapter {

    public interface OnMark {
        void onMark(CheckIn k, boolean present);
    }

    private static final String[] STATUS = {CheckIn.ONTIME, CheckIn.LATE, CheckIn.LOW, CheckIn.ABSENT,
            CheckIn.EXCUSED};
    private static final int[] NAMES = {R.string.group_ontime, R.string.group_late, R.string.group_low,
            R.string.group_absent, R.string.group_excused};
    private static final String[] TONES = {"cyan", "amber", "red", "neutral", "cyan"};

    private final Context context;
    private final OnMark listener;
    private final List<List<CheckIn>> groups = new ArrayList<>();
    private Map<String, Integer> levels = new HashMap<>(); // student id -> warning level

    public AttendanceAdapter(Context context, OnMark listener) {
        this.context = context;
        this.listener = listener;
        for (int i = 0; i < STATUS.length; i++) groups.add(new ArrayList<>());
    }

    // sort every check-in into its status group
    public void setData(List<CheckIn> all, Map<String, Integer> levels) {
        this.levels = levels;
        for (List<CheckIn> g : groups) g.clear();
        for (CheckIn k : all) {
            for (int i = 0; i < STATUS.length; i++) {
                if (STATUS[i].equals(k.status)) groups.get(i).add(k);
            }
        }
        notifyDataSetChanged();
    }

    @Override
    public int getGroupCount() {
        return groups.size();
    }

    @Override
    public int getChildrenCount(int groupPosition) {
        return groups.get(groupPosition).size();
    }

    @Override
    public List<CheckIn> getGroup(int groupPosition) {
        return groups.get(groupPosition);
    }

    @Override
    public CheckIn getChild(int groupPosition, int childPosition) {
        return groups.get(groupPosition).get(childPosition);
    }

    @Override
    public long getGroupId(int groupPosition) {
        return groupPosition;
    }

    @Override
    public long getChildId(int groupPosition, int childPosition) {
        return getChild(groupPosition, childPosition).id;
    }

    @Override
    public boolean hasStableIds() {
        return false;
    }

    @Override
    public View getGroupView(int groupPosition, boolean isExpanded, View convertView, ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.item_group, parent, false);
        }
        ((TextView) convertView.findViewById(R.id.tvGroupName)).setText(NAMES[groupPosition]);
        TextView count = convertView.findViewById(R.id.tvGroupCount);
        count.setText(String.valueOf(getChildrenCount(groupPosition)));
        Ui.chip(count, TONES[groupPosition]);
        ((ImageView) convertView.findViewById(R.id.ivGroupArrow))
                .setImageResource(isExpanded ? R.drawable.ic_chevron_down : R.drawable.ic_chevron_right);
        return convertView;
    }

    @Override
    public View getChildView(int groupPosition, int childPosition, boolean isLastChild, View convertView, ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.item_student, parent, false);
        }
        CheckIn k = getChild(groupPosition, childPosition);
        ((TextView) convertView.findViewById(R.id.tvChildAvatar)).setText(Ui.initials(k.studentName));
        ((TextView) convertView.findViewById(R.id.tvChildName)).setText(k.studentName);
        String sub = k.seat == null ? "–" : context.getString(R.string.checkin_sub_fmt,
                Ui.statusLabel(context, k), k.seat, k.timeIn == null ? "–" : k.timeIn);
        ((TextView) convertView.findViewById(R.id.tvChildSub)).setText(sub);

        // extra feature: warning level chip (only shown from the 1st warning)
        TextView warn = convertView.findViewById(R.id.tvChildWarn);
        Integer level = levels.get(k.studentId);
        if (level != null && level > 0) {
            warn.setVisibility(View.VISIBLE);
            warn.setText(Ui.warningLabel(context, level));
            Ui.chip(warn, Ui.warningTone(level));
        } else {
            warn.setVisibility(View.GONE);
        }

        // CheckBox = manual present/absent
        CheckBox box = convertView.findViewById(R.id.cbPresent);
        box.setOnCheckedChangeListener(null);
        box.setChecked(k.isPresent());
        box.setOnCheckedChangeListener((b, checked) -> listener.onMark(k, checked));
        return convertView;
    }

    @Override
    public boolean isChildSelectable(int groupPosition, int childPosition) {
        return true;
    }
}
