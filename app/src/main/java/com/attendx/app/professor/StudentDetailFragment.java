package com.attendx.app.professor;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.attendx.app.R;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.Course;
import com.attendx.app.data.Excuse;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Session;
import com.attendx.app.data.Student;
import com.attendx.app.ui.Ui;
import com.attendx.app.ui.WeeklySummary;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Screen 10 · One student's record (fragment): TableLayout of numbers, summary, warning level,
 * excuses to Accept / Reject, records to delete, and implicit intents
 * (call with the CALL_PHONE permission, SMS, email, add to contacts, share).
 */
public class StudentDetailFragment extends Fragment {

    private static final String ARG_ID = "student_id";
    private static final int REQ_CALL = 50;

    /** The activity is told when something changed, so the list can refresh too. */
    public interface Listener {
        void onRecordChanged();
    }

    private Repo repo;
    private Student student;
    private Course course;

    // factory method: a fragment gets its data through arguments
    public static StudentDetailFragment newInstance(String studentId) {
        StudentDetailFragment f = new StudentDetailFragment();
        Bundle args = new Bundle();
        args.putString(ARG_ID, studentId);
        f.setArguments(args);
        return f;
    }

    public String getStudentId() {
        return requireArguments().getString(ARG_ID);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_student_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        repo = new Repo(requireContext());
        student = repo.getStudent(getStudentId());
        if (student == null) return;
        course = repo.getCourse(new Session(requireContext()).courseId());

        // implicit intents
        v.findViewById(R.id.btnCall).setOnClickListener(x -> call());
        v.findViewById(R.id.btnSms).setOnClickListener(x -> {
            Intent sms = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + student.getPhone()));
            sms.putExtra("sms_body", getString(R.string.sms_body, student.getFirstName(), course.name));
            open(sms);
        });
        v.findViewById(R.id.btnEmail).setOnClickListener(x -> {
            Intent mail = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + student.getEmail()));
            mail.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.email_subject, course.name));
            open(mail);
        });
        v.findViewById(R.id.btnAddContact).setOnClickListener(x -> {
            Intent add = new Intent(ContactsContract.Intents.Insert.ACTION);
            add.setType(ContactsContract.RawContacts.CONTENT_TYPE);
            add.putExtra(ContactsContract.Intents.Insert.NAME, student.getName());
            add.putExtra(ContactsContract.Intents.Insert.PHONE, student.getPhone());
            add.putExtra(ContactsContract.Intents.Insert.EMAIL, student.getEmail());
            open(add);
        });
        v.findViewById(R.id.btnShareReport).setOnClickListener(x -> shareReport());

        load(v);
    }

    // fills every part of the screen (called again after a change)
    private void load(View v) {
        String id = student.getId();
        ((TextView) v.findViewById(R.id.tvDetailAvatar)).setText(Ui.initials(student.getName()));
        ((TextView) v.findViewById(R.id.tvDetailName)).setText(student.getName());
        ((TextView) v.findViewById(R.id.tvDetailId)).setText(getString(R.string.student_id_line, id, student.getMajor()));

        // numbers for the TableLayout
        int pct = repo.attendancePercent(id, course.id);
        double missed = repo.hoursMissed(id, course.id);
        int lates = repo.lateCount(id, course.id);
        int score = repo.avgFocusScore(id);
        double pickups = repo.avgPickups(id);
        ((TextView) v.findViewById(R.id.tvStatAttendance)).setText(pct + "%");
        ((TextView) v.findViewById(R.id.tvStatMissed)).setText(getString(R.string.missed_value_fmt, Ui.hours(missed)));
        ((TextView) v.findViewById(R.id.tvStatLate)).setText(String.valueOf(lates));
        ((TextView) v.findViewById(R.id.tvStatScore)).setText(String.valueOf(score));
        ((TextView) v.findViewById(R.id.tvStatPickups)).setText(String.format(Locale.US, "%.1f", pickups));

        // extra feature: warning level
        int level = Repo.warningLevel(missed);
        TextView warn = v.findViewById(R.id.tvDetailWarn);
        warn.setText(Ui.warningLabel(requireContext(), level));
        Ui.chip(warn, Ui.warningTone(level));

        String summary = WeeklySummary.build(student.getFirstName(), pct, missed, lates, score, pickups);
        ((TextView) v.findViewById(R.id.tvSummary)).setText(summary);

        showExcuses(v.findViewById(R.id.llExcuses), repo.excusesFor(id, course.id));
        showRecords(v.findViewById(R.id.llSessions), repo.recentRecords(id, course.id, 6));
    }

    private void reload() {
        if (getView() != null) load(getView());
        if (getActivity() instanceof Listener) ((Listener) getActivity()).onRecordChanged();
    }

    // ---------------- excuses: Accept / Reject ----------------

    private void showExcuses(LinearLayout box, List<Excuse> excuses) {
        box.removeAllViews();
        if (excuses.isEmpty()) {
            box.addView(emptyText(R.string.no_excuses_student));
            return;
        }
        LayoutInflater inflater = getLayoutInflater();
        for (Excuse e : excuses) {
            View row = inflater.inflate(R.layout.item_excuse_review, box, false);
            ((TextView) row.findViewById(R.id.tvRevReason)).setText(e.reason);
            ((TextView) row.findViewById(R.id.tvRevSub)).setText(getString(R.string.excuse_for_fmt, Ui.dayLabel(e.day)));
            TextView status = row.findViewById(R.id.tvRevStatus);
            status.setText(Ui.excuseLabel(requireContext(), e.status));
            Ui.chip(status, Ui.excuseTone(e.status));
            row.findViewById(R.id.rowExcuseOpen).setOnClickListener(x -> showExcuse(e));

            boolean pending = Excuse.PENDING.equals(e.status);
            row.findViewById(R.id.llRevButtons).setVisibility(pending ? View.VISIBLE : View.GONE);
            row.findViewById(R.id.btnAccept).setOnClickListener(x -> {
                repo.setExcuseStatus(e, Excuse.ACCEPTED); // the absence becomes "excused"
                Toast.makeText(getContext(), R.string.excuse_accepted_toast, Toast.LENGTH_SHORT).show();
                reload();
            });
            row.findViewById(R.id.btnReject).setOnClickListener(x -> {
                repo.setExcuseStatus(e, Excuse.REJECTED);
                Toast.makeText(getContext(), R.string.excuse_rejected_toast, Toast.LENGTH_SHORT).show();
                reload();
            });
            box.addView(row);
        }
    }

    // AlertDialog with the photo; the voice note plays with MediaPlayer
    private void showExcuse(Excuse e) {
        View d = getLayoutInflater().inflate(R.layout.dialog_excuse, null);
        ((TextView) d.findViewById(R.id.tvDlgReason)).setText(e.reason + " · " + e.courseName);
        ((TextView) d.findViewById(R.id.tvDlgNote)).setText(e.note);
        ImageView photo = d.findViewById(R.id.ivDlgPhoto);
        Bitmap b = e.photoPath != null ? BitmapFactory.decodeFile(e.photoPath) : null;
        if (b != null) photo.setImageBitmap(b);
        else photo.setVisibility(View.GONE);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.absence_excuse)
                .setView(d)
                .setPositiveButton(R.string.close, null);
        if (e.audioPath != null) builder.setNeutralButton(R.string.play_voice, (dialog, which) -> playVoice(e.audioPath));
        builder.show();
    }

    private void playVoice(String path) {
        MediaPlayer player = new MediaPlayer();
        try {
            player.setDataSource(path);
            player.prepare();
            player.start();
            player.setOnCompletionListener(MediaPlayer::release);
        } catch (IOException ex) {
            Log.d("AttendX", "Could not play voice note");
            player.release();
        }
    }

    // ---------------- records: delete a wrong one ----------------

    private void showRecords(LinearLayout box, List<CheckIn> records) {
        box.removeAllViews();
        if (records.isEmpty()) {
            box.addView(emptyText(R.string.no_sessions));
            return;
        }
        LayoutInflater inflater = getLayoutInflater();
        for (int i = 0; i < records.size(); i++) {
            CheckIn k = records.get(i);
            if (i > 0) {
                View line = new View(requireContext());
                line.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.border_card));
                box.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(requireContext(), 1)));
            }
            View row = inflater.inflate(R.layout.item_session, box, false);
            ((TextView) row.findViewById(R.id.tvSessDay)).setText(Ui.dayLabel(k.day));
            String sub = k.isPresent() ? getString(R.string.session_sub_fmt, k.focusScore, k.pickups)
                    : getString(R.string.no_focus_absent);
            ((TextView) row.findViewById(R.id.tvSessSub)).setText(sub);
            TextView chip = row.findViewById(R.id.tvSessChip);
            chip.setText(Ui.statusLabel(requireContext(), k));
            Ui.chip(chip, Ui.toneFor(k.status));
            row.findViewById(R.id.btnSessDelete).setOnClickListener(x -> confirmDelete(k));
            box.addView(row);
        }
    }

    private void confirmDelete(CheckIn k) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.delete_record)
                .setMessage(getString(R.string.delete_record_msg, Ui.dayLabel(k.day)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    repo.deleteCheckIn(k.id);
                    Toast.makeText(getContext(), R.string.record_deleted, Toast.LENGTH_SHORT).show();
                    reload();
                })
                .show();
    }

    private TextView emptyText(int text) {
        TextView none = new TextView(requireContext());
        none.setText(text);
        none.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted));
        int p = Ui.dp(requireContext(), 16);
        none.setPadding(p, p, p, p);
        return none;
    }

    // ---------------- implicit intents ----------------

    // ACTION_CALL needs the CALL_PHONE runtime permission; without it we open the dialer
    private void call() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CALL_PHONE)
                == PackageManager.PERMISSION_GRANTED) {
            open(new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + student.getPhone())));
        } else {
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, REQ_CALL);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_CALL) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            open(new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + student.getPhone())));
        } else {
            // no permission: the dialer only shows the number, the user presses call
            Toast.makeText(getContext(), R.string.call_dialer_instead, Toast.LENGTH_SHORT).show();
            open(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + student.getPhone())));
        }
    }

    private void shareReport() {
        String id = student.getId();
        int pct = repo.attendancePercent(id, course.id);
        double missed = repo.hoursMissed(id, course.id);
        int score = repo.avgFocusScore(id);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.report_subject, student.getName()));
        send.putExtra(Intent.EXTRA_TEXT, student.getName() + " (" + id + ")\n"
                + getString(R.string.stat_attendance) + ": " + pct + "%\n"
                + getString(R.string.stat_missed) + ": " + Ui.hours(missed) + " h\n"
                + getString(R.string.stat_score) + ": " + score + "\n"
                + Ui.warningLabel(requireContext(), Repo.warningLevel(missed)));
        startActivity(Intent.createChooser(send, getString(R.string.share)));
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(getContext(), R.string.no_app_found, Toast.LENGTH_SHORT).show();
        }
    }
}
