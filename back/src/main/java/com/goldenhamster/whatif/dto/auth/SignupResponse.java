package com.goldenhamster.whatif.dto.auth;

import com.goldenhamster.whatif.entity.User;

public record SignupResponse(
        Long userId,
        String username,
        String nickname
) {

    public static SignupResponse from(User user) {
        return new SignupResponse(
                user.getId(),
                user.getUsername(),
                user.getNickname()
        );
    }
}
