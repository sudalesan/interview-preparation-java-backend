package com.interviewplatform.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import com.interviewplatform.config.AppProperties;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/** Creates and validates short-lived HS256 access tokens. Signature, issuer and expiry are verified on parse. */
@Service
public class JwtService {

    static final String ISSUER = "interview-platform";

    public record ParsedToken(Long userId, String email, List<String> roles) {
    }

    private final SecretKey key;
    private final long accessSeconds;

    public JwtService(AppProperties props) {
        String secret = props.jwt().secret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be set and at least 32 characters long.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessSeconds = props.jwt().accessExpiration();
    }

    public long accessTokenSeconds() {
        return accessSeconds;
    }

    public String createAccessToken(Long userId, String email, Collection<String> roles) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .claim("email", email)
                .claim("roles", List.copyOf(roles))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(accessSeconds)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** Returns the token contents, or throws {@link JwtException} when invalid, tampered with or expired. */
    @SuppressWarnings("unchecked")
    public ParsedToken parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).requireIssuer(ISSUER).build()
                .parseSignedClaims(token).getPayload();
        Object roles = claims.get("roles");
        List<String> roleList = roles instanceof List<?> list ? (List<String>) list : List.of();
        try {
            return new ParsedToken(Long.valueOf(claims.getSubject()), claims.get("email", String.class), roleList);
        } catch (NumberFormatException ex) {
            throw new JwtException("Invalid subject");
        }
    }
}
