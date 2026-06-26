package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.auth.request.LoginRequest;
import com.goldenhamster.whatif.dto.auth.request.SignupRequest;
import com.goldenhamster.whatif.dto.auth.response.AuthResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.user.DuplicateUsernameException;
import com.goldenhamster.whatif.exception.auth.InvalidLoginException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.security.JwtTokenProvider;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    private static final BigDecimal INITIAL_BALANCE = new BigDecimal("100000.00000000");

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    @Transactional
    public AuthResponse signup(SignupRequest request) {
        validateUsernameNotDuplicated(request.username());

        String encodedPassword = passwordEncoder.encode(request.password());
        User user = saveUser(request, encodedPassword);
        accountRepository.save(Account.createInitial(user, INITIAL_BALANCE));

        return createAuthResponse(user);
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(InvalidLoginException::new);
        validatePassword(request.password(), user.getPassword());

        return createAuthResponse(user);
    }

    private void validateUsernameNotDuplicated(String username) {
        if (userRepository.existsByUsername(username)) {
            throw new DuplicateUsernameException();
        }
    }

    private User saveUser(SignupRequest request, String encodedPassword) {
        try {
            return userRepository.saveAndFlush(User.create(request.username(), encodedPassword, request.nickname()));
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateUsernameException();
        }
    }

    private void validatePassword(String rawPassword, String encodedPassword) {
        if (!passwordEncoder.matches(rawPassword, encodedPassword)) {
            throw new InvalidLoginException();
        }
    }

    private AuthResponse createAuthResponse(User user) {
        String accessToken = jwtTokenProvider.createAccessToken(user);
        return AuthResponse.of(user, accessToken);
    }
}
