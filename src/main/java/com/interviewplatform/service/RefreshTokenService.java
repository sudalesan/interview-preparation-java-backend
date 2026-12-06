package com.interviewplatform.service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.interviewplatform.config.AppProperties;
import com.interviewplatform.entity.RefreshToken;
import com.interviewplatform.entity.User;
import com.interviewplatform.exception.UnauthorizedException;
import com.interviewplatform.repository.RefreshTokenRepository;
import com.interviewplatform.repository.UserRepository;

/**
 * Refresh token lifecycle: issue, rotate on every use, revoke. Reusing an already-rotated token revokes the whole
 * token family (the assumption is that the token was stolen).
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    /** A parallel request carrying the just-rotated token is a race, not theft. */
    private static final Duration RACE_GRACE = Duration.ofSeconds(10);

    public record Issued(String rawToken, User user) {
    }

    private final RefreshTokenRepository tokens;
    private final UserRepository users;
    private final long refreshSeconds;

    public RefreshTokenService(RefreshTokenRepository tokens, UserRepository users, AppProperties props) {
        this.tokens = tokens;
        this.users = users;
        this.refreshSeconds = props.jwt().refreshExpiration();
    }

    public long refreshSeconds() {
        return refreshSeconds;
    }

    /** Starts a new token family (used at login). */
    @Transactional
    public String issueNewFamily(Long userId, String ip, String userAgent) {
        return create(userId, UUID.randomUUID().toString(), ip, userAgent).rawToken();
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Issued rotate(String rawToken, String ip, String userAgent) {
        Instant now = Instant.now();
        RefreshToken current = tokens.findByTokenHash(TokenHasher.sha256Hex(rawToken))
                .orElseThrow(() -> new UnauthorizedException("Session expired. Please sign in again."));
        if (current.getRevokedAt() != null) {
            boolean race = current.getReplacedById() != null
                    && Duration.between(current.getRevokedAt(), now).compareTo(RACE_GRACE) < 0;
            if (!race) {
                int revoked = tokens.revokeFamily(current.getFamilyId(), now);
                log.warn("Refresh token reuse detected for user {}; revoked {} token(s) in the family",
                        current.getUserId(), revoked);
            }
            throw new UnauthorizedException("Session expired. Please sign in again.");
        }
        if (current.getExpiresAt().isBefore(now)) {
            throw new UnauthorizedException("Session expired. Please sign in again.");
        }
        User user = users.findById(current.getUserId())
                .filter(User::isEnabled)
                .orElseThrow(() -> new UnauthorizedException("Session expired. Please sign in again."));
        Created next = create(user.getId(), current.getFamilyId(), ip, userAgent);
        current.setRevokedAt(now);
        current.setReplacedById(next.entity().getId());
        tokens.save(current);
        return new Issued(next.rawToken(), user);
    }

    /** Logout: revokes the whole family of the presented token (silently ignores unknown tokens). */
    @Transactional
    public void revokeFamilyOf(String rawToken) {
        tokens.findByTokenHash(TokenHasher.sha256Hex(rawToken))
                .ifPresent(t -> tokens.revokeFamily(t.getFamilyId(), Instant.now()));
    }

    /** Logout from all devices, password change and password reset. */
    @Transactional
    public int revokeAllForUser(Long userId) {
        return tokens.revokeAllForUser(userId, Instant.now());
    }

    @Transactional
    public int deleteExpired() {
        return tokens.deleteExpired(Instant.now().minus(Duration.ofDays(1)));
    }

    private record Created(String rawToken, RefreshToken entity) {
    }

    private Created create(Long userId, String familyId, String ip, String userAgent) {
        String raw = TokenHasher.newToken();
        RefreshToken t = new RefreshToken();
        t.setUserId(userId);
        t.setTokenHash(TokenHasher.sha256Hex(raw));
        t.setFamilyId(familyId);
        t.setExpiresAt(Instant.now().plusSeconds(refreshSeconds));
        t.setCreatedIp(truncate(ip, 45));
        t.setUserAgent(truncate(userAgent, 255));
        return new Created(raw, tokens.save(t));
    }

    private static String truncate(String s, int max) {
        return s == null ? null : (s.length() > max ? s.substring(0, max) : s);
    }
}
