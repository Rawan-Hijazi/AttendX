package com.attendx.app.student;

import android.Manifest;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Log;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import com.attendx.app.R;
import com.attendx.app.bluetooth.ClassClient;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.CheckInCode;
import com.attendx.app.data.Course;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Room;
import com.attendx.app.data.Session;
import com.attendx.app.ui.Ui;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.Locale;

/**
 * Check-in without hardware: the student types the professor's rotating code + their seat.
 * It only counts when
 *   1. the code is right for the current (or previous) 30-second window  -> a code texted home has expired
 *   2. the phone reaches the professor's phone over Bluetooth (~10 m)  -> you must really be in the room
 *   3. the seat exists in the room and nobody else is in it               -> the professor can see who sits where
 * 3 wrong codes lock check-in for 1 minute (stops guessing).
 * After a check-in, focus mode starts straight away.
 */
public class CodeCheckIn {

    public interface Done {
        void onCheckedIn();
    }

    private static final String TAG = "AttendX";
    private static final int MAX_TRIES = 3;
    private static final long LOCK_MS = 60 * 1000;
    public static final int REQ_BLUETOOTH = 70;

    private final FragmentActivity activity;
    private final Session session;
    private final Repo repo;
    private final SharedPreferences prefs;
    private final Done done;

    private AlertDialog dialog;
    private EditText etCode, etSeat;

    public CodeCheckIn(FragmentActivity activity, Done done) {
        this.activity = activity;
        this.done = done;
        session = new Session(activity);
        repo = new Repo(activity);
        prefs = activity.getSharedPreferences("attendx", Context.MODE_PRIVATE);
    }

    // ---------------- the dialog ----------------

    public void show() {
        if (isCheckedInNow(repo, session)) {
            Toast.makeText(activity, R.string.already_checked_in, Toast.LENGTH_SHORT).show();
            return;
        }
        int pad = Ui.dp(activity, 20);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);

        etCode = new EditText(activity);
        etCode.setHint(R.string.code_hint);
        etCode.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCode.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        box.addView(etCode);

        etSeat = new EditText(activity);
        etSeat.setHint(R.string.seat_hint);
        etSeat.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        etSeat.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        box.addView(etSeat);

        dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.code_title)
                .setMessage(R.string.code_message)
                .setView(box)
                .setPositiveButton(R.string.check_in, null) // set below, so a mistake does not close the dialog
                .setNegativeButton(R.string.cancel, null)
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> submit());
    }

    // ---------------- validation ----------------

    private void submit() {
        long lockedUntil = prefs.getLong("code_locked_until", 0);
        long now = System.currentTimeMillis();
        if (now < lockedUntil) {
            etCode.setError(activity.getString(R.string.code_locked_fmt, (int) ((lockedUntil - now) / 1000) + 1));
            return;
        }

        String code = etCode.getText().toString().trim();
        if (code.length() != 6) {
            etCode.setError(activity.getString(R.string.code_enter));
            etCode.requestFocus();
            return;
        }

        // which course is this code for?
        Course course = null;
        for (Course c : repo.allCourses()) {
            if (CheckInCode.matches(c.id, code)) course = c;
        }
        if (course == null) {
            wrongCode();
            return;
        }
        prefs.edit().putInt("code_fails", 0).apply();

        Room room = repo.getRoom(course.room);
        String seat = etSeat.getText().toString().trim().toUpperCase(Locale.ROOT);
        String seatError = checkSeat(seat, room, course);
        if (seatError != null) {
            etSeat.setError(seatError);
            etSeat.requestFocus();
            return;
        }

        sendOverBluetooth(course, seat);
    }

    private void wrongCode() {
        int fails = prefs.getInt("code_fails", 0) + 1;
        if (fails >= MAX_TRIES) {
            prefs.edit().putInt("code_fails", 0)
                    .putLong("code_locked_until", System.currentTimeMillis() + LOCK_MS).apply();
            etCode.setError(activity.getString(R.string.code_locked_fmt, (int) (LOCK_MS / 1000)));
        } else {
            prefs.edit().putInt("code_fails", fails).apply();
            etCode.setError(activity.getString(R.string.code_wrong_fmt, MAX_TRIES - fails));
        }
        Log.d(TAG, "Wrong check-in code, try " + fails);
    }

    // "B4" must exist in this room (rows A.., columns 1..) and be free
    private String checkSeat(String seat, Room room, Course course) {
        if (!seat.matches("[A-Z][0-9]{1,2}")) return activity.getString(R.string.seat_enter);
        int row = seat.charAt(0) - 'A';
        int col = Integer.parseInt(seat.substring(1)) - 1;
        if (row >= room.rows || col < 0 || col >= room.cols) {
            return activity.getString(R.string.seat_not_in_room_fmt, room.name,
                    Repo.seatName(room.rows - 1, room.cols - 1));
        }
        CheckIn who = repo.whoIsAt(course.id, seat);
        if (who != null && !who.studentId.equals(session.userId())) { // your own seat from before is fine
            return activity.getString(R.string.seat_taken_fmt, seat);
        }
        return null;
    }

    // ---------------- Bluetooth: are you in the room? ----------------

    private void sendOverBluetooth(Course course, String seat) {
        // Android 12+ asks the user for "Nearby devices" (Bluetooth)
        if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(activity,
                Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            etCode.setError(activity.getString(R.string.bt_permission));
            ActivityCompat.requestPermissions(activity, new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_BLUETOOTH);
            return;
        }
        ClassClient client = new ClassClient(activity);
        if (!client.isOn()) {
            etCode.setError(activity.getString(R.string.bt_off));
            return;
        }
        // the professor's phone was chosen before -> use it again
        String saved = prefs.getString("prof_phone", null);
        if (saved != null) {
            connect(client, saved, course, seat);
            return;
        }
        // first time: which paired phone is the professor's?
        List<BluetoothDevice> phones = client.pairedPhones();
        if (phones.isEmpty()) {
            etCode.setError(activity.getString(R.string.bt_no_paired));
            return;
        }
        String[] names = new String[phones.size()];
        for (int i = 0; i < names.length; i++) names[i] = ClassClient.nameOf(phones.get(i));
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.bt_pick_professor)
                .setItems(names, (d, which) -> {
                    String address = phones.get(which).getAddress();
                    prefs.edit().putString("prof_phone", address).apply();
                    connect(client, address, course, seat);
                })
                .show();
    }

    private void connect(ClassClient client, String address, Course course, String seat) {
        Toast.makeText(activity, R.string.bt_sending, Toast.LENGTH_SHORT).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false); // no double taps while waiting
        String code = etCode.getText().toString().trim();
        String line = "CHECKIN;" + session.userId() + ";" + seat + ";" + code;

        client.send(address, line, reply -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            if (reply == null) {
                // out of range, Bluetooth off on the professor's phone, or the wrong phone was picked
                prefs.edit().remove("prof_phone").apply(); // ask which phone again next time
                etCode.setError(activity.getString(R.string.bt_failed));
            } else if (reply.startsWith("OK")) {
                // "OK;name;lateMin;status;grace": save the same status the professor saved
                String[] p = reply.split(";");
                int lateMin = p.length > 3 ? Integer.parseInt(p[2]) : 0;
                boolean late = p.length > 3 && p[3].equals("late");
                if (p.length > 4) session.setFocusLimit(Integer.parseInt(p[4])); // the professor's grace period
                saveCheckIn(course, seat, lateMin, late);
            } else if (reply.equals("ERR;ALREADY")) {
                saveCheckIn(course, seat, 0, false);
            } else if (reply.equals("ERR;CODE")) {
                etCode.setError(activity.getString(R.string.bt_err_code));
            } else if (reply.equals("ERR;SEAT")) {
                etSeat.setError(activity.getString(R.string.seat_taken_fmt, seat));
            } else if (reply.equals("ERR;NOCLASS")) {
                etCode.setError(activity.getString(R.string.bt_err_noclass));
            } else if (reply.equals("ERR;STUDENT")) {
                etCode.setError(activity.getString(R.string.bt_err_student));
            } else {
                etCode.setError(activity.getString(R.string.bt_failed));
            }
        });
    }

    // save the check-in in SQLite and start focus mode
    private void saveCheckIn(Course course, String seat, int lateMin, boolean late) {
        repo.checkInAtSeat(course.id, seat, session.userId(), lateMin, late);
        // focus mode starts now
        session.resetFocus();
        session.setFocusEndedDay("");
        session.setFocusStart(System.currentTimeMillis());
        Log.d(TAG, "Checked in over Bluetooth to " + course.name + " at " + seat);
        Toast.makeText(activity, activity.getString(R.string.you_checked_in_fmt, course.name, seat), Toast.LENGTH_LONG).show();
        dialog.dismiss();
        if (done != null) done.onCheckedIn();
    }

    // checked in to a class that is still going on? (after the class ended you can check in to the next one)
    public static boolean isCheckedInNow(Repo repo, Session session) {
        boolean ended = Repo.dayString(0).equals(session.focusEndedDay());
        return repo.todayCheckIn(session.userId()) != null && !ended;
    }
}
