package com.bluemoon.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bluemoon.auth.dto.AuthDtos.AccountResponse;
import com.bluemoon.auth.entity.User;
import com.bluemoon.auth.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class AccountServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final AccountService service = new AccountService(users);

    private final User admin = user(1L, "admin", "APPROVED");
    private final User pending = user(2L, "moi", "PENDING");

    private User user(long id, String username, String status) {
        User u = new User();
        u.setUsername(username);
        u.setFullName("Name " + username);
        u.setStatus(status);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    @BeforeEach
    void setUp() {
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.findById(2L)).thenReturn(Optional.of(pending));
        when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void approvedAccountAcceptsAPendingOne() {
        AccountResponse res = service.approve(2L, "admin");

        assertEquals("APPROVED", res.status());
        assertEquals("Name admin", res.reviewedByName());
        assertEquals(1L, pending.getReviewedBy());
        assertNotNull(pending.getReviewedAt());
    }

    @Test
    void pendingAccountCannotReviewOthers() {
        when(users.findByUsername("moi")).thenReturn(Optional.of(pending));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.approve(1L, "moi"));
        assertEquals(403, ex.getStatusCode().value());
    }

    @Test
    void nobodyReviewsTheirOwnAccount() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.reject(1L, "admin"));
        assertEquals(400, ex.getStatusCode().value());
        verify(users, never()).save(any());
    }

    @Test
    void rejectingAPendingAccount() {
        assertEquals("REJECTED", service.reject(2L, "admin").status());
    }

    @Test
    void rejectedAccountCanBeApprovedLater() {
        pending.setStatus("REJECTED");
        assertEquals("APPROVED", service.approve(2L, "admin").status());
    }

    @Test
    void lastApprovedAccountCannotBeLockedOut() {
        User other = user(3L, "other", "APPROVED");
        when(users.findById(3L)).thenReturn(Optional.of(other));
        when(users.countByStatus("APPROVED")).thenReturn(1L);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.reject(3L, "admin"));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test
    void approvingAnApprovedAccountIsAConflict() {
        pending.setStatus("APPROVED");
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.approve(2L, "admin"));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test
    void unknownStatusFilterIsRejected() {
        assertThrows(ResponseStatusException.class, () -> service.list("MAYBE"));
    }
}
