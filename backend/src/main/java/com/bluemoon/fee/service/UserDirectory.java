package com.bluemoon.fee.service;

import com.bluemoon.auth.entity.User;
import com.bluemoon.auth.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Hàm tiện ích: đổi id người dùng thành họ tên, và username thành id. */
@Component
public class UserDirectory {

    private final UserRepository userRepository;

    public UserDirectory(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Họ tên theo danh sách id (bỏ qua id null). */
    public Map<Long, String> namesOf(Collection<Long> ids) {
        Set<Long> clean = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (clean.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(clean).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }

    /** Id của người dùng có username này, hoặc null nếu không có. */
    public Long idOf(String username) {
        return userRepository.findByUsername(username).map(User::getId).orElse(null);
    }
}
