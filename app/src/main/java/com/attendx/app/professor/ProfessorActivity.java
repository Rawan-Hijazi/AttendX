package com.attendx.app.professor;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.attendx.app.R;
import com.attendx.app.bluetooth.ClassServer;
import com.attendx.app.data.Session;
import com.attendx.app.ui.Refreshable;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * Activity 4 · Professor: Start class and Seat map fragments behind a bottom navigation.
 * "Students" opens a second activity (AttendanceActivity) with an explicit intent.
 * Students check in with the rotating code shown on the Class tab. Their phone sends it here
 * over Bluetooth (ClassServer), so the seat map updates live and only phones in the room get through.
 */
public class ProfessorActivity extends AppCompatActivity {

    private static final int REQ_BLUETOOTH = 20;

    private BottomNavigationView nav;
    private Session session;
    private ClassServer bluetooth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_professor);
        session = new Session(this);

        nav = findViewById(R.id.bottomNav);
        nav.setOnItemSelectedListener(item -> {
            if (item.getItemId() == R.id.nav_students) {
                openAttendance();
                return false; // stay on the current tab
            }
            show(fragmentFor(item.getItemId()));
            return true;
        });
        if (savedInstanceState == null) nav.setSelectedItemId(R.id.nav_class);

        // Bluetooth: a student checked in or became Distracted -> toast + redraw the open tab
        bluetooth = new ClassServer(this, message -> {
            if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            refreshTab();
        });
        updateBluetooth();
    }

    // class running -> wait for students over Bluetooth; class ended -> stop
    public void updateBluetooth() {
        updateBluetooth(true);
    }

    // ask = may show the permission / "turn on Bluetooth" dialogs (not from onResume, or they would repeat)
    private void updateBluetooth(boolean ask) {
        if (!session.classRunning()) {
            bluetooth.stop(true); // class ended: tell the students' phones
            return;
        }
        if (!bluetooth.hasBluetooth() || bluetooth.isRunning()) return;
        // Android 12+ asks for "Nearby devices"
        if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            if (ask) ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_BLUETOOTH);
            return;
        }
        if (!bluetooth.isOn()) {
            if (!ask) return;
            Toast.makeText(this, R.string.bt_turn_on, Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)); // system "turn on Bluetooth?" dialog
            } catch (SecurityException ignored) {
            }
            return;
        }
        bluetooth.start();
        if (bluetooth.isRunning()) Toast.makeText(this, R.string.bt_server_on, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_BLUETOOTH && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            updateBluetooth(true);
        }
    }

    private void refreshTab() {
        Fragment current = getSupportFragmentManager().findFragmentById(R.id.container);
        if (current instanceof Refreshable) ((Refreshable) current).refresh();
    }

    private Fragment fragmentFor(int id) {
        if (id == R.id.nav_seats) return new SeatMapFragment();
        return new StartClassFragment();
    }

    private void show(Fragment f) {
        getSupportFragmentManager().beginTransaction().replace(R.id.container, f).commit();
    }

    // explicit intent + extra: open the attendance list of the chosen course
    public void openAttendance() {
        Intent i = new Intent(this, AttendanceActivity.class);
        i.putExtra(AttendanceActivity.EXTRA_COURSE, session.courseId());
        startActivity(i);
    }

    public void openTab(int itemId) {
        nav.setSelectedItemId(itemId);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshTab();      // e.g. after changes in AttendanceActivity
        updateBluetooth(false); // e.g. back from the "turn on Bluetooth" dialog
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        bluetooth.stop(false); // close the Bluetooth server with the activity
    }
}
