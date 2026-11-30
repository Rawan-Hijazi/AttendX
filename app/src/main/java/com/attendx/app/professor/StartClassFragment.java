package com.attendx.app.professor;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.attendx.app.R;
import com.attendx.app.adapters.ClassAdapter;
import com.attendx.app.adapters.RoomAdapter;
import com.attendx.app.data.CheckInCode;
import com.attendx.app.data.Course;
import com.attendx.app.data.Professor;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Room;
import com.attendx.app.data.Session;
import com.attendx.app.student.SignInActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * 9 · Start class: Spinner (course), room picker, SeekBars (rules) and a ToggleButton (start / end class).
 * While the class runs, the rotating 6-digit check-in code is shown under the button
 * (a new code every 30 seconds, see CheckInCode).
 */
public class StartClassFragment extends Fragment {

    private Session session;
    private Repo repo;
    private List<Course> courses;
    private TextView tvRoom, tvLate, tvFocus, tvCheckinFrom;
    private android.content.res.ColorStateList captionColor; // the caption's normal colour

    // shows the new code every second while the class is running
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            showCode();
            handler.postDelayed(this, 1000);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_start_class, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        session = new Session(requireContext());
        repo = new Repo(requireContext());
        Professor prof = repo.getProfessor(session.userId());
        courses = repo.coursesForProfessor(session.userId());

        // the form is the ListView header, today's classes are the rows
        ListView list = v.findViewById(R.id.lvToday);
        View header = getLayoutInflater().inflate(R.layout.header_start_class, list, false);
        list.addHeaderView(header, null, false);
        list.setAdapter(new ClassAdapter(requireContext(), courses));

        ((TextView) header.findViewById(R.id.tvProfGreeting)).setText(
                getString(R.string.good_afternoon, prof != null ? prof.getFirstName() : ""));
        ((TextView) header.findViewById(R.id.tvClassesToday)).setText(getString(R.string.classes_today_fmt, courses.size()));
        tvRoom = header.findViewById(R.id.tvRoom);
        tvLate = header.findViewById(R.id.tvLate);
        tvFocus = header.findViewById(R.id.tvFocus);
        tvCheckinFrom = header.findViewById(R.id.tvCheckinFrom);
        captionColor = tvCheckinFrom.getTextColors();

        // Spinner: course
        Spinner spCourse = header.findViewById(R.id.spCourse);
        ArrayAdapter<Course> adapter = new ArrayAdapter<>(requireContext(), R.layout.item_spinner, courses);
        adapter.setDropDownViewResource(R.layout.item_spinner_dropdown);
        spCourse.setAdapter(adapter);
        for (int i = 0; i < courses.size(); i++) {
            if (courses.get(i).id == session.courseId()) spCourse.setSelection(i);
        }
        spCourse.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                session.setCourseId(courses.get(position).id);
                showCourse();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        header.findViewById(R.id.rowRoom).setOnClickListener(x -> pickRoom());

        // SeekBars: late after (minutes) and the grace period = total time a student may leave the app
        SeekBar sbLate = header.findViewById(R.id.sbLate);
        SeekBar sbFocus = header.findViewById(R.id.sbFocus);
        sbLate.setProgress(session.lateAfter());
        sbFocus.setProgress(session.focusLimit());
        tvLate.setText(getString(R.string.min_fmt, session.lateAfter()));
        tvFocus.setText(getString(R.string.min_fmt, session.focusLimit()));
        sbLate.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                session.setLateAfter(value);
                tvLate.setText(getString(R.string.min_fmt, value));
            }
        });
        sbFocus.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                int min = Math.max(1, value);
                session.setFocusLimit(min);
                tvFocus.setText(getString(R.string.min_fmt, min));
            }
        });

        // ToggleButton: start / end class (the code is shown only while the class runs)
        ToggleButton toggle = header.findViewById(R.id.tbClass);
        toggle.setChecked(session.classRunning());
        toggle.setOnCheckedChangeListener((b, on) -> {
            session.setClassRunning(on);
            if (on) repo.resetToday(session.courseId()); // a new class: nobody is checked in yet
            ((ProfessorActivity) requireActivity()).updateBluetooth(); // start / stop waiting for students
            Log.d("AttendX", on ? "Class started" : "Class ended");
            Toast.makeText(getContext(), on ? R.string.class_started : R.string.class_ended, Toast.LENGTH_SHORT).show();
            showCode();
        });

        // options menu (PopupMenu): sign out
        v.findViewById(R.id.btnClassMore).setOnClickListener(this::showMenu);
        showCourse();
    }

    @Override
    public void onResume() {
        super.onResume();
        handler.post(tick);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenuInflater().inflate(R.menu.menu_professor, menu.getMenu());
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_sign_out) {
                session.logout();
                Intent i = new Intent(getContext(), SignInActivity.class);
                i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
            }
            return true;
        });
        menu.show();
    }

    private void showCourse() {
        Course c = repo.getCourse(session.courseId());
        if (c == null) return;
        Room r = repo.getRoom(c.room);
        tvRoom.setText(getString(R.string.room_seats_fmt, r.name, r.getSeatCount()));
        showCode();
    }

    // class running: "Check-in code 482 913 · new code in 0:21", otherwise when check-in opens
    private void showCode() {
        if (tvCheckinFrom == null || !isAdded()) return;
        Course c = repo.getCourse(session.courseId());
        if (c == null) return;
        if (session.classRunning()) {
            tvCheckinFrom.setText(getString(R.string.code_live_fmt, CheckInCode.pretty(CheckInCode.current(c.id)),
                    CheckInCode.secondsLeft()));
            tvCheckinFrom.setTextColor(ContextCompat.getColor(requireContext(), R.color.cyan));
        } else {
            // check-in opens 10 minutes before the start time
            String[] p = c.startTime.split(":");
            int min = Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]) - 10;
            tvCheckinFrom.setText(getString(R.string.checkin_from,
                    String.format(java.util.Locale.US, "%d:%02d", min / 60, min % 60)));
            tvCheckinFrom.setTextColor(captionColor);
        }
    }

    // room picker popup: a dialog with the room list (no extra activity)
    private void pickRoom() {
        List<Room> rooms = repo.rooms();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.choose_room)
                .setAdapter(new RoomAdapter(requireContext(), rooms), (dialog, which) -> {
                    repo.setCourseRoom(session.courseId(), rooms.get(which).name);
                    showCourse();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // only one SeekBar method is needed, so the other two are empty here
    private abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
        }
    }
}
