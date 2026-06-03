package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.auth.SignupRequest;
import com.goldenhamster.whatif.dto.auth.SignupResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.DuplicateUsernameException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import java.math.BigDecimal;
import java.util.UUID;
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
class AuthServiceIntegrationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void 회원가입_시_사용자와_초기_계좌가_생성된다() {
        String username = uniqueUsername();
        SignupRequest request = new SignupRequest(username, "password123!", "이삭");

        SignupResponse response = authService.signup(request);

        User user = userRepository.findByUsername(username).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();

        assertThat(response.userId()).isEqualTo(user.getId());
        assertThat(response.username()).isEqualTo(username);
        assertThat(response.nickname()).isEqualTo("이삭");
        assertThat(user.getPassword()).isNotEqualTo("password123!");
        assertThat(passwordEncoder.matches("password123!", user.getPassword())).isTrue();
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

    private String uniqueUsername() {
        return "user_" + UUID.randomUUID().toString().replace("-", "");
    }
}
