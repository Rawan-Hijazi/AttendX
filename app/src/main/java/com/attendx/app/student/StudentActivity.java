package com.attendx.app.student;

import android.os.Bundle;
import android.util.Log;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.attendx.app.R;
import com.attendx.app.data.Session;
import com.attendx.app.ui.Notify;
import com.attendx.app.ui.Refreshable;
import com.attendx.app.ui.Ui;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * Activity 2 · Student: one activity, three fragments (lecture: Fragments).
 * The bottom navigation swaps the fragment inside R.id.container.
 * Focus mode: after checking in with the professor's code, leaving the app is timed
 * (onStop / onStart, see FocusTracker). Away longer than the grace period = Distracted.
 */
public class StudentActivity extends AppCompatActivity {

    public static final String EXTRA_USER_ID = "user_id";
    public static final String EXTRA_OPEN_FOCUS = "open_focus";

    private BottomNavigationView nav;

    // the student screen that is open right now (null when the app is in the background)
    private static StudentActivity visible;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student);

        // data sent by SignInActivity with putExtra()
        String userId = getIntent().getStringExtra(EXTRA_USER_ID);
        Log.d("AttendX", "Student screen opened for " + userId);

        nav = findViewById(R.id.bottomNav);
        nav.setOnItemSelectedListener(item -> {
            show(fragmentFor(item.getItemId()));
            return true;
        });

        // first launch only; after rotation the FragmentManager restores the fragment itself
        if (savedInstanceState == null) {
            boolean focus = getIntent().getBooleanExtra(EXTRA_OPEN_FOCUS, false);
            nav.setSelectedItemId(focus ? R.id.nav_focus : R.id.nav_home);
        }

        HomeFragment.checkAttendanceWarning(this);
    }

    private Fragment fragmentFor(int id) {
        if (id == R.id.nav_focus) return new FocusFragment();
        if (id == R.id.nav_history) return new HistoryFragment();
        return new HomeFragment();
    }

    private void show(Fragment f) {
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.container, f)
                .commit();
    }

    // used by HomeFragment's buttons
    public void openTab(int itemId) {
        nav.setSelectedItemId(itemId);
    }

    // ---------------- check-in with the professor's code ----------------

    public void startCheckIn() {
        new CodeCheckIn(this, () -> {
            updateScreenOn();
            openTab(R.id.nav_focus); // checking in starts focus mode
        }).show();
    }

    // ---------------- focus mode: leaving the app ----------------

    // focus mode keeps the screen on for the whole class, on every tab
    public void updateScreenOn() {
        if (new Session(this).focusStart() > 0) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    // called by FocusTracker when the professor ends the class (over Bluetooth)
    public static void onClassEnded() {
        if (visible == null) return;
        Toast.makeText(visible, R.string.class_ended_text, Toast.LENGTH_LONG).show();
        visible.updateScreenOn();
        visible.openTab(R.id.nav_home);
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = this;
        updateScreenOn();
        FocusTracker.Result r = FocusTracker.onReturn(this);
        if (r != null) {
            if (r.justBecameDistracted) {
                // over the professor's grace period: the record is now Distracted
                Notify.createChannel(this);
                Notify.show(this, 2, getString(R.string.distracted_title), getString(R.string.distracted_text,
                        Ui.clock(r.totalAwaySec), Ui.clock(r.graceSec)));
                Toast.makeText(this, R.string.low_focus_toast, Toast.LENGTH_LONG).show();
            } else if (!r.distracted) {
                Toast.makeText(this, getString(R.string.back_grace_fmt, Ui.clock(r.awaySec),
                        Ui.clock(r.graceSec - r.totalAwaySec)), Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, getString(R.string.back_after, r.awaySec), Toast.LENGTH_SHORT).show();
            }
            refreshCurrent();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (visible == this) visible = null;
        if (!isChangingConfigurations()) FocusTracker.onLeave(this); // rotating is not leaving
    }

    private void refreshCurrent() {
        Fragment current = getSupportFragmentManager().findFragmentById(R.id.container);
        if (current instanceof Refreshable) ((Refreshable) current).refresh();
    }
}
