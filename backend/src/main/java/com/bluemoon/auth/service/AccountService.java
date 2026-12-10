package com.bluemoon.auth.service;

import com.bluemoon.auth.dto.AuthDtos.AccountResponse;
import com.bluemoon.auth.entity.User;
import com.bluemoon.auth.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Review of accounts. Every approved account has full access to the site, and any approved account can
 * accept or reject the others. Nobody can review their own account, and the last approved account cannot
 * be rejected, so the board can never lock itself out.
 */
@Service
public class AccountService {

    private static final Set<String> STATUSES = Set.of(User.STATUS_PENDING, User.STATUS_APPROVED, User.STATUS_REJECTED);

    private final UserRepository userRepository;

    public AccountService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> list(String status) {
        String st = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        if (st != null && !STATUSES.contains(st)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status. Allowed: " + STATUSES);
        }
        List<User> users = st == null
                ? userRepository.findAllByOrderByCreatedAtDescIdDesc()
                : userRepository.findByStatusOrderByCreatedAtDescIdDesc(st);
        Set<Long> reviewerIds = users.stream().map(User::getReviewedBy).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, User> reviewers = userRepository.findAllById(reviewerIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return users.stream().map(u -> toResponse(u, reviewers)).toList();
    }

    @Transactional(readOnly = true)
    public long pendingCount() {
        return userRepository.countByStatus(User.STATUS_PENDING);
    }

    /** Accept a pending account, or re-admit one that was rejected. */
    @Transactional
    public AccountResponse approve(Long id, String reviewerUsername) {
        User reviewer = reviewer(reviewerUsername);
        User target = target(id, reviewer);
        if (target.isApproved()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tài khoản này đã được duyệt");
        }
        return review(target, reviewer, User.STATUS_APPROVED);
    }

    /** Refuse a pending account, or take access away from an approved one. */
    @Transactional
    public AccountResponse reject(Long id, String reviewerUsername) {
        User reviewer = reviewer(reviewerUsername);
        User target = target(id, reviewer);
        if (User.STATUS_REJECTED.equals(target.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tài khoản này đã bị từ chối");
        }
        if (target.isApproved() && userRepository.countByStatus(User.STATUS_APPROVED) <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể khóa tài khoản được duyệt cuối cùng");
        }
        return review(target, reviewer, User.STATUS_REJECTED);
    }

    private AccountResponse review(User target, User reviewer, String status) {
        target.setStatus(status);
        target.setReviewedBy(reviewer.getId());
        target.setReviewedAt(Instant.now());
        User saved = userRepository.save(target);
        return toResponse(saved, Map.of(reviewer.getId(), reviewer));
    }

    private User reviewer(String username) {
        User reviewer = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (!reviewer.isApproved()) { // SecurityConfig already blocks this; kept so the rule holds on its own
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản của bạn chưa được duyệt");
        }
        return reviewer;
    }

    private User target(Long id, User reviewer) {
        User target = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));
        if (target.getId().equals(reviewer.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không thể tự duyệt hoặc khóa tài khoản của mình");
        }
        return target;
    }

    private AccountResponse toResponse(User u, Map<Long, User> reviewers) {
        User r = u.getReviewedBy() == null ? null : reviewers.get(u.getReviewedBy());
        return new AccountResponse(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getPhone(),
                u.getStatus(), u.getCreatedAt(), r == null ? null : r.getFullName(), u.getReviewedAt());
    }
}
