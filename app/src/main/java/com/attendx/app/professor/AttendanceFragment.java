package com.attendx.app.professor;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ExpandableListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.attendx.app.R;
import com.attendx.app.adapters.AttendanceAdapter;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.Course;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Session;
import com.attendx.app.ui.Refreshable;
import com.attendx.app.ui.Ui;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Screen 9 · Attendance list (ExpandableListView) inside AttendanceActivity.
 * Tapping a student tells the activity (interface), which shows StudentDetailFragment:
 * on its own in portrait, next to the list in landscape.
 */
public class AttendanceFragment extends Fragment implements Refreshable {

    /** The activity decides where the detail fragment goes. */
    public interface Listener {
        void onStudentSelected(String studentId);
    }

    private Session session;
    private Repo repo;
    private AttendanceAdapter adapter;
    private String filter = "";
    private TextView tvAttSub, tvAttEmpty;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_attendance, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        session = new Session(requireContext());
        repo = new Repo(requireContext());
        tvAttSub = v.findViewById(R.id.tvAttSub);
        tvAttEmpty = v.findViewById(R.id.tvAttEmpty);

        ExpandableListView list = v.findViewById(R.id.elvAttendance);
        // the professor's manual mark (e.g. a student whose phone died, or to undo Distracted)
        adapter = new AttendanceAdapter(requireContext(), (k, present) -> {
            repo.setPresent(k.id, present);
            Toast.makeText(getContext(), present ? R.string.marked_present : R.string.marked_absent, Toast.LENGTH_SHORT).show();
            refresh();
        });
        list.setAdapter(adapter);
        list.setOnChildClickListener((parent, view, group, child, id) -> {
            openStudent(adapter.getChild(group, child).studentId);
            return true;
        });

        v.findViewById(R.id.btnSearch).setOnClickListener(x -> showSearch());
        v.findViewById(R.id.btnExport).setOnClickListener(x -> exportCsv());
        v.findViewById(R.id.btnSave).setOnClickListener(x -> {
            Log.d("AttendX", "Attendance saved");
            Toast.makeText(getContext(), R.string.attendance_saved, Toast.LENGTH_SHORT).show();
        });

        refresh();
        list.expandGroup(0);
        list.expandGroup(1);
        list.expandGroup(3); // absent: the professor checks these first
    }

    @Override
    public void refresh() {
        if (!isAdded() || getView() == null) return;
        Course course = repo.getCourse(session.courseId());
        tvAttSub.setText(getString(R.string.att_sub_fmt, Ui.dayLabel(Repo.dayString(0)), course.name));
        List<CheckIn> all = repo.attendanceToday(course.id);
        List<CheckIn> shown = new ArrayList<>();
        for (CheckIn k : all) {
            if (filter.isEmpty() || k.studentName.toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT))) {
                shown.add(k);
            }
        }
        // extra feature: warning level of every student (from their saved absences)
        Map<String, Integer> levels = new HashMap<>();
        for (CheckIn k : shown) {
            levels.put(k.studentId, Repo.warningLevel(repo.hoursMissed(k.studentId, course.id)));
        }
        adapter.setData(shown, levels);
        tvAttEmpty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE); // empty state
    }

    private void openStudent(String studentId) {
        if (getActivity() instanceof Listener) ((Listener) getActivity()).onStudentSelected(studentId);
    }

    private void showSearch() {
        EditText input = new EditText(requireContext());
        input.setHint(R.string.search_hint);
        input.setText(filter);
        int pad = Ui.dp(requireContext(), 20);
        input.setPadding(pad, pad / 2, pad, pad / 2);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.search)
                .setView(input)
                .setPositiveButton(R.string.search, (d, w) -> {
                    filter = input.getText().toString().trim();
                    refresh();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    // implicit intent: share the CSV text with any app (email, Drive ...)
    private void exportCsv() {
        Course course = repo.getCourse(session.courseId());
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/csv");
        send.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.export_subject, course.name + " " + Repo.dayString(0)));
        send.putExtra(Intent.EXTRA_TEXT, repo.exportCsv(course.id));
        startActivity(Intent.createChooser(send, getString(R.string.export_csv)));
    }
}
