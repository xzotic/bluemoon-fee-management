package com.bluemoon.fee.service;

import com.bluemoon.auth.entity.User;
import com.bluemoon.auth.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Small helper to turn user ids into names and usernames into ids. */
@Component
public class UserDirectory {

    private final UserRepository userRepository;

    public UserDirectory(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Full names of the given user ids (null ids are ignored). */
    public Map<Long, String> namesOf(Collection<Long> ids) {
        Set<Long> clean = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (clean.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(clean).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }

    /** Id of the user with this username, or null if unknown. */
    public Long idOf(String username) {
        return userRepository.findByUsername(username).map(User::getId).orElse(null);
    }
}
