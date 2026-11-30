package com.attendx.app.data;

/** A professor who starts classes and sees the live seat map. */
public class Professor extends User {

    private final String email;

    public Professor(String id, String name, String email) {
        super(id, name);
        this.email = email;
    }

    public String getEmail() {
        return email;
    }

    // "Dr. Imad" -> "Dr. Imad"
    @Override
    public String getFirstName() {
        String[] parts = name.split(" ");
        return parts.length > 1 ? parts[0] + " " + parts[1] : name;
    }

    @Override
    public String getRole() {
        return "professor";
    }
}
