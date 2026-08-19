package com.goldenhamster.whatif.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class UserRoleTest {

    @Test
    void 문자열을_UserRole로_변환한다() {
        assertThat(UserRole.of("role_user")).isEqualTo(UserRole.ROLE_USER);
        assertThat(UserRole.of("ROLE_ADMIN")).isEqualTo(UserRole.ROLE_ADMIN);
    }

    @Test
    void 알_수_없는_role이면_예외가_발생한다() {
        assertThatThrownBy(() -> UserRole.of("MANAGER"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
