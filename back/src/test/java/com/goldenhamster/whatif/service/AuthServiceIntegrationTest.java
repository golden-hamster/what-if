package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.auth.request.LoginRequest;
import com.goldenhamster.whatif.dto.auth.request.SignupRequest;
import com.goldenhamster.whatif.dto.auth.response.AuthResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.entity.UserRole;
import com.goldenhamster.whatif.exception.user.DuplicateUsernameException;
import com.goldenhamster.whatif.exception.auth.InvalidLoginException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.security.AuthUser;
import com.goldenhamster.whatif.security.JwtTokenProvider;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
@Tag(TestTags.INTEGRATION)
class AuthServiceIntegrationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void 회원가입_시_사용자와_초기_계좌가_생성되고_access_token이_발급된다() {
        String username = uniqueUsername();
        SignupRequest request = new SignupRequest(username, "password123!", "이삭");

        AuthResponse response = authService.signup(request);

        User user = userRepository.findByUsername(username).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();

        assertThat(response.userId()).isEqualTo(user.getId());
        assertThat(response.username()).isEqualTo(username);
        assertThat(response.nickname()).isEqualTo("이삭");
        assertThat(response.role()).isEqualTo(UserRole.ROLE_USER);
        assertThat(response.accessToken()).isNotBlank();
        assertTokenContainsUser(response.accessToken(), user.getId(), username, UserRole.ROLE_USER);
        assertThat(user.getPassword()).isNotEqualTo("password123!");
        assertThat(passwordEncoder.matches("password123!", user.getPassword())).isTrue();
        assertThat(user.getRole()).isEqualTo(UserRole.ROLE_USER);
        assertThat(account.getAvailableBalance()).isEqualByComparingTo(new BigDecimal("100000.00000000"));
        assertThat(account.getLockedBalance()).isEqualByComparingTo(new BigDecimal("0.00000000"));
    }

    @Test
    void 중복_username이면_회원가입에_실패한다() {
        String username = uniqueUsername();
        authService.signup(new SignupRequest(username, "password123!", "이삭"));

        assertThatThrownBy(() -> authService.signup(new SignupRequest(username, "password123!", "다른닉네임")))
                .isInstanceOf(DuplicateUsernameException.class);
    }

    @Test
    void 로그인_성공_시_access_token을_발급한다() {
        String username = uniqueUsername();
        authService.signup(new SignupRequest(username, "password123!", "이삭"));

        AuthResponse response = authService.login(new LoginRequest(username, "password123!"));

        assertThat(response.username()).isEqualTo(username);
        assertThat(response.nickname()).isEqualTo("이삭");
        assertThat(response.role()).isEqualTo(UserRole.ROLE_USER);
        assertThat(response.accessToken()).isNotBlank();
        assertTokenContainsUser(response.accessToken(), response.userId(), username, UserRole.ROLE_USER);
    }

    @Test
    void 로그인_정보가_올바르지_않으면_실패한다() {
        String username = uniqueUsername();
        authService.signup(new SignupRequest(username, "password123!", "이삭"));

        assertThatThrownBy(() -> authService.login(new LoginRequest(username, "wrong-password")))
                .isInstanceOf(InvalidLoginException.class);
        assertThatThrownBy(() -> authService.login(new LoginRequest("unknown_" + username, "password123!")))
                .isInstanceOf(InvalidLoginException.class);
    }

    private String uniqueUsername() {
        return "user_" + UUID.randomUUID().toString().replace("-", "");
    }

    private void assertTokenContainsUser(String accessToken, Long userId, String username, UserRole role) {
        AuthUser authUser = jwtTokenProvider.parseAuthUser(accessToken);

        assertThat(authUser.id()).isEqualTo(userId);
        assertThat(authUser.username()).isEqualTo(username);
        assertThat(authUser.role()).isEqualTo(role);
    }
}
