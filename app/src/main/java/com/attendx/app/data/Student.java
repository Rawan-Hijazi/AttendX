package com.attendx.app.data;

/** A student: checks in with the class code over Bluetooth. */
public class Student extends User {

    private final String major;
    private final String phone;
    private final String email;

    public Student(String id, String name, String major, String phone, String email) {
        super(id, name);
        this.major = major;
        this.phone = phone;
        this.email = email;
    }

    public String getMajor() {
        return major;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    @Override
    public String getRole() {
        return "student";
    }
}
