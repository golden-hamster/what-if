package com.goldenhamster.whatif.entity;

import java.util.Arrays;

public enum UserRole {
    ROLE_USER,
    ROLE_ADMIN;

    public static UserRole of(String role) {
        return Arrays.stream(values())
                .filter(value -> value.name().equalsIgnoreCase(role))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Invalid user role"));
    }
}
