package com.attendx.app.student;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.app.Activity;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.Fragment;

import com.attendx.app.R;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.Course;
import com.attendx.app.data.Excuse;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Room;
import com.attendx.app.data.Session;
import com.attendx.app.data.Student;
import com.attendx.app.ui.Notify;
import com.attendx.app.ui.Refreshable;
import com.attendx.app.ui.RingView;
import com.attendx.app.ui.Ui;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Screen 3 · Student Home: today's class (check in with the code), focus numbers and the absence warning level. */
public class HomeFragment extends Fragment implements Refreshable {

    private static final int REQ_EXCUSE = 10;

    private Session session;
    private Repo repo;
    private Course course;
    private Room room;

    private TextView tvGreeting, tvDate, tvClassStatus, tvClassName, tvClassInfo, tvScore, tvFocusToday, tvPickups,
            tvStreak, tvAttendancePct, tvMissed, tvFindSub, tvWarnLevel, tvExcuseStatus;
    private RingView ringScore;
    private ProgressBar pbAttendance;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        session = new Session(requireContext());
        repo = new Repo(requireContext());

        tvGreeting = v.findViewById(R.id.tvGreeting);
        tvDate = v.findViewById(R.id.tvDate);
        tvClassStatus = v.findViewById(R.id.tvClassStatus);
        tvClassName = v.findViewById(R.id.tvClassName);
        tvClassInfo = v.findViewById(R.id.tvClassInfo);
        ringScore = v.findViewById(R.id.ringScore);
        tvScore = v.findViewById(R.id.tvScore);
        tvFocusToday = v.findViewById(R.id.tvFocusToday);
        tvPickups = v.findViewById(R.id.tvPickups);
        tvStreak = v.findViewById(R.id.tvStreak);
        tvAttendancePct = v.findViewById(R.id.tvAttendancePct);
        pbAttendance = v.findViewById(R.id.pbAttendance);
        tvMissed = v.findViewById(R.id.tvMissed);
        tvFindSub = v.findViewById(R.id.tvFindSub);
        tvWarnLevel = v.findViewById(R.id.tvWarnLevel);
        tvExcuseStatus = v.findViewById(R.id.tvExcuseStatus);

        v.findViewById(R.id.btnBell).setOnClickListener(x -> checkAttendanceWarning(requireContext(), true));
        v.findViewById(R.id.btnMaps).setOnClickListener(x -> openInMaps());
        v.findViewById(R.id.btnMore).setOnClickListener(this::showMenu);
        // not checked in yet: the focus button asks for the professor's code first
        v.findViewById(R.id.btnFocus).setOnClickListener(x -> {
            StudentActivity a = (StudentActivity) requireActivity();
            if (!CodeCheckIn.isCheckedInNow(repo, session)) a.startCheckIn();
            else a.openTab(R.id.nav_focus);
        });
        // explicit intent with an extra; the Excuse screen sends a result back
        v.findViewById(R.id.btnExcuse).setOnClickListener(x -> {
            Intent i = new Intent(getContext(), ExcuseActivity.class);
            i.putExtra(ExcuseActivity.EXTRA_COURSE, course.id);
            FocusTracker.openingOwnScreen(); // our own screen: not "away from class"
            startActivityForResult(i, REQ_EXCUSE);
        });
        // explicit intent with an extra
        v.findViewById(R.id.rowFindClass).setOnClickListener(x -> openCampusMap());
    }

    @Override
    public void onResume() {
        super.onResume();
        load(); // refresh every time the tab is shown
    }

    @Override
    public void refresh() {
        if (isAdded() && getView() != null) load();
    }

    // result from ExcuseActivity
    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXCUSE && resultCode == Activity.RESULT_OK) {
            Toast.makeText(getContext(), R.string.excuse_sent, Toast.LENGTH_SHORT).show();
            load();
        }
    }

    private void openCampusMap() {
        Intent i = new Intent(getContext(), MapActivity.class);
        i.putExtra(MapActivity.EXTRA_COURSE, course.id);
        FocusTracker.openingOwnScreen();
        startActivity(i);
    }

    // PopupMenu: campus map, language, sign out
    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenuInflater().inflate(R.menu.menu_student, menu.getMenu());
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_map) {
                openCampusMap();
            } else if (id == R.id.action_language) {
                String next = session.lang().equals("ar") ? "en" : "ar";
                session.setLang(next);
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(next));
            } else if (id == R.id.action_sign_out) {
                session.logout();
                Intent i = new Intent(getContext(), SignInActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
            }
            return true;
        });
        menu.show();
    }

    private void load() {
        String id = session.userId();
        Student s = repo.getStudent(id);
        if (s == null) return;

        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int greet = hour < 12 ? R.string.good_morning : (hour < 17 ? R.string.good_afternoon : R.string.good_evening);
        tvGreeting.setText(getString(greet, s.getFirstName()));
        tvDate.setText(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Calendar.getInstance().getTime()));

        CheckIn today = repo.todayCheckIn(id);
        course = repo.getCourse(today != null ? today.courseId : 1);
        room = repo.getRoom(course.room);
        tvClassName.setText(course.name);
        if (today != null && CodeCheckIn.isCheckedInNow(repo, session)) {
            boolean distracted = CheckIn.LOW.equals(today.status);
            tvClassStatus.setText(distracted ? R.string.status_low : R.string.checked_in);
            Ui.chip(tvClassStatus, distracted ? "red" : "green");
            tvClassStatus.setOnClickListener(null);
            tvClassInfo.setText(getString(R.string.class_info, course.room, course.startTime, course.endTime, today.seat));
        } else {
            // tap the chip to type the professor's code
            tvClassStatus.setText(R.string.enter_code_chip);
            Ui.chip(tvClassStatus, "amber");
            tvClassStatus.setOnClickListener(x -> ((StudentActivity) requireActivity()).startCheckIn());
            tvClassInfo.setText(getString(R.string.class_info_no_seat, course.room, course.startTime, course.endTime));
        }

        int score = today != null ? today.focusScore : repo.avgFocusScore(id);
        ringScore.setProgress(score / 100f);
        tvScore.setText(String.valueOf(score));
        tvFocusToday.setText(Ui.minutesText(repo.focusMinutesToday(id)));
        tvPickups.setText(String.valueOf(repo.pickupsToday(id) + session.pickups()));
        tvStreak.setText(getString(R.string.days_fmt, repo.streak(id)));

        int pct = repo.attendancePercent(id, course.id);
        tvAttendancePct.setText(pct + "%");
        pbAttendance.setProgress(pct);
        double missed = repo.hoursMissed(id, course.id);
        tvMissed.setText(getString(R.string.missed_fmt, Ui.hours(missed)));

        // extra feature: warning level from the saved absences
        int level = Repo.warningLevel(missed);
        tvWarnLevel.setText(Ui.warningLabel(requireContext(), level));
        Ui.chip(tvWarnLevel, Ui.warningTone(level));

        // status of the latest excuse
        Excuse e = repo.latestExcuse(id);
        if (e == null) {
            tvExcuseStatus.setVisibility(View.GONE);
        } else {
            tvExcuseStatus.setVisibility(View.VISIBLE);
            tvExcuseStatus.setText(getString(R.string.excuse_status_fmt, Ui.dayLabel(e.day),
                    Ui.excuseLabel(requireContext(), e.status)));
        }
        tvFindSub.setText(getString(R.string.walk_fmt, room.building, 3));
    }

    // implicit intent: open the room in any maps app (geo: URI)
    private void openInMaps() {
        Uri uri = Uri.parse("geo:" + room.lat + "," + room.lng + "?q=" + room.lat + "," + room.lng
                + "(" + Uri.encode(course.name + " " + room.name) + ")");
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(getContext(), R.string.no_app_found, Toast.LENGTH_SHORT).show();
        }
    }

    public static void checkAttendanceWarning(Context c) {
        checkAttendanceWarning(c, false);
    }

    // notification when the student reaches a warning level, or is one class away from the 1st one
    public static void checkAttendanceWarning(Context c, boolean fromBell) {
        Session s = new Session(c);
        Repo r = new Repo(c);
        Course course = r.getCourse(1);
        double missed = r.hoursMissed(s.userId(), course.id);
        boolean close = missed >= Repo.FIRST_WARNING_HOURS - Repo.HOURS_PER_CLASS;
        if (!close) {
            if (fromBell) Toast.makeText(c, R.string.no_warning, Toast.LENGTH_SHORT).show();
            return;
        }
        boolean already = s.lastWarnDay().equals(Repo.dayString(0));
        if (!fromBell && (already || !s.getSetting(Session.WARN_BEFORE, true))) return;
        Notify.createChannel(c);
        String level = Ui.warningLabel(c, Repo.warningLevel(missed));
        String text = c.getString(R.string.attendance_warning_text, Ui.hours(missed), course.name, level);
        Notify.show(c, 1, c.getString(R.string.attendance_warning_title), text);
        if (fromBell) Toast.makeText(c, text, Toast.LENGTH_LONG).show();
        s.setLastWarnDay(Repo.dayString(0));
    }
}
