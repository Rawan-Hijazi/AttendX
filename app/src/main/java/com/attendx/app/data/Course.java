package com.attendx.app.data;

/** One course section, e.g. Mobile App & Design, Sec 2. */
public class Course {

    public long id;
    public String name;
    public String section;
    public String room;
    public String startTime;   // "12:30"
    public String endTime;     // "13:45"
    public String professorId;

    @Override
    public String toString() {
        // shown inside Spinners
        return name + " · Sec " + section;
    }
}
