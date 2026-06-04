package com.goldenhamster.whatif.dto.auth.response;

import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.entity.UserRole;

public record AuthResponse(
        Long userId,
        String username,
        String nickname,
        UserRole role,
        String accessToken
) {

    public static AuthResponse of(User user, String accessToken) {
        return new AuthResponse(
                user.getId(),
                user.getUsername(),
                user.getNickname(),
                user.getRole(),
                accessToken
        );
    }
}
