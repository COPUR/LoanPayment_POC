package com.alico.bankwideservices.service;

import com.alico.bankwideservices.entity.TokenEntity;
import com.alico.bankwideservices.entity.oidc.UserEntity;
import com.alico.bankwideservices.repository.TokenRepository;
import com.alico.bankwideservices.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthenticationManagementService {

    private final UserRepository userRepo;
    private final TokenRepository tokenRepo;
    private final PartyDataManagementService partyService;

    // For POC only. In production, use a secure approach (env var, secrets manager).
    private static final String SECRET_KEY = "ORANGES_ARE_STRONG_SECRET";
    private static final int INITIAL_QUOTA = 10; // for POC

    public AuthenticationManagementService(UserRepository userRepo,
                                           TokenRepository tokenRepo,
                                           PartyDataManagementService partyService) {
        this.userRepo = userRepo;
        this.tokenRepo = tokenRepo;
        this.partyService = partyService;
    }

    public String authenticate(String username, String password,
                               String deviceId, String deviceType, String ipAddress) {
        // 1) Lookup user
        Optional<UserEntity> userOpt = userRepo.findByUsername(username);
        if (userOpt.isEmpty()) {
            throw new RuntimeException("User not found or invalid credentials");
        }
        UserEntity user = userOpt.get();

        // 2) Check password (POC logic)
        //    In production, use a real password-hashing check (e.g., BCrypt).
        if (!"poc123".equals(password) && !password.equals(user.getPasswordHash())) {
            throw new RuntimeException("Invalid password");
        }
        if (Boolean.TRUE.equals(user.isKillSwitchEnabled())) {
            throw new RuntimeException("User is kill-switched");
        }

        // 3) Generate JWT
        String tokenId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant exp = now.plusSeconds(3600); // 1 hour expiry

        String jwt = Jwts.builder()
                .setId(tokenId)             // jti
                .setSubject(user.getUsername())
                .claim("role", user.getRoles())     // POC: user has a single role?
                .claim("profile", user.getProfile())
                .claim("quota", INITIAL_QUOTA)
                .claim("createdAt", now.toEpochMilli())
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(exp))
                .signWith(Keys.hmacShaKeyFor(SECRET_KEY.getBytes()),SignatureAlgorithm.HS256)
                .compact();

        // 4) Save token in DB
        TokenEntity tok = new TokenEntity();
        tok.setTokenId(tokenId);
        tok.setUsername(user.getUsername());
        tok.setRole(
                user.getRoles() == null ? null : user.getRoles().iterator().next().getRoleName()
        );
        tok.setQuota(INITIAL_QUOTA);
        tok.setKillSwitch(false);
        tok.setCreatedAt(LocalDateTime.now());
        tok.setExpiresAt(LocalDateTime.ofInstant(exp, ZoneId.systemDefault()));
        tokenRepo.save(tok);

        // 5) Record party data (device info, IP)
        partyService.recordPartyData(user.getUsername(), deviceId, deviceType, ipAddress);

        return jwt;
    }
}