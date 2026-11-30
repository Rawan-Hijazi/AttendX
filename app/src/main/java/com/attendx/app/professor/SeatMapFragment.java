package com.attendx.app.professor;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.fragment.app.Fragment;

import com.attendx.app.R;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.CheckInCode;
import com.attendx.app.data.Course;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Room;
import com.attendx.app.data.Session;
import com.attendx.app.ui.Refreshable;
import com.attendx.app.ui.Ui;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Screen 7 · Live seat map (lecture: Dynamic User Interface).
 * The seats are NOT in the XML: the grid is built in Java from the room's rows x columns.
 * Students pick their seat when they check in with the code; Distracted students show in red.
 */
public class SeatMapFragment extends Fragment implements Refreshable {

    private Session session;
    private Repo repo;
    private GridLayout grid;
    private ProgressBar pbPresent;
    private TextView tvCodeLine;
    private TextView tvSeatSub, tvPresent, tvPresentPct, tvOnTime, tvLate, tvLow, tvEmpty, tvSaved, tvSavedSub;

    // re-read the database every 5 seconds so new check-ins appear live; the code chip every second
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int ticks;
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (ticks++ % 5 == 0) refresh();
            else showCode();
            handler.postDelayed(this, 1000);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_seat_map, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        session = new Session(requireContext());
        repo = new Repo(requireContext());
        grid = v.findViewById(R.id.gridSeats);
        pbPresent = v.findViewById(R.id.pbPresent);
        tvSeatSub = v.findViewById(R.id.tvSeatSub);
        tvCodeLine = v.findViewById(R.id.tvChairLine); // the same chip now shows the live check-in code
        tvCodeLine.setOnClickListener(x -> ((ProfessorActivity) requireActivity()).openTab(R.id.nav_class));
        tvPresent = v.findViewById(R.id.tvPresent);
        tvPresentPct = v.findViewById(R.id.tvPresentPct);
        tvOnTime = v.findViewById(R.id.tvCountOnTime);
        tvLate = v.findViewById(R.id.tvCountLate);
        tvLow = v.findViewById(R.id.tvCountLow);
        tvEmpty = v.findViewById(R.id.tvCountEmpty);
        tvSaved = v.findViewById(R.id.tvSaved);
        tvSavedSub = v.findViewById(R.id.tvSavedSub);
        v.findViewById(R.id.btnSeatRefresh).setOnClickListener(x -> refresh());
    }

    @Override
    public void onResume() {
        super.onResume();
        ticks = 0;
        handler.post(poll);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(poll);
    }

    @Override
    public void refresh() {
        if (!isAdded() || getView() == null) return;
        showCode();
        Course course = repo.getCourse(session.courseId());
        Room room = repo.getRoom(course.room);
        List<CheckIn> list = repo.attendanceToday(course.id);

        Map<String, CheckIn> bySeat = new HashMap<>();
        int onTime = 0, late = 0, low = 0, present = 0;
        for (CheckIn k : list) {
            if (!k.isPresent()) continue;
            present++;
            if (k.seat != null) bySeat.put(k.seat, k);
            if (CheckIn.LATE.equals(k.status)) late++;
            else if (CheckIn.LOW.equals(k.status)) low++;
            else onTime++;
        }
        int total = Math.max(list.size(), 1);
        int pct = present * 100 / total;

        tvSeatSub.setText(getString(R.string.seat_sub_fmt, course.name, room.name, Repo.nowTime()));
        tvPresent.setText(getString(R.string.present_fmt, present, list.size()));
        tvPresentPct.setText(pct + "%");
        pbPresent.setProgress(pct);
        tvOnTime.setText(getString(R.string.ontime_fmt, onTime));
        tvLate.setText(getString(R.string.late_fmt, late));
        tvLow.setText(getString(R.string.low_fmt, low));
        tvEmpty.setText(getString(R.string.empty_fmt, room.getSeatCount() - bySeat.size()));
        tvSaved.setText(getString(R.string.time_saved_fmt, 6));
        tvSavedSub.setText(getString(R.string.time_saved_sub, "1.5"));

        buildGrid(room, bySeat);
    }

    // the live check-in code (same as on the Class tab), so it can be read out from this screen too
    private void showCode() {
        if (tvCodeLine == null || !isAdded()) return;
        if (session.classRunning()) {
            tvCodeLine.setText(getString(R.string.code_chip_fmt,
                    CheckInCode.pretty(CheckInCode.current(session.courseId())), CheckInCode.secondsLeft()));
            Ui.chip(tvCodeLine, "cyan");
        } else {
            tvCodeLine.setText(R.string.code_chip_off);
            Ui.chip(tvCodeLine, "neutral");
        }
    }

    // dynamic UI: one TextView per seat, added to the GridLayout in code
    private void buildGrid(Room room, Map<String, CheckIn> bySeat) {
        Context c = requireContext();
        grid.removeAllViews();
        grid.setColumnCount(room.cols);
        grid.setRowCount(room.rows);
        int margin = Ui.dp(c, 4);
        for (int row = 0; row < room.rows; row++) {
            for (int col = 0; col < room.cols; col++) {
                String seat = Repo.seatName(row, col);
                CheckIn k = bySeat.get(seat);

                TextView t = new TextView(c);
                t.setGravity(Gravity.CENTER);
                t.setTypeface(ResourcesCompat.getFont(c, R.font.inter_medium));
                t.setTextSize(13);
                t.setText(seat + "\n" + (k != null ? Ui.initials(k.studentName) : "–"));
                t.setTextColor(ContextCompat.getColor(c, colorFor(k)));
                t.setBackground(Ui.seatBox(c, k != null ? k.status : null));
                t.setContentDescription(seat + " " + (k != null ? Ui.statusLabel(c, k) : ""));

                GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                        GridLayout.spec(row, 1f), GridLayout.spec(col, 1f));
                lp.width = 0;
                lp.height = Ui.dp(c, 60);
                lp.setMargins(margin, margin, margin, margin);
                t.setLayoutParams(lp);

                t.setOnClickListener(x -> onSeatClick(seat, k));
                grid.addView(t);
            }
        }
    }

    private int colorFor(CheckIn k) {
        if (k == null) return R.color.text_muted;
        if (CheckIn.LATE.equals(k.status)) return R.color.amber_ink;
        if (CheckIn.LOW.equals(k.status)) return R.color.danger_ink;
        return R.color.cyan_ink;
    }

    // Toast + explicit intent with putExtra
    private void onSeatClick(String seat, CheckIn k) {
        if (k == null) {
            markWithoutPhone(seat);
            return;
        }
        Toast.makeText(getContext(), getString(R.string.seat_toast_fmt, seat, k.studentName,
                Ui.statusLabel(requireContext(), k)), Toast.LENGTH_SHORT).show();
        Intent i = new Intent(getContext(), AttendanceActivity.class);
        i.putExtra(AttendanceActivity.EXTRA_COURSE, session.courseId());
        i.putExtra(AttendanceActivity.EXTRA_STUDENT, k.studentId);
        startActivity(i);
    }

    // a student has no phone (urgent matter): the professor marks them present on this empty seat
    private void markWithoutPhone(String seat) {
        List<CheckIn> absent = repo.absentToday(session.courseId());
        if (!session.classRunning() || absent.isEmpty()) {
            Toast.makeText(getContext(), getString(R.string.seat_empty_fmt, seat), Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[absent.size()];
        for (int i = 0; i < names.length; i++) names[i] = absent.get(i).studentName;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.no_phone_title_fmt, seat))
                .setItems(names, (d, which) -> {
                    CheckIn a = absent.get(which);
                    int lateMin = session.minutesSinceClassStart();
                    repo.checkInAtSeat(session.courseId(), seat, a.studentId, lateMin, lateMin > session.lateAfter());
                    Toast.makeText(getContext(), getString(R.string.no_phone_done_fmt, a.studentName, seat),
                            Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
