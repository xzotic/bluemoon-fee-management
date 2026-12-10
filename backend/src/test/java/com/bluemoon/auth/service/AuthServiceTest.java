package com.bluemoon.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bluemoon.auth.dto.AuthDtos.AuthResponse;
import com.bluemoon.auth.dto.AuthDtos.ChangePasswordRequest;
import com.bluemoon.auth.dto.AuthDtos.LoginRequest;
import com.bluemoon.auth.dto.AuthDtos.RegisterRequest;
import com.bluemoon.auth.entity.User;
import com.bluemoon.auth.repository.UserRepository;
import com.bluemoon.auth.security.JwtService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class AuthServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final JwtService jwt = new JwtService("test-secret-key-that-is-at-least-32-characters", 60_000);
    private final AuthService service = new AuthService(users, encoder, jwt);

    private User user(String username, String password, String status) {
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(encoder.encode(password));
        u.setFullName("Test " + username);
        u.setStatus(status);
        return u;
    }

    @Test
    void newAccountStartsPending() {
        when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse res = service.register(new RegisterRequest("moi", "secret1", "Nguoi Moi", null, null));

        assertEquals("PENDING", res.user().status());
        assertEquals("moi", jwt.extractUsername(res.token()));
    }

    @Test
    void duplicateUsernameIsRejected() {
        when(users.existsByUsername("admin")).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.register(new RegisterRequest("admin", "secret1", "X", null, null)));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test
    void pendingAccountCanStillSignInToSeeItsStatus() {
        when(users.findByUsername("moi")).thenReturn(Optional.of(user("moi", "secret1", "PENDING")));

        AuthResponse res = service.login(new LoginRequest("moi", "secret1"));

        assertEquals("PENDING", res.user().status());
    }

    @Test
    void wrongPasswordIsRejected() {
        when(users.findByUsername("admin")).thenReturn(Optional.of(user("admin", "Admin@123", "APPROVED")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.login(new LoginRequest("admin", "wrong")));
        assertEquals(401, ex.getStatusCode().value());
    }

    @Test
    void deactivatedAccountCannotSignIn() {
        User u = user("admin", "Admin@123", "APPROVED");
        u.setActive(false);
        when(users.findByUsername("admin")).thenReturn(Optional.of(u));

        assertThrows(ResponseStatusException.class, () -> service.login(new LoginRequest("admin", "Admin@123")));
    }

    @Test
    void changingPasswordNeedsTheCurrentOne() {
        when(users.findByUsername("admin")).thenReturn(Optional.of(user("admin", "Admin@123", "APPROVED")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.changePassword("admin", new ChangePasswordRequest("wrong", "newpass1")));
        assertEquals(400, ex.getStatusCode().value());
    }
}
