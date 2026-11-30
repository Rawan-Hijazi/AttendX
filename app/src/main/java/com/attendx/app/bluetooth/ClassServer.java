package com.attendx.app.bluetooth;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.attendx.app.R;
import com.attendx.app.data.CheckIn;
import com.attendx.app.data.CheckInCode;
import com.attendx.app.data.Course;
import com.attendx.app.data.Repo;
import com.attendx.app.data.Room;
import com.attendx.app.data.Session;
import com.attendx.app.data.Student;
import com.attendx.app.ui.Ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Professor's phone: while the class runs it waits for students over Bluetooth.
 * A student's phone connects, sends one line and gets one line back:
 *   student -> "CHECKIN;U24200139;B4;482913"
 *   prof    -> "OK;Rawan Hijazi;3;ontime;5" (name; minutes late; status; grace minutes)   or   "ERR;CODE" / "ERR;SEAT" / "ERR;NOCLASS" / "ERR;STUDENT" / "ERR;ALREADY"
 * Bluetooth only reaches about 10 m, so a phone that connects is in the room.
 * Checked-in students stay connected:
 *   student -> "AWAY;312;2;1" every time they come back to the app (seconds away; times away; 1 = Distracted)
 *   prof    -> "END" when the class ends (their focus stops)
 */
public class ClassServer {

    // both phones use the same UUID to find the AttendX service
    public static final UUID APP_UUID = UUID.fromString("6f1c2a4e-8b1d-4f3a-9a77-2b5e0c3d9a10");
    private static final String TAG = "AttendX";

    // the activity is told on the main thread (message = a toast to show, or null = just redraw)
    public interface Listener {
        void onStudentChanged(String message);
    }

    private final Context context;
    private final Repo repo;
    private final Session session;
    private final Listener listener;
    private final BluetoothAdapter adapter;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private BluetoothServerSocket server;
    private final List<BluetoothSocket> students = new ArrayList<>(); // still connected after check-in
    private volatile boolean running = false;

    public ClassServer(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.repo = new Repo(context);
        this.session = new Session(context);
        this.listener = listener;
        BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = bm == null ? null : bm.getAdapter();
    }

    public boolean hasBluetooth() {
        return adapter != null;
    }

    public boolean isOn() {
        return adapter != null && adapter.isEnabled();
    }

    public boolean isRunning() {
        return running;
    }

    // start listening (the caller checked the permission first)
    @SuppressLint("MissingPermission")
    public void start() {
        if (running || !isOn()) return;
        try {
            server = adapter.listenUsingInsecureRfcommWithServiceRecord("AttendX", APP_UUID);
        } catch (IOException | SecurityException e) {
            Log.d(TAG, "Bluetooth server could not start: " + e.getMessage());
            return;
        }
        running = true;
        new Thread(this::acceptLoop, "bt-accept").start(); // accept() blocks, so not on the main thread
        Log.d(TAG, "Bluetooth server waiting for students");
    }

    // classEnded = true: tell every connected student "END" first
    public void stop(boolean classEnded) {
        running = false;
        try {
            if (server != null) server.close(); // this also wakes up accept()
        } catch (IOException ignored) {
        }
        server = null;

        List<BluetoothSocket> list;
        synchronized (students) {
            list = new ArrayList<>(students);
            students.clear();
        }
        new Thread(() -> { // writing is network work: not on the main thread
            for (BluetoothSocket s : list) {
                try {
                    if (classEnded) {
                        s.getOutputStream().write("END\n".getBytes(StandardCharsets.UTF_8));
                        s.getOutputStream().flush();
                        Thread.sleep(200);
                    }
                    s.close();
                } catch (IOException | InterruptedException ignored) {
                }
            }
        }, "bt-end").start();
    }

    // ---------------- background threads ----------------

    private void acceptLoop() {
        while (running) {
            try {
                BluetoothSocket socket = server.accept();
                new Thread(() -> serve(socket), "bt-student").start(); // one thread per student
            } catch (IOException e) {
                break; // server closed
            }
        }
        running = false;
    }

    private void serve(BluetoothSocket socket) {
        boolean keep = false;
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            OutputStream out = socket.getOutputStream();
            String line = in.readLine();
            String reply = answer(line);
            String studentId = line != null && line.split(";").length > 1 ? line.split(";")[1] : null;
            out.write((reply + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            Log.d(TAG, "Bluetooth: " + line + " -> " + reply);
            keep = reply.startsWith("OK") || reply.equals("ERR;ALREADY");
            if (keep) {
                synchronized (students) {
                    students.add(socket); // keep it open: "END" goes here when the class ends
                }
                // live updates from this student until the class ends or the link breaks
                String update;
                while ((update = in.readLine()) != null) {
                    try {
                        liveUpdate(studentId, update);
                    } catch (NumberFormatException e) {
                        Log.d(TAG, "Bad update: " + update); // ignore a broken line, keep listening
                    }
                }
            } else {
                Thread.sleep(300); // let the student read the reply before we close
            }
        } catch (IOException | InterruptedException e) {
            Log.d(TAG, "Bluetooth student error: " + e.getMessage());
        } finally {
            if (!keep) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    // the same checks as the student's phone, but on the professor's database
    private String answer(String line) {
        if (line == null) return "ERR;BAD";
        String[] p = line.split(";");
        if (p.length != 4 || !p[0].equals("CHECKIN")) return "ERR;BAD";
        String studentId = p[1];
        String seat = p[2];
        String code = p[3];

        if (!session.classRunning()) return "ERR;NOCLASS";
        Course course = repo.getCourse(session.courseId());
        if (course == null || !CheckInCode.matches(course.id, code)) return "ERR;CODE";
        Student student = repo.getStudent(studentId);
        if (student == null) return "ERR;STUDENT";
        if (repo.isCheckedIn(course.id, studentId)) return "ERR;ALREADY";
        Room room = repo.getRoom(course.room);
        if (!seat.matches("[A-Z][0-9]{1,2}")) return "ERR;SEAT";
        int row = seat.charAt(0) - 'A';
        int col = Integer.parseInt(seat.substring(1)) - 1;
        if (room == null || row >= room.rows || col < 0 || col >= room.cols) return "ERR;SEAT";
        if (repo.whoIsAt(course.id, seat) != null) return "ERR;SEAT";

        int lateMin = session.minutesSinceClassStart();
        boolean late = lateMin > session.lateAfter(); // the professor's "Late after" slider
        String name = repo.checkInAtSeat(course.id, seat, studentId, lateMin, late);
        String message = context.getString(R.string.bt_checked_in_fmt, name, seat);
        handler.post(() -> listener.onStudentChanged(message)); // update the screen on the main thread
        // the professor's grace period goes back too, so both phones use the same rule
        return "OK;" + name + ";" + lateMin + ";" + (late ? "late" : "ontime") + ";" + session.focusLimit();
    }

    // "AWAY;312;2;1": the student came back to the app -> save it, the seat map turns red if Distracted
    private void liveUpdate(String studentId, String line) {
        String[] p = line.split(";");
        if (studentId == null || p.length != 4 || !p[0].equals("AWAY")) return;
        CheckIn k = repo.todayCheckIn(studentId);
        if (k == null) return;
        boolean distracted = p[3].equals("1");
        boolean wasDistracted = CheckIn.LOW.equals(k.status);
        int awaySec = Integer.parseInt(p[1]);
        repo.updateFocus(k.id, awaySec, Integer.parseInt(p[2]), distracted);
        // a toast only the moment they become Distracted; otherwise just redraw
        String message = distracted && !wasDistracted
                ? context.getString(R.string.bt_distracted_fmt, k.studentName, Ui.clock(awaySec)) : null;
        handler.post(() -> listener.onStudentChanged(message));
    }
}
