package com.attendx.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * All SQL queries live here (the "Model" part of MVC).
 * Activities and fragments ask the Repo, they never write SQL themselves.
 */
public class Repo {

    // one class meeting = 1.5 hours (used for the university attendance rule)
    public static final double HOURS_PER_CLASS = 1.5;
    // university rule: 10% = 6 h first warning, 15% = 9 h second warning, 20% = 12 h withdrawal
    public static final double FIRST_WARNING_HOURS = 6;
    public static final double SECOND_WARNING_HOURS = 9;
    public static final double WITHDRAW_HOURS = 12;
    public static final int LEVEL_OK = 0;
    public static final int LEVEL_FIRST = 1;
    public static final int LEVEL_SECOND = 2;
    public static final int LEVEL_WITHDRAW = 3;

    private final DbHelper helper;

    public Repo(Context context) {
        helper = new DbHelper(context.getApplicationContext());
    }

    // ---------------- dates ----------------

    // 0 = today, 1 = yesterday ...
    public static String dayString(int daysAgo) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
    }

    // midnight today in milliseconds
    public static long startOfToday() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static String nowTime() {
        return new SimpleDateFormat("HH:mm", Locale.US).format(Calendar.getInstance().getTime());
    }

    // seat name from row/column: (1, 3) -> "B4"
    public static String seatName(int row, int col) {
        return (char) ('A' + row) + String.valueOf(col + 1);
    }

    // ---------------- users ----------------

    public User login(String id, String password, String role) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id, role FROM users WHERE id = ? AND password = ? AND role = ?",
                new String[]{id, password, role});
        String found = c.moveToFirst() ? c.getString(0) : null;
        c.close();
        if (found == null) return null;
        return role.equals("professor") ? getProfessor(found) : getStudent(found);
    }

    public Student getStudent(String id) {
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT id, name, major, phone, email FROM users WHERE id = ?", new String[]{id});
        Student s = null;
        if (c.moveToFirst()) {
            s = new Student(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4));
        }
        c.close();
        return s;
    }

    public Professor getProfessor(String id) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id, name, email FROM users WHERE id = ?", new String[]{id});
        Professor p = c.moveToFirst() ? new Professor(c.getString(0), c.getString(1), c.getString(2)) : null;
        c.close();
        return p;
    }

    // ---------------- courses + rooms ----------------

    private Course readCourse(Cursor c) {
        Course k = new Course();
        k.id = c.getLong(0);
        k.name = c.getString(1);
        k.section = c.getString(2);
        k.room = c.getString(3);
        k.startTime = c.getString(4);
        k.endTime = c.getString(5);
        k.professorId = c.getString(6);
        return k;
    }

    private static final String COURSE_COLS = "id, name, section, room, start_time, end_time, professor_id";

    public Course getCourse(long id) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT " + COURSE_COLS + " FROM courses WHERE id = ?",
                new String[]{String.valueOf(id)});
        Course k = c.moveToFirst() ? readCourse(c) : null;
        c.close();
        return k;
    }

    public List<Course> coursesForProfessor(String profId) {
        List<Course> list = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT " + COURSE_COLS
                + " FROM courses WHERE professor_id = ? ORDER BY start_time", new String[]{profId});
        while (c.moveToNext()) list.add(readCourse(c));
        c.close();
        return list;
    }

    public List<Course> allCourses() {
        List<Course> list = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT " + COURSE_COLS + " FROM courses ORDER BY id", null);
        while (c.moveToNext()) list.add(readCourse(c));
        c.close();
        return list;
    }

    public void setCourseRoom(long courseId, String room) {
        ContentValues v = new ContentValues();
        v.put("room", room);
        helper.getWritableDatabase().update("courses", v, "id = ?", new String[]{String.valueOf(courseId)});
    }

    private Room readRoom(Cursor c) {
        Room r = new Room();
        r.name = c.getString(0);
        r.building = c.getString(1);
        r.rows = c.getInt(2);
        r.cols = c.getInt(3);
        r.lat = c.getDouble(4);
        r.lng = c.getDouble(5);
        return r;
    }

    public Room getRoom(String name) {
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT name, building, rows, cols, lat, lng FROM rooms WHERE name = ?", new String[]{name});
        Room r = c.moveToFirst() ? readRoom(c) : null;
        c.close();
        return r;
    }

    public List<Room> rooms() {
        List<Room> list = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT name, building, rows, cols, lat, lng FROM rooms ORDER BY name", null);
        while (c.moveToNext()) list.add(readRoom(c));
        c.close();
        return list;
    }

    // ---------------- check-ins ----------------

    private static final String CHECKIN_SQL = "SELECT k.id, k.student_id, u.name, k.course_id, c.name, k.day, k.seat, "
            + "k.time_in, k.status, k.late_min, k.focus_score, k.pickups, k.away_sec "
            + "FROM checkins k JOIN users u ON u.id = k.student_id JOIN courses c ON c.id = k.course_id ";

    private CheckIn readCheckIn(Cursor c) {
        CheckIn k = new CheckIn();
        k.id = c.getLong(0);
        k.studentId = c.getString(1);
        k.studentName = c.getString(2);
        k.courseId = c.getLong(3);
        k.courseName = c.getString(4);
        k.day = c.getString(5);
        k.seat = c.getString(6);
        k.timeIn = c.getString(7);
        k.status = c.getString(8);
        k.lateMinutes = c.getInt(9);
        k.focusScore = c.getInt(10);
        k.pickups = c.getInt(11);
        k.awaySec = c.getInt(12);
        return k;
    }

    private List<CheckIn> queryCheckIns(String where, String[] args) {
        List<CheckIn> list = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery(CHECKIN_SQL + where, args);
        while (c.moveToNext()) list.add(readCheckIn(c));
        c.close();
        return list;
    }

    // the student's check-in for today (null if they have not tapped in)
    public CheckIn todayCheckIn(String studentId) {
        List<CheckIn> l = queryCheckIns("WHERE k.student_id = ? AND k.day = ? AND k.status != 'absent' ORDER BY k.time_in DESC",
                new String[]{studentId, dayString(0)});
        return l.isEmpty() ? null : l.get(0);
    }

    // everyone in a course today (present and absent)
    public List<CheckIn> attendanceToday(long courseId) {
        return queryCheckIns("WHERE k.course_id = ? AND k.day = ? ORDER BY u.name",
                new String[]{String.valueOf(courseId), dayString(0)});
    }

    public List<CheckIn> history(String studentId, int limit) {
        return queryCheckIns("WHERE k.student_id = ? ORDER BY k.day DESC, k.time_in DESC LIMIT " + limit,
                new String[]{studentId});
    }

    // the latest records of one student in one course (present, late, absent, excused)
    public List<CheckIn> recentRecords(String studentId, long courseId, int limit) {
        return queryCheckIns("WHERE k.student_id = ? AND k.course_id = ? ORDER BY k.day DESC LIMIT " + limit,
                new String[]{studentId, String.valueOf(courseId)});
    }

    private int count(String sql, String[] args) {
        Cursor c = helper.getReadableDatabase().rawQuery(sql, args);
        int n = c.moveToFirst() ? c.getInt(0) : 0;
        c.close();
        return n;
    }

    public double hoursMissed(String studentId, long courseId) {
        int absences = count("SELECT COUNT(*) FROM checkins WHERE student_id = ? AND course_id = ? AND status = 'absent'",
                new String[]{studentId, String.valueOf(courseId)});
        return absences * HOURS_PER_CLASS;
    }

    public int attendancePercent(String studentId, long courseId) {
        String[] a = {studentId, String.valueOf(courseId)};
        int total = count("SELECT COUNT(*) FROM checkins WHERE student_id = ? AND course_id = ?", a);
        int present = count("SELECT COUNT(*) FROM checkins WHERE student_id = ? AND course_id = ? AND status != 'absent'", a);
        return total == 0 ? 100 : Math.round(present * 100f / total);
    }

    public int lateCount(String studentId, long courseId) {
        return count("SELECT COUNT(*) FROM checkins WHERE student_id = ? AND course_id = ? AND status = 'late'",
                new String[]{studentId, String.valueOf(courseId)});
    }

    public int avgFocusScore(String studentId) {
        return count("SELECT ROUND(AVG(focus_score)) FROM checkins WHERE student_id = ? AND status != 'absent'",
                new String[]{studentId});
    }

    public double avgPickups(String studentId) {
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT AVG(pickups) FROM checkins WHERE student_id = ? AND status != 'absent'", new String[]{studentId});
        double v = c.moveToFirst() ? c.getDouble(0) : 0;
        c.close();
        return v;
    }

    // ---------------- focus (Stats) ----------------

    // minutes per day, oldest first (SQL: SUM + GROUP BY day)
    public int[] focusMinutesLast7(String studentId) {
        return perDay(studentId, "SUM(focused_min)");
    }

    // pick-ups + minutes away per day
    public int[] distractionsLast7(String studentId) {
        return perDay(studentId, "SUM(pickups) + SUM(away_sec) / 60");
    }

    private int[] perDay(String studentId, String expr) {
        int[] out = new int[7];
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT day, " + expr + " FROM focus_sessions "
                + "WHERE student_id = ? AND day >= ? GROUP BY day ORDER BY day", new String[]{studentId, dayString(6)});
        while (c.moveToNext()) {
            String day = c.getString(0);
            for (int i = 0; i < 7; i++) {
                if (dayString(6 - i).equals(day)) out[i] = c.getInt(1);
            }
        }
        c.close();
        return out;
    }

    public int pickupsToday(String studentId) {
        return count("SELECT SUM(pickups) FROM focus_sessions WHERE student_id = ? AND day = ?",
                new String[]{studentId, dayString(0)});
    }

    public int focusMinutesToday(String studentId) {
        return count("SELECT SUM(focused_min) FROM focus_sessions WHERE student_id = ? AND day = ?",
                new String[]{studentId, dayString(0)});
    }

    // days in a row (ending today) with some focus time
    public int streak(String studentId) {
        int s = 0;
        for (int d = 0; d < 60; d++) {
            int m = count("SELECT SUM(focused_min) FROM focus_sessions WHERE student_id = ? AND day = ?",
                    new String[]{studentId, dayString(d)});
            if (m > 0) s++;
            else if (d > 0) break;
        }
        return s;
    }

    // adds today's minutes to the focus_sessions table
    public void saveFocusSession(String studentId, int minutes, int awaySec, int pickups) {
        SQLiteDatabase db = helper.getWritableDatabase();
        String today = dayString(0);
        Cursor c = db.rawQuery("SELECT id FROM focus_sessions WHERE student_id = ? AND day = ?", new String[]{studentId, today});
        if (c.moveToFirst()) {
            db.execSQL("UPDATE focus_sessions SET focused_min = focused_min + ?, away_sec = away_sec + ?, "
                    + "pickups = pickups + ? WHERE id = ?", new Object[]{minutes, awaySec, pickups, c.getLong(0)});
        } else {
            ContentValues v = new ContentValues();
            v.put("student_id", studentId);
            v.put("day", today);
            v.put("focused_min", minutes);
            v.put("away_sec", awaySec);
            v.put("pickups", pickups);
            db.insert("focus_sessions", null, v);
        }
        c.close();
    }

    // live focus numbers for today's check-in (low = away too long)
    public void updateFocus(long checkInId, int awaySec, int pickups, boolean low) {
        int score = Math.max(0, Math.min(100, 100 - awaySec / 6 - pickups * 4));
        ContentValues v = new ContentValues();
        v.put("away_sec", awaySec);
        v.put("pickups", pickups);
        v.put("focus_score", score);
        if (low) v.put("status", CheckIn.LOW);
        helper.getWritableDatabase().update("checkins", v, "id = ?", new String[]{String.valueOf(checkInId)});
    }

    // ---------------- excuses ----------------

    // extra feature: which warning level do these missed hours reach? (>= so exactly 6 h is a warning)
    public static int warningLevel(double hoursMissed) {
        if (hoursMissed >= WITHDRAW_HOURS) return LEVEL_WITHDRAW;
        if (hoursMissed >= SECOND_WARNING_HOURS) return LEVEL_SECOND;
        if (hoursMissed >= FIRST_WARNING_HOURS) return LEVEL_FIRST;
        return LEVEL_OK;
    }

    // absent days the student can still send an excuse for (no pending or accepted excuse yet)
    public List<CheckIn> absencesToExcuse(String studentId, long courseId) {
        return queryCheckIns("WHERE k.student_id = ? AND k.course_id = ? AND k.status = 'absent' AND k.id NOT IN "
                        + "(SELECT checkin_id FROM excuses WHERE status != 'rejected' AND checkin_id IS NOT NULL) "
                        + "ORDER BY k.day DESC",
                new String[]{studentId, String.valueOf(courseId)});
    }

    public long saveExcuse(String studentId, long courseId, long checkInId, String day, String reason, String note,
                           String photo, String audio) {
        ContentValues v = new ContentValues();
        v.put("student_id", studentId);
        v.put("course_id", courseId);
        v.put("checkin_id", checkInId);
        v.put("day", day);
        v.put("reason", reason);
        v.put("note", note);
        v.put("photo_path", photo);
        v.put("audio_path", audio);
        v.put("status", Excuse.PENDING);
        return helper.getWritableDatabase().insert("excuses", null, v);
    }

    private static final String EXCUSE_SQL = "SELECT e.id, e.student_id, e.course_id, c.name, e.day, e.reason, "
            + "e.note, e.photo_path, e.audio_path, e.checkin_id, e.status "
            + "FROM excuses e JOIN courses c ON c.id = e.course_id ";

    private List<Excuse> queryExcuses(String where, String[] args) {
        List<Excuse> list = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery(EXCUSE_SQL + where, args);
        while (c.moveToNext()) {
            Excuse e = new Excuse();
            e.id = c.getLong(0);
            e.studentId = c.getString(1);
            e.courseId = c.getLong(2);
            e.courseName = c.getString(3);
            e.day = c.getString(4);
            e.reason = c.getString(5);
            e.note = c.getString(6);
            e.photoPath = c.getString(7);
            e.audioPath = c.getString(8);
            e.checkInId = c.getLong(9);
            e.status = c.getString(10);
            list.add(e);
        }
        c.close();
        return list;
    }

    public Excuse latestExcuse(String studentId) {
        List<Excuse> l = queryExcuses("WHERE e.student_id = ? ORDER BY e.id DESC LIMIT 1", new String[]{studentId});
        return l.isEmpty() ? null : l.get(0);
    }

    // all excuses of a student (History tab)
    public List<Excuse> excusesFor(String studentId) {
        return queryExcuses("WHERE e.student_id = ? ORDER BY e.id DESC", new String[]{studentId});
    }

    // one student's excuses in one course (professor's student record)
    public List<Excuse> excusesFor(String studentId, long courseId) {
        return queryExcuses("WHERE e.student_id = ? AND e.course_id = ? ORDER BY e.id DESC",
                new String[]{studentId, String.valueOf(courseId)});
    }

    // professor accepts or rejects; an accepted excuse turns that absence into "excused"
    public void setExcuseStatus(Excuse e, String status) {
        SQLiteDatabase db = helper.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("status", status);
        db.update("excuses", v, "id = ?", new String[]{String.valueOf(e.id)});

        ContentValues k = new ContentValues();
        k.put("status", Excuse.ACCEPTED.equals(status) ? CheckIn.EXCUSED : CheckIn.ABSENT);
        db.update("checkins", k, "id = ? AND status IN ('absent', 'excused')", new String[]{String.valueOf(e.checkInId)});
    }

    // the student takes back an excuse that is still pending
    public void deleteExcuse(long excuseId) {
        helper.getWritableDatabase().delete("excuses", "id = ? AND status = ?",
                new String[]{String.valueOf(excuseId), Excuse.PENDING});
    }

    // ---------------- professor actions ----------------

    // manual mark from the attendance list
    public void setPresent(long checkInId, boolean present) {
        ContentValues v = new ContentValues();
        v.put("status", present ? CheckIn.ONTIME : CheckIn.ABSENT);
        if (present) v.put("time_in", nowTime());
        else v.putNull("seat");
        helper.getWritableDatabase().update("checkins", v, "id = ?", new String[]{String.valueOf(checkInId)});
    }

    // professor removes a wrong record (and any excuse linked to it)
    public void deleteCheckIn(long checkInId) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.delete("excuses", "checkin_id = ?", new String[]{String.valueOf(checkInId)});
        db.delete("checkins", "id = ?", new String[]{String.valueOf(checkInId)});
    }

    // students who have not checked in yet today (used by the demo card tap)
    public List<CheckIn> absentToday(long courseId) {
        return queryCheckIns("WHERE k.course_id = ? AND k.day = ? AND k.status = 'absent' ORDER BY u.name",
                new String[]{String.valueOf(courseId), dayString(0)});
    }

    public String exportCsv(long courseId) {
        StringBuilder sb = new StringBuilder("name,id,seat,time_in,status,focus_score,pickups\n");
        for (CheckIn k : attendanceToday(courseId)) {
            sb.append(k.studentName).append(',').append(k.studentId).append(',')
                    .append(k.seat == null ? "" : k.seat).append(',')
                    .append(k.timeIn == null ? "" : k.timeIn).append(',')
                    .append(k.status).append(',').append(k.focusScore).append(',').append(k.pickups).append('\n');
        }
        return sb.toString();
    }

    // ---------------- check-in from the professor's phone ----------------

    // Start class: a fresh class (see DbHelper)
    public void resetToday(long courseId) {
        helper.resetTodaysClass(helper.getWritableDatabase(), courseId);
    }

    // check-in where the professor's phone already knows how late it is (minutes since Start class)
    public String checkInAtSeat(long courseId, String seat, String studentId, int lateMin, boolean late) {
        SQLiteDatabase db = helper.getWritableDatabase();
        String today = dayString(0);
        ContentValues v = new ContentValues();
        v.put("seat", seat);
        v.put("time_in", nowTime());
        v.put("status", late ? CheckIn.LATE : CheckIn.ONTIME);
        v.put("late_min", Math.max(0, lateMin));
        v.put("focus_score", 100);
        int rows = db.update("checkins", v, "student_id = ? AND course_id = ? AND day = ?",
                new String[]{studentId, String.valueOf(courseId), today});
        if (rows == 0) {
            v.put("student_id", studentId);
            v.put("course_id", courseId);
            v.put("day", today);
            v.put("pickups", 0);
            v.put("away_sec", 0);
            db.insert("checkins", null, v);
        }
        Student s = getStudent(studentId);
        return s == null ? studentId : s.getName();
    }

    public CheckIn whoIsAt(long courseId, String seat) {
        List<CheckIn> l = queryCheckIns("WHERE k.course_id = ? AND k.day = ? AND k.seat = ? AND k.status != 'absent'",
                new String[]{String.valueOf(courseId), dayString(0), seat});
        return l.isEmpty() ? null : l.get(0);
    }

    // is this student already checked in to this course today?
    public boolean isCheckedIn(long courseId, String studentId) {
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT id FROM checkins WHERE course_id = ? AND day = ? AND student_id = ? AND status != 'absent'",
                new String[]{String.valueOf(courseId), dayString(0), studentId});
        boolean yes = c.moveToFirst();
        c.close();
        return yes;
    }

}
