package com.goldenhamster.whatif.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class UserTest {

    @Test
    void 일반_사용자를_생성하면_ROLE_USER를_가진다() {
        User user = User.create("user", "password", "nickname");

        assertThat(user.getRole()).isEqualTo(UserRole.ROLE_USER);
    }

    @Test
    void 관리자_사용자를_생성하면_ROLE_ADMIN을_가진다() {
        User user = User.admin("admin", "password", "관리자");

        assertThat(user.getRole()).isEqualTo(UserRole.ROLE_ADMIN);
    }
}
