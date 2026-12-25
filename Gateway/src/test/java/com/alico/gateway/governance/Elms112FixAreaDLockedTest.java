package com.alico.gateway.governance;

import com.alico.gateway.auth.JwtTokenService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Locked governance test for ELMS-112 (Fix Area D: GP-14 Kafka trusted.packages, GP-11 JWT aud/iss, GP-13 CORS).
 * Committed read-only (chmod 444) before any fix; never edited afterwards.
 */
class Elms112FixAreaDLockedTest {

    private static String runtimeSigningKey() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static Path repoRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.exists(cwd.resolve("Gateway"))) {
            return cwd;
        }
        return cwd.getParent();
    }

    @Test
    void loanServiceMustNotUseWildcardTrustedPackages() throws Exception {
        String yml = Files.readString(repoRoot().resolve("Loan-Service/src/main/resources/application.yml"));
        assertThat(yml)
                .as("[BLOCKER][GP-14] Loan-Service must not configure spring.json.trusted.packages: \"*\"")
                .doesNotContain("spring.json.trusted.packages: \"*\"")
                .doesNotContain("spring.json.trusted.packages: '*'");
    }

    @Test
    void gatewayCorsMustNotUseWildcardHeadersOrWildcardOrigin() throws Exception {
        String yml = Files.readString(repoRoot().resolve("Gateway/src/main/resources/application.yml"));
        assertThat(yml)
                .as("[CRITICAL][GP-13] Gateway CORS must not allow wildcard headers")
                .doesNotContain("allowedHeaders: \"*\"")
                .doesNotContain("allowedHeaders: '*'");
        assertThat(yml)
                .as("[CRITICAL][GP-13] Gateway CORS must not use wildcard origin https://*.alico.com")
                .doesNotContain("https://*.alico.com");
    }

    @Test
    @SuppressWarnings("unchecked")
    void jwtTokenServiceMustEnforceAudienceAndIssuerOnValidation() {
        RedisTemplate<String, JwtTokenService.TokenRecord> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, JwtTokenService.TokenRecord> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            if (key != null && key.startsWith("jti:")) {
                return new JwtTokenService.TokenRecord("tok", Instant.now().plus(1, ChronoUnit.HOURS).getEpochSecond(), 100);
            }
            return null;
        });

        String signingKey = runtimeSigningKey();
        JwtTokenService service = new JwtTokenService(redisTemplate, signingKey, 24, 100, "BankAPI");
        SecretKey key = Keys.hmacShaKeyFor(signingKey.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();

        String tokenWithoutAud = Jwts.builder()
                .setId("jti-no-aud")
                .setSubject("user-1")
                .setIssuer("BankAPI")
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(1, ChronoUnit.HOURS)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();

        String tokenWrongAud = Jwts.builder()
                .setId("jti-wrong-aud")
                .setSubject("user-1")
                .setIssuer("BankAPI")
                .setAudience("wrong-service")
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(1, ChronoUnit.HOURS)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();

        String tokenWrongIss = Jwts.builder()
                .setId("jti-wrong-iss")
                .setSubject("user-1")
                .setIssuer("EvilIssuer")
                .setAudience("loan-payment-api")
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(1, ChronoUnit.HOURS)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();

        assertThat(service.validateToken(tokenWithoutAud))
                .as("[CRITICAL][GP-11] Token without aud claim must be rejected")
                .isFalse();
        assertThat(service.validateToken(tokenWrongAud))
                .as("[CRITICAL][GP-11] Token with mismatched aud claim must be rejected")
                .isFalse();
        assertThat(service.validateToken(tokenWrongIss))
                .as("[CRITICAL][GP-11] Token with mismatched iss claim must be rejected")
                .isFalse();

        String issued = service.getOrCreateToken("user-1", new String[]{"ROLE_USER"});
        assertThat(service.validateToken(issued))
                .as("Token issued by JwtTokenService must include matching aud and iss and validate cleanly")
                .isTrue();
    }

    @Test
    void gherkinFeatureExists() {
        assertThat(repoRoot().resolve("docs/features/lend/adm/12_loanpayment_poc_gp_fix_d_jpa_bian.feature"))
                .exists();
    }
}
