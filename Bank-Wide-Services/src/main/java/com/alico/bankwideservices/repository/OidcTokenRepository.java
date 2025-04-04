package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.entity.oidc.OidcTokenEntity;
import com.alico.bankwideservices.entity.oidc.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Repository for managing token entities with combined OIDC and API security capabilities
 */
public interface OidcTokenRepository extends JpaRepository<OidcTokenEntity, Long> {
    
    // Basic finders
    Optional<OidcTokenEntity> findByTokenId(String tokenId);
    
    Optional<OidcTokenEntity> findByAccessTokenHash(String accessTokenHash);
    
    Optional<OidcTokenEntity> findByRefreshTokenHash(String refreshTokenHash);
    
    // Legacy compatibility
    Optional<OidcTokenEntity> findByAccessToken(String accessToken);
    
    Optional<OidcTokenEntity> findByRefreshToken(String refreshToken);
    
    // User-related queries
    List<OidcTokenEntity> findByUserAndRevokedFalse(UserEntity user);
    
    @Query("SELECT t FROM OidcTokenEntity t WHERE t.user.sub = :userSub AND t.revoked = false")
    List<OidcTokenEntity> findActiveTokensByUserSub(@Param("userSub") String userSub);
    
    // Device-related queries
    @Query("SELECT t FROM OidcTokenEntity t WHERE t.user.id = :userId AND t.deviceId = :deviceId AND t.revoked = false")
    List<OidcTokenEntity> findActiveTokensByUserAndDevice(
        @Param("userId") Long userId, 
        @Param("deviceId") String deviceId
    );
    
    // Security-related queries
    @Query("SELECT COUNT(t) FROM OidcTokenEntity t WHERE t.ipAddress = :ipAddress AND t.issuedAt > :since")
    long countTokensIssuedFromIpSince(
        @Param("ipAddress") String ipAddress, 
        @Param("since") Instant since
    );
    
    // Token revocation
    @Modifying
    @Query("UPDATE OidcTokenEntity t SET t.revoked = true WHERE t.user.id = :userId")
    int revokeAllUserTokens(@Param("userId") Long userId);
    
    @Modifying
    @Query("UPDATE OidcTokenEntity t SET t.revoked = true WHERE t.tokenId = :tokenId")
    int revokeToken(@Param("tokenId") String tokenId);
    
    @Modifying
    @Query("UPDATE OidcTokenEntity t SET t.killSwitch = true WHERE t.user.id = :userId")
    int killSwitchAllUserTokens(@Param("userId") Long userId);
    
    // Quota management
    @Modifying
    @Query("UPDATE OidcTokenEntity t SET t.quota = t.quota - 1, t.lastUsedAt = CURRENT_TIMESTAMP WHERE t.tokenId = :tokenId AND t.quota > 0")
    int decrementQuota(@Param("tokenId") String tokenId);
    
    @Query("SELECT t.quota FROM OidcTokenEntity t WHERE t.tokenId = :tokenId")
    Optional<Integer> getQuotaRemaining(@Param("tokenId") String tokenId);
    
    // Cleanup queries
    @Modifying
    @Query("DELETE FROM OidcTokenEntity t WHERE t.accessTokenExpiresAt < :now AND (t.refreshTokenExpiresAt IS NULL OR t.refreshTokenExpiresAt < :now)")
    int deleteExpiredTokens(@Param("now") Instant now);
}