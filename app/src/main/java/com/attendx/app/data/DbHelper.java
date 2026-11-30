package com.attendx.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.Random;

/**
 * Local SQLite database (lecture: Local Databases and SQL).
 * It also fills in demo data so the app works without any hardware.
 */
public class DbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "attendx.db";
    private static final int DB_VERSION = 5; // 5 = real team contacts, no chair tables

    public DbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        // users: students and professors
        db.execSQL("CREATE TABLE users (id TEXT PRIMARY KEY, name TEXT, role TEXT, major TEXT, "
                + "password TEXT, phone TEXT, email TEXT)");
        // rooms: seat grid size + map position
        db.execSQL("CREATE TABLE rooms (name TEXT PRIMARY KEY, building TEXT, rows INTEGER, cols INTEGER, "
                + "lat REAL, lng REAL)");
        db.execSQL("CREATE TABLE courses (id INTEGER PRIMARY KEY, name TEXT, section TEXT, room TEXT, "
                + "start_time TEXT, end_time TEXT, professor_id TEXT)");
        // one row = one student in one class on one day
        db.execSQL("CREATE TABLE checkins (id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT, "
                + "course_id INTEGER, day TEXT, seat TEXT, time_in TEXT, status TEXT, late_min INTEGER, "
                + "focus_score INTEGER, pickups INTEGER, away_sec INTEGER)");
        // focus minutes per student per day (used by Stats)
        db.execSQL("CREATE TABLE focus_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT, "
                + "day TEXT, focused_min INTEGER, away_sec INTEGER, pickups INTEGER)");
        // status: pending -> accepted / rejected by the professor
        db.execSQL("CREATE TABLE excuses (id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT, "
                + "course_id INTEGER, checkin_id INTEGER, day TEXT, reason TEXT, note TEXT, photo_path TEXT, "
                + "audio_path TEXT, status TEXT)");
        seed(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 5) {
            // older demo data: rebuild the tables ("devices" was the chair version's table)
            for (String t : new String[]{"users", "rooms", "courses", "checkins", "focus_sessions", "excuses", "devices"}) {
                db.execSQL("DROP TABLE IF EXISTS " + t);
            }
            onCreate(db);
            return;
        }
    }

    // ---------------- demo data ----------------

    // 5 x 5 seat map of today's class (row by row, A1 .. E5)
    private static final String[] SEAT_NAMES = {
            "Hanan Khan", "Iman Musharaf", "Ahmed Tariq", "Noor Hassan", null,
            "Sara Mansour", "Yousef Adel", "Huda Rashid", "Rawan Hijazi", "Reem Badr",
            null, "Fatima Karim", "Zainab Ali", "Dana Mahmoud", "Khaled Taher",
            "Aisha Jaber", null, "Maha Nabil", "Salma Bakr", null,
            null, "Hamad Jassim", null, "Rashed Qasim", null};
    private static final String[] SEAT_STATUS = {
            "ontime", "ontime", "late", "ontime", null,
            "ontime", "ontime", "ontime", "ontime", "low",
            null, "ontime", "late", "ontime", "ontime",
            "ontime", null, "ontime", "low", null,
            null, "late", null, "ontime", null};
    private static final String[] ABSENT_NAMES = {
            "Ali Tamer", "Nour Hamdan", "Layla Faris", "Ibrahim Saleh", "Hessa Rami", "Majid Omar", "Shamma Ali"};
    // target focus scores for the leaderboard
    private static final String[] TOP = {"Hanan Khan", "Iman Musharaf", "Sara Mansour", "Yousef Adel", "Huda Rashid",
            "Rawan Hijazi", "Noor Hassan", "Ali Tamer"};
    private static final int[] TOP_SCORE = {96, 91, 88, 86, 85, 84, 80, 78};

    // the three of us: real university IDs and contacts (everyone else is made-up demo data)
    private static final String[][] TEAM = {
            {"Rawan Hijazi", "U24200139", "+971554866412", "u24200139@sharjah.ac.ae"},
            {"Hanan Khan", "U23107512", "+971507206683", "u23107512@sharjah.ac.ae"},
            {"Iman Musharaf", "U22200651", "+971527330062", "u22200651@sharjah.ac.ae"}};

    public static final String DEMO_STUDENT = "U24200139";
    public static final String DEMO_PROFESSOR = "P1001";

    private void seed(SQLiteDatabase db) {
        Random rnd = new Random(7);

        // rooms (University of Sharjah, approximate positions)
        addRoom(db, "M10-201", "M10", 5, 5, 25.28705, 55.48390);
        addRoom(db, "M5-110", "M5", 4, 6, 25.28780, 55.48210);
        addRoom(db, "W1-105", "W1", 4, 5, 25.28560, 55.48120);
        addRoom(db, "M9-012", "M9", 6, 6, 25.28650, 55.48520);

        // professors
        addUser(db, DEMO_PROFESSOR, "Dr. Imad", "professor", "Computer Science", "+971500000101", "imad@attendx.app");
        addUser(db, "P2002", "Dr. Amal Hadi", "professor", "Computer Science", "+971500000102", "a.hadi@attendx.app");

        // courses
        addCourse(db, 1, "Mobile App & Design", "2", "M10-201", "12:30", "13:45", DEMO_PROFESSOR);
        addCourse(db, 2, "Intro to Programming", "5", "M5-110", "15:30", "16:45", DEMO_PROFESSOR);
        addCourse(db, 3, "Networking Fundamentals", "1", "W1-105", "09:00", "10:15", "P2002");
        addCourse(db, 4, "Intro to AI", "3", "M9-012", "11:00", "12:15", "P2002");

        // the students of Mobile App & Design (+ their earlier classes)
        int next = 100001;
        for (String name : SEAT_NAMES) {
            if (name == null) continue;
            String[] team = teamMember(name);
            String id = team != null ? team[1] : String.valueOf(next++);
            String phone = team != null ? team[2] : "+97150" + (1000000 + rnd.nextInt(8999999));
            String email = team != null ? team[3] : name.toLowerCase().replace(" ", ".") + "@attendx.app";
            addUser(db, id, name, "student", "IT Multimedia", phone, email);
            addPastClasses(db, id, rnd, name);
        }
        for (String name : ABSENT_NAMES) {
            String id = String.valueOf(next++);
            addUser(db, id, name, "student", "IT Multimedia", "+97150" + (1000000 + rnd.nextInt(8999999)),
                    name.toLowerCase().replace(" ", ".") + "@attendx.app");
            addPastClasses(db, id, rnd, name);
        }
        addTodaysClass(db);

        // Rawan's other courses (shows in her check-in history)
        addCheckIn(db, DEMO_STUDENT, 3, Repo.dayString(1), "A2", "09:04", "ontime", 0, 90, 1, 30);
        addCheckIn(db, DEMO_STUDENT, 4, Repo.dayString(4), "C5", "11:09", "late", 9, 79, 2, 60);

        // Rawan's focus minutes for the last 7 days (oldest first) -> Stats screen
        int[] mins = {30, 0, 75, 48, 90, 66, 72};
        int[] picks = {2, 0, 2, 5, 1, 2, 3};
        int[] away = {60, 0, 0, 180, 0, 60, 42};
        for (int d = 0; d < 7; d++) {
            addFocus(db, DEMO_STUDENT, Repo.dayString(6 - d), mins[d], away[d], picks[d]);
        }
    }

    // every time the database opens: a new day gets its own class (nothing saved is changed)
    @Override
    public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        if (!db.isReadOnly()) addTodaysClass(db);
    }

    // today's Mobile App & Design class: some students already seated, the others not checked in yet
    private void addTodaysClass(SQLiteDatabase db) {
        String today = Repo.dayString(0);
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM checkins WHERE course_id = 1 AND day = ?", new String[]{today});
        boolean done = c.moveToFirst() && c.getInt(0) > 0;
        c.close();
        if (done) return;

        Random rnd = new Random(today.hashCode());
        for (int i = 0; i < SEAT_NAMES.length; i++) {
            String id = idOf(db, SEAT_NAMES[i]);
            if (id == null) continue;
            if (id.equals(DEMO_STUDENT)) {
                // the demo student has not checked in yet: the live check-in on chair B4 does it
                addCheckIn(db, id, 1, today, null, null, "absent", 0, 0, 0, 0);
                continue;
            }
            String seat = Repo.seatName(i / 5, i % 5);
            String status = SEAT_STATUS[i];
            int late = status.equals("late") ? 8 + rnd.nextInt(8) : 0;
            String time = late > 0 ? "12:" + (30 + late) : "12:" + (20 + rnd.nextInt(10));
            int score = targetScore(SEAT_NAMES[i], rnd);
            if (status.equals("low")) score = 52 + rnd.nextInt(8);
            int pickups = status.equals("low") ? 5 + rnd.nextInt(3) : rnd.nextInt(3);
            addCheckIn(db, id, 1, today, seat, time, status, late, score, pickups, status.equals("low") ? 380 : rnd.nextInt(90));
        }
        // students who did not come (yet)
        for (String name : ABSENT_NAMES) {
            String id = idOf(db, name);
            if (id != null) addCheckIn(db, id, 1, today, null, null, "absent", 0, 0, 0, 0);
        }
    }

    // Start class: today's records of this course start fresh (nobody checked in with a phone yet)
    public void resetTodaysClass(SQLiteDatabase db, long courseId) {
        String today = Repo.dayString(0);
        String[] args = {String.valueOf(courseId), today};
        db.execSQL("DELETE FROM excuses WHERE checkin_id IN (SELECT id FROM checkins WHERE course_id = ? AND day = ?)", args);
        db.delete("checkins", "course_id = ? AND day = ?", args);
        if (courseId == 1) addTodaysClass(db); // the demo class: the same seated students again
    }

    private String idOf(SQLiteDatabase db, String name) {
        if (name == null) return null;
        Cursor c = db.rawQuery("SELECT id FROM users WHERE name = ? AND role = 'student'", new String[]{name});
        String id = c.moveToFirst() ? c.getString(0) : null;
        c.close();
        return id;
    }

    // earlier meetings of Mobile App & Design + focus minutes for the leaderboard
    private void addPastClasses(SQLiteDatabase db, String id, Random rnd, String name) {
        int target = targetScore(name, rnd);
        int[] gaps = {2, 5, 7, 9, 12, 14, 16, 19, 21, 23, 26, 28, 30, 33, 35, 37, 40, 42, 44, 47, 49, 51, 54, 56};
        for (int g : gaps) {
            boolean rawan = id.equals(DEMO_STUDENT);
            boolean absent;
            if (rawan) absent = g == 7 || g == 14 || g == 21 || g == 28; // 4 x 1.5 h = 6 h -> 1st warning
            else if (name.equals("Majid Omar")) absent = g % 3 == 0 && g <= 42; // 2nd warning
            else if (name.equals("Hessa Rami")) absent = g % 2 == 0 && g <= 40; // withdrawal risk
            else absent = rnd.nextInt(20) == 0;
            if (absent) {
                addCheckIn(db, id, 1, Repo.dayString(g), null, null, "absent", 0, 0, 0, 0);
            } else {
                boolean late = rawan ? g == 5 : rnd.nextInt(12) == 0;
                int score = Math.max(40, Math.min(100, target - 4 + rnd.nextInt(9)));
                if (rawan && g == 5) score = 71;
                addCheckIn(db, id, 1, Repo.dayString(g), rawan ? "B4" : null, late ? "12:39" : "12:2" + rnd.nextInt(10),
                        late ? "late" : "ontime", late ? 9 : 0, score, rawan && g == 5 ? 4 : rnd.nextInt(4), rnd.nextInt(120));
            }
        }
        if (!id.equals(DEMO_STUDENT)) {
            for (int d = 0; d < 7; d++) {
                int m = rnd.nextInt(5) == 0 ? 0 : 35 + rnd.nextInt(80);
                addFocus(db, id, Repo.dayString(d), m, rnd.nextInt(120), rnd.nextInt(4));
            }
        }
    }

    private static String[] teamMember(String name) {
        for (String[] t : TEAM) {
            if (t[0].equals(name)) return t;
        }
        return null;
    }

    private int targetScore(String name, Random rnd) {
        for (int i = 0; i < TOP.length; i++) {
            if (TOP[i].equals(name)) return TOP_SCORE[i];
        }
        return 62 + rnd.nextInt(15);
    }


    private void addRoom(SQLiteDatabase db, String name, String building, int rows, int cols, double lat, double lng) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("building", building);
        v.put("rows", rows);
        v.put("cols", cols);
        v.put("lat", lat);
        v.put("lng", lng);
        db.insert("rooms", null, v);
    }

    private void addUser(SQLiteDatabase db, String id, String name, String role, String major, String phone, String email) {
        ContentValues v = new ContentValues();
        v.put("id", id);
        v.put("name", name);
        v.put("role", role);
        v.put("major", major);
        v.put("password", "password");
        v.put("phone", phone);
        v.put("email", email);
        db.insert("users", null, v);
    }

    private void addCourse(SQLiteDatabase db, long id, String name, String section, String room, String start, String end, String prof) {
        ContentValues v = new ContentValues();
        v.put("id", id);
        v.put("name", name);
        v.put("section", section);
        v.put("room", room);
        v.put("start_time", start);
        v.put("end_time", end);
        v.put("professor_id", prof);
        db.insert("courses", null, v);
    }

    private void addCheckIn(SQLiteDatabase db, String studentId, long courseId, String day, String seat, String time,
                            String status, int lateMin, int score, int pickups, int awaySec) {
        ContentValues v = new ContentValues();
        v.put("student_id", studentId);
        v.put("course_id", courseId);
        v.put("day", day);
        v.put("seat", seat);
        v.put("time_in", time);
        v.put("status", status);
        v.put("late_min", lateMin);
        v.put("focus_score", score);
        v.put("pickups", pickups);
        v.put("away_sec", awaySec);
        db.insert("checkins", null, v);
    }

    private void addFocus(SQLiteDatabase db, String studentId, String day, int minutes, int awaySec, int pickups) {
        ContentValues v = new ContentValues();
        v.put("student_id", studentId);
        v.put("day", day);
        v.put("focused_min", minutes);
        v.put("away_sec", awaySec);
        v.put("pickups", pickups);
        db.insert("focus_sessions", null, v);
    }

}
