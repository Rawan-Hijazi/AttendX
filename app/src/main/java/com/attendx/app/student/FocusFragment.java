package com.attendx.app.student;

import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.attendx.app.R;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Session;
import com.attendx.app.ui.Notify;
import com.attendx.app.ui.Refreshable;
import com.attendx.app.ui.RingView;
import com.attendx.app.ui.Ui;
import com.google.android.material.button.MaterialButton;

import java.util.Locale;

/**
 * Screen 4 · Focus mode. It starts when the student checks in with the professor's code.
 * - Lifecycle (StudentActivity + FocusTracker): leaving the app is timed; the professor's grace period
 *   is the total time away allowed in one class, after that the record is Distracted.
 * - SensorManager: the accelerometer notices when the phone is picked up.
 * - onSaveInstanceState keeps the counters when the phone rotates (layout-land version).
 * - MediaPlayer: focus sounds. NotificationManager: Do Not Disturb.
 */
public class FocusFragment extends Fragment implements SensorEventListener, Refreshable {

    private static final String TAG = "AttendX";
    private static final int CLASS_MIN = FocusTracker.CLASS_MIN;

    private Session session;
    private Repo repo;
    private CheckIn checkIn;

    private RingView ring;
    private TextView tvTimer, tvTimerSub, tvSeatChip, tvDndChip, tvAway, tvPickups, tvAwayHint, tvNotCheckedIn,
            tvGraceChip;
    private ProgressBar pbAway;
    private ImageButton btnSound;
    private MaterialButton btnBreak, btnEnd;

    private int awaySec;
    private int pickups;

    // updates the timer and the grace chip every second
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateTimer();
            updateGraceChip();
            handler.postDelayed(this, 1000);
        }
    };

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private float lastMagnitude = SensorManager.GRAVITY_EARTH;
    private long lastPickupAt;

    private MediaPlayer player;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_focus, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        session = new Session(requireContext());
        repo = new Repo(requireContext());

        ring = v.findViewById(R.id.ringTimer);
        tvTimer = v.findViewById(R.id.tvTimer);
        tvTimerSub = v.findViewById(R.id.tvTimerSub);
        tvSeatChip = v.findViewById(R.id.tvSeatChip);
        tvDndChip = v.findViewById(R.id.tvDndChip);
        tvAway = v.findViewById(R.id.tvAway);
        pbAway = v.findViewById(R.id.pbAway);
        tvPickups = v.findViewById(R.id.tvPickups);
        tvAwayHint = v.findViewById(R.id.tvAwayHint);
        tvNotCheckedIn = v.findViewById(R.id.tvNotCheckedIn);
        // not checked in yet: tap the hint to enter the professor's code
        tvNotCheckedIn.setOnClickListener(x -> ((StudentActivity) requireActivity()).startCheckIn());
        tvGraceChip = v.findViewById(R.id.tvChairChip); // the same chip now shows the grace time left
        btnSound = v.findViewById(R.id.btnSound);
        btnBreak = v.findViewById(R.id.btnBreak);
        btnEnd = v.findViewById(R.id.btnEnd);
        ring.setStrokeDp(14);

        checkIn = repo.todayCheckIn(session.userId());
        if (session.focusStart() > 0 && session.focusStart() < Repo.startOfToday()) {
            session.resetFocus(); // yesterday's session: start fresh
        }

        // after rotation: counters come from the Bundle, otherwise from SharedPreferences
        if (savedInstanceState != null) {
            awaySec = savedInstanceState.getInt("away_sec");
            pickups = savedInstanceState.getInt("pickups");
        } else {
            awaySec = session.awaySec();
            pickups = session.pickups();
        }

        // checked in (with the code) but focus not started yet: start the timer + Do Not Disturb
        // (not again after the class ended today)
        boolean endedToday = Repo.dayString(0).equals(session.focusEndedDay());
        if (checkIn != null && session.focusStart() == 0 && !endedToday) {
            session.setFocusStart(System.currentTimeMillis());
            ((StudentActivity) requireActivity()).updateScreenOn();
        }
        if (session.focusStart() > 0 && session.getSetting(Session.DND_IN_CLASS, true)) Notify.setDnd(requireContext(), true);

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        // null when the phone has no accelerometer -> we only use the lifecycle timer
        accelerometer = sensorManager != null ? sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) : null;

        v.findViewById(R.id.btnDnd).setOnClickListener(x -> {
            if (!Notify.hasDndAccess(requireContext())) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
            } else {
                Notify.setDnd(requireContext(), true);
                Toast.makeText(getContext(), R.string.dnd_on, Toast.LENGTH_SHORT).show();
            }
        });
        btnSound.setOnClickListener(x -> toggleSound());
        btnBreak.setOnClickListener(x -> toggleBreak());
        btnEnd.setOnClickListener(x -> endSession());

        tvAwayHint.setText(getString(R.string.away_hint, session.focusLimit()));
        tvTimerSub.setText(getString(R.string.of_class, CLASS_MIN));
        updateUi();
        updateTimer();
    }

    // ---------------- lifecycle ----------------

    @Override
    public void onResume() {
        super.onResume();
        // StudentActivity.onStart may have just added the time away: read the saved counters again
        awaySec = session.awaySec();
        pickups = session.pickups();
        checkIn = repo.todayCheckIn(session.userId());
        updateUi();
        handler.post(tick);
        updateSensor();
        updateDndChip();
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        if (sensorManager != null) sensorManager.unregisterListener(this);
        saveProgress();
    }

    private void updateSensor() {
        if (sensorManager == null) return;
        sensorManager.unregisterListener(this);
        boolean useSensor = accelerometer != null && checkIn != null
                && session.getSetting(Session.PICKUP_DETECTION, true);
        if (useSensor) sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL);
    }

    @Override
    public void refresh() {
        if (!isAdded() || getView() == null) return;
        awaySec = session.awaySec();
        pickups = session.pickups();
        checkIn = repo.todayCheckIn(session.userId());
        updateUi();
        updateSensor();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("away_sec", awaySec);
        outState.putInt("pickups", pickups);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (player != null) {
            player.release();
            player = null;
        }
    }

    // ---------------- sensor ----------------

    @Override
    public void onSensorChanged(SensorEvent e) {
        float x = e.values[0], y = e.values[1], z = e.values[2];
        float magnitude = (float) Math.sqrt(x * x + y * y + z * z);
        long now = System.currentTimeMillis();
        // a sudden change in movement = the phone was picked up
        if (Math.abs(magnitude - lastMagnitude) > 3.5f && now - lastPickupAt > 4000 && !session.onBreak()) {
            lastPickupAt = now;
            pickups++;
            Log.d(TAG, "Pick-up detected, total " + pickups);
            Toast.makeText(getContext(), R.string.pickup_detected, Toast.LENGTH_SHORT).show();
            saveProgress();
            updateUi();
        }
        lastMagnitude = magnitude;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // not needed
    }

    // ---------------- actions ----------------

    private void toggleSound() {
        if (player == null) {
            player = MediaPlayer.create(requireContext(), R.raw.rain);
            player.setLooping(true);
            player.setVolume(0.6f, 0.6f);
        }
        if (player.isPlaying()) {
            player.pause();
            btnSound.setImageResource(R.drawable.ic_play);
        } else {
            player.start();
            btnSound.setImageResource(R.drawable.ic_pause);
        }
    }

    private void toggleBreak() {
        if (session.onBreak()) {
            session.setBreakUntil(0);
        } else {
            session.setBreakUntil(System.currentTimeMillis() + 5 * 60 * 1000);
            Toast.makeText(getContext(), R.string.break_started, Toast.LENGTH_SHORT).show();
        }
        updateUi();
    }

    private void endSession() {
        if (checkIn == null) return;
        saveProgress();                          // counters -> SharedPreferences
        FocusTracker.endFocus(requireContext()); // save + stop (same as when the professor ends the class)
        if (player != null && player.isPlaying()) player.pause();
        Toast.makeText(getContext(), R.string.session_saved, Toast.LENGTH_SHORT).show();
        ((StudentActivity) requireActivity()).updateScreenOn();
        ((StudentActivity) requireActivity()).openTab(R.id.nav_home);
    }

    // ---------------- UI ----------------

    private void saveProgress() {
        session.saveFocus(awaySec, pickups);
        if (checkIn != null) {
            boolean distracted = awaySec > session.focusLimit() * 60;
            repo.updateFocus(checkIn.id, awaySec, pickups, distracted);
            FocusTracker.report(awaySec, pickups, distracted); // the professor's seat map follows
        }
    }

    private void updateTimer() {
        if (checkIn == null || session.focusStart() == 0) {
            tvTimer.setText("0:00");
            ring.setProgress(0);
            return;
        }
        int classSec = CLASS_MIN * 60;
        int elapsed = (int) Math.min((System.currentTimeMillis() - session.focusStart()) / 1000, classSec);
        tvTimer.setText(String.format(Locale.US, "%d:%02d", elapsed / 60, elapsed % 60));
        ring.setProgress(elapsed / (float) classSec);
    }

    // "Grace left 3:40" (green), under 1 minute (amber), used up = Distracted (red)
    private void updateGraceChip() {
        if (tvGraceChip == null || !isAdded()) return;
        if (checkIn == null) {
            tvGraceChip.setText(R.string.tap_to_check_in);
            Ui.chip(tvGraceChip, "cyan");
            return;
        }
        if (session.onBreak()) {
            tvGraceChip.setText(R.string.grace_on_break);
            Ui.chip(tvGraceChip, "neutral");
            return;
        }
        int left = Math.max(0, session.focusLimit() * 60 - awaySec);
        if (left == 0) {
            tvGraceChip.setText(R.string.grace_used_up);
            Ui.chip(tvGraceChip, "red");
        } else {
            tvGraceChip.setText(getString(R.string.grace_left_fmt, Ui.clock(left)));
            Ui.chip(tvGraceChip, left < 60 ? "amber" : "green");
        }
    }

    private void updateUi() {
        boolean in = checkIn != null;
        tvNotCheckedIn.setVisibility(in ? View.GONE : View.VISIBLE);
        btnBreak.setEnabled(in);
        btnEnd.setEnabled(in);
        if (in) {
            tvSeatChip.setText(getString(R.string.seat_chip, checkIn.seat));
            Ui.chip(tvSeatChip, CheckIn.LOW.equals(checkIn.status) ? "red" : "green");
        } else {
            tvSeatChip.setText(R.string.not_checked_in);
            Ui.chip(tvSeatChip, "amber");
        }
        int limitSec = session.focusLimit() * 60;
        tvAway.setText(getString(R.string.away_fmt, Ui.clock(awaySec), Ui.clock(limitSec)));
        pbAway.setProgress(Math.min(100, awaySec * 100 / Math.max(1, limitSec)));
        tvPickups.setText(getString(R.string.pickups_fmt, pickups));
        btnBreak.setText(session.onBreak() ? R.string.end_break : R.string.take_break);
        tvGraceChip.setOnClickListener(in ? null : x -> ((StudentActivity) requireActivity()).startCheckIn());
        updateDndChip();
        updateGraceChip();
    }

    private void updateDndChip() {
        boolean on = checkIn != null && Notify.hasDndAccess(requireContext())
                && session.getSetting(Session.DND_IN_CLASS, true);
        tvDndChip.setText(on ? R.string.dnd_on : R.string.dnd_off);
        Ui.chip(tvDndChip, on ? "cyan" : "neutral");
    }
}
