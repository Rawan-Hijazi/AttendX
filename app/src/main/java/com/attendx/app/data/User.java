package com.attendx.app.data;

/**
 * Base class for everyone who signs in.
 * Student and Professor extend it (inheritance).
 */
public abstract class User {

    protected String id;
    protected String name;

    public User(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    // "Rawan Hijazi" -> "Rawan"
    public String getFirstName() {
        return name.split(" ")[0];
    }

    // each subclass says what it is (polymorphism)
    public abstract String getRole();
}
