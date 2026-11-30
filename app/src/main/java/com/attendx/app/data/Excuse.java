package com.attendx.app.data;

/** An absence excuse with a photo and a voice note (a row of the excuses table). */
public class Excuse {

    // status values saved in SQLite
    public static final String PENDING = "pending";
    public static final String ACCEPTED = "accepted";
    public static final String REJECTED = "rejected";

    public long id;
    public String studentId;
    public long courseId;
    public String courseName;
    public long checkInId;  // the absent day this excuse is for
    public String day;
    public String reason;
    public String note;
    public String photoPath;
    public String audioPath;
    public String status;
}
