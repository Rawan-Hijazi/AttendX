package com.attendx.app.data;

/** A classroom with a grid of seats and its place on the map. */
public class Room {

    public String name;      // "M10-201"
    public String building;  // "M10"
    public int rows;
    public int cols;
    public double lat;
    public double lng;

    public int getSeatCount() {
        return rows * cols;
    }

    @Override
    public String toString() {
        return name;
    }
}
