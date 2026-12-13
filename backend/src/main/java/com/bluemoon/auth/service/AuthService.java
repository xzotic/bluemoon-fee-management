package com.bluemoon.auth.service;

import com.bluemoon.auth.dto.AuthDtos.*;
import com.bluemoon.auth.entity.User;
import com.bluemoon.auth.repository.UserRepository;
import com.bluemoon.auth.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public AuthResponse register(RegisterRequest req) {
        if (userRepository.existsByUsername(req.username())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên đăng nhập đã tồn tại");
        }
        if (req.email() != null && !req.email().isBlank() && userRepository.existsByEmail(req.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email đã được sử dụng");
        }

        User user = new User();
        user.setUsername(req.username().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFullName(req.fullName().trim());
        user.setEmail(req.email() != null && !req.email().isBlank() ? req.email().trim() : null);
        user.setPhone(req.phone() != null && !req.phone().isBlank() ? req.phone().trim() : null);
        // Tài khoản mới đăng nhập được nhưng chỉ thấy màn hình "đang chờ duyệt"
        // cho đến khi một tài khoản đã duyệt chấp nhận (xem AccountService).
        user.setStatus(User.STATUS_PENDING);
        user.setActive(true);

        User saved = userRepository.save(user);
        String token = jwtService.generateToken(saved.getUsername());
        return new AuthResponse(token, toProfile(saved));
    }

    public AuthResponse login(LoginRequest req) {
        User user = userRepository.findByUsername(req.username().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai tên đăng nhập hoặc mật khẩu"));

        if (!user.isActive() || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai tên đăng nhập hoặc mật khẩu");
        }

        String token = jwtService.generateToken(user.getUsername());
        return new AuthResponse(token, toProfile(user));
    }

    public UserProfileResponse getProfile(String username) {
        return toProfile(findByUsername(username));
    }

    public UserProfileResponse updateProfile(String username, UpdateProfileRequest req) {
        User user = findByUsername(username);
        if (req.email() != null && !req.email().isBlank() && !req.email().trim().equalsIgnoreCase(user.getEmail())) {
            if (userRepository.existsByEmail(req.email().trim())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Email đã được sử dụng");
            }
        }
        user.setFullName(req.fullName().trim());
        user.setEmail(req.email() != null && !req.email().isBlank() ? req.email().trim() : null);
        user.setPhone(req.phone() != null && !req.phone().isBlank() ? req.phone().trim() : null);
        return toProfile(userRepository.save(user));
    }

    public void changePassword(String username, ChangePasswordRequest req) {
        User user = findByUsername(username);
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
    }

    private User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));
    }

    private UserProfileResponse toProfile(User u) {
        return new UserProfileResponse(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getPhone(), u.getStatus());
    }
}
