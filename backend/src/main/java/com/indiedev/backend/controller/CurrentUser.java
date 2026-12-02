package com.indiedev.backend.controller;

/* The session filter replaces this header with the authenticated account ID. */
public final class CurrentUser {

    public static final String HEADER = "X-User-Id";

    private CurrentUser() {
    }

}
