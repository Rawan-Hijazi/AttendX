package com.attendx.app.data;

/** One student in one class on one day (a row of the checkins table). */
public class CheckIn {

    // status values saved in SQLite
    public static final String ONTIME = "ontime";
    public static final String LATE = "late";
    public static final String LOW = "low";
    public static final String ABSENT = "absent";
    public static final String EXCUSED = "excused"; // absence with an accepted excuse

    public long id;
    public String studentId;
    public String studentName;
    public long courseId;
    public String courseName;
    public String day;        // "2026-11-10"
    public String seat;       // "B4" (null when absent)
    public String timeIn;     // "12:31"
    public String status;
    public int lateMinutes;
    public int focusScore;
    public int pickups;
    public int awaySec;

    public boolean isPresent() {
        return !ABSENT.equals(status) && !EXCUSED.equals(status);
    }
}
