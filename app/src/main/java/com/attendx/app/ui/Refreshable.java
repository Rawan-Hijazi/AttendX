package com.attendx.app.ui;

/** Fragments that redraw when new data arrives (e.g. a card tap from the chair). */
public interface Refreshable {
    void refresh();
}
