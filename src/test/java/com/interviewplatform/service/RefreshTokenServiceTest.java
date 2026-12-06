package com.interviewplatform.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.interviewplatform.TestProps;
import com.interviewplatform.entity.RefreshToken;
import com.interviewplatform.entity.User;
import com.interviewplatform.exception.UnauthorizedException;
import com.interviewplatform.repository.RefreshTokenRepository;
import com.interviewplatform.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository tokens;
    @Mock
    private UserRepository users;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(tokens, users, TestProps.props());
    }

    private RefreshToken stored(String raw, String family, Instant expiresAt, Instant revokedAt, Long replacedBy) {
        RefreshToken t = new RefreshToken();
        ReflectionTestUtils.setField(t, "id", 1L);
        t.setUserId(7L);
        t.setTokenHash(TokenHasher.sha256Hex(raw));
        t.setFamilyId(family);
        t.setExpiresAt(expiresAt);
        t.setRevokedAt(revokedAt);
        t.setReplacedById(replacedBy);
        return t;
    }

    @Test
    void validTokenIsRotated() {
        RefreshToken current = stored("old", "fam-1", Instant.now().plusSeconds(600), null, null);
        User user = new User();
        user.setEmail("a@example.com");
        when(tokens.findByTokenHash(TokenHasher.sha256Hex("old"))).thenReturn(Optional.of(current));
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(tokens.save(any(RefreshToken.class))).thenAnswer(inv -> {
            RefreshToken t = inv.getArgument(0);
            if (t.getId() == null) {
                ReflectionTestUtils.setField(t, "id", 2L);
            }
            return t;
        });

        RefreshTokenService.Issued issued = service.rotate("old", "127.0.0.1", "JUnit");

        assertThat(issued.rawToken()).isNotBlank().isNotEqualTo("old");
        assertThat(current.getRevokedAt()).isNotNull();
        assertThat(current.getReplacedById()).isEqualTo(2L);
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(tokens, org.mockito.Mockito.atLeast(2)).save(saved.capture());
        assertThat(saved.getAllValues()).anyMatch(t -> "fam-1".equals(t.getFamilyId()) && t.getRevokedAt() == null);
    }

    @Test
    void reusingARotatedTokenRevokesTheWholeFamily() {
        RefreshToken reused = stored("stolen", "fam-9", Instant.now().plusSeconds(600),
                Instant.now().minusSeconds(3600), 5L);
        when(tokens.findByTokenHash(TokenHasher.sha256Hex("stolen"))).thenReturn(Optional.of(reused));

        assertThatThrownBy(() -> service.rotate("stolen", "127.0.0.1", "JUnit")).isInstanceOf(UnauthorizedException.class);

        verify(tokens).revokeFamily(eq("fam-9"), any(Instant.class));
    }

    @Test
    void aParallelRequestRightAfterRotationIsNotTreatedAsTheft() {
        RefreshToken justRotated = stored("race", "fam-2", Instant.now().plusSeconds(600),
                Instant.now().minusSeconds(2), 5L);
        when(tokens.findByTokenHash(TokenHasher.sha256Hex("race"))).thenReturn(Optional.of(justRotated));

        assertThatThrownBy(() -> service.rotate("race", "127.0.0.1", "JUnit")).isInstanceOf(UnauthorizedException.class);

        verify(tokens, never()).revokeFamily(any(), any());
    }

    @Test
    void expiredTokenIsRejected() {
        RefreshToken expired = stored("exp", "fam-3", Instant.now().minusSeconds(5), null, null);
        when(tokens.findByTokenHash(TokenHasher.sha256Hex("exp"))).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.rotate("exp", "127.0.0.1", "JUnit")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void unknownTokenIsRejected() {
        when(tokens.findByTokenHash(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.rotate("nope", "127.0.0.1", "JUnit")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void disabledUserCannotRefresh() {
        RefreshToken current = stored("dis", "fam-4", Instant.now().plusSeconds(600), null, null);
        User user = new User();
        user.setEnabled(false);
        when(tokens.findByTokenHash(TokenHasher.sha256Hex("dis"))).thenReturn(Optional.of(current));
        when(users.findById(7L)).thenReturn(Optional.of(user));
        assertThatThrownBy(() -> service.rotate("dis", "127.0.0.1", "JUnit")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void logoutRevokesTheFamily() {
        RefreshToken current = stored("bye", "fam-5", Instant.now().plusSeconds(600), null, null);
        when(tokens.findByTokenHash(TokenHasher.sha256Hex("bye"))).thenReturn(Optional.of(current));
        service.revokeFamilyOf("bye");
        verify(tokens).revokeFamily(eq("fam-5"), any(Instant.class));
    }
}
