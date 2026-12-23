package com.alico.bankwideservices.service;

import com.alico.bankwideservices.dto.TokenResponseDto;
import com.alico.bankwideservices.entity.oidc.UserEntity;
import com.alico.bankwideservices.exception.OidcException;
import com.alico.bankwideservices.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Authentication service that uses the enhanced token system
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AuthenticationManagementService {

    private final UserRepository userRepository;
    private final TokenManagementService tokenService;
    private final PartyDataManagementService partyService;
    private final PasswordEncoder passwordEncoder;

    /**
     * Authenticate a user and generate a JWT token
     *
     * @param username The username
     * @param password The password
     * @param deviceId Unique device identifier
     * @param deviceType Device type (WEB, MOBILE, etc.)
     * @param ipAddress Client IP address
     * @param clientVersion Client application version
     * @return TokenResponseDto containing token details
     */
    @Transactional
    public TokenResponseDto authenticate(String username,
                                         String password,
                                         String deviceId,
                                         String deviceType,
                                         String ipAddress,
                                         String clientVersion,
                                         String userAgent) {

        // Validate required parameters
        validateRequiredParams(username, password, deviceId, deviceType, ipAddress);

        // Look up the user
        UserEntity user = userRepository.findByPreferredUsername(username)
                .orElseThrow(() -> OidcException.invalidCredentials());

        // Check if account is locked or disabled
        validateAccountStatus(user);

        // Validate password
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            // Increment failed login attempts
            user.setFailedLoginAttempts(user.getFailedLoginAttempts() + 1);

            // Lock account after 5 failed attempts
            if (user.getFailedLoginAttempts() >= 5) {
                user.setLockedUntil(Instant.now().plusSeconds(1800)); // 30 minutes
                userRepository.save(user);
                throw OidcException.accountLocked();
            }

            userRepository.save(user);
            throw OidcException.invalidCredentials();
        }

        // Reset failed login attempts on successful login
        if (user.getFailedLoginAttempts() > 0) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            userRepository.save(user);
        }

        // Check client version compatibility (optional)
        validateClientVersion(clientVersion);

        // Set up requested scopes (customizable based on your application needs)
        Set<String> scopes = determineScopes(user);

        // Record device/party data (out of transaction to avoid rollbacks)
        partyService.recordPartyData(user.getPreferredUsername(), deviceId, deviceType, ipAddress);

        // Generate token with device binding
        return tokenService.createTokenForUser(user, deviceId, deviceType, ipAddress, userAgent, scopes);
    }

    /**
     * Determine appropriate scopes for the user
     */
    private Set<String> determineScopes(UserEntity user) {
        Set<String> scopes = new HashSet<>();

        // Basic scopes
        scopes.add("openid");
        scopes.add("profile");
        scopes.add("email");

        // Add role-based scopes
        Set<String> roleScopes = user.getRoles().stream()
                .map(role -> "role:" + role.getRoleName().toLowerCase())
                .collect(Collectors.toSet());

        scopes.addAll(roleScopes);

        // API access scope
        scopes.add("api");

        return scopes;
    }

    /**
     * Validate required parameters
     */
    private void validateRequiredParams(String username, String password,
                                        String deviceId, String deviceType,
                                        String ipAddress) {
        if (username == null || username.isBlank()) {
            throw OidcException.missingParameter("username");
        }

        if (password == null || password.isBlank()) {
            throw OidcException.missingParameter("password");
        }

        if (deviceId == null || deviceId.isBlank()) {
            throw OidcException.missingParameter("deviceId");
        }

        if (deviceType == null || deviceType.isBlank()) {
            throw OidcException.missingParameter("deviceType");
        }

        if (ipAddress == null || ipAddress.isBlank()) {
            throw OidcException.missingParameter("ipAddress");
        }
    }

    /**
     * Validate account status
     */
    private void validateAccountStatus(UserEntity user) {
        if (user.isKillSwitchEnabled()) {
            throw OidcException.accountDisabled();
        }

        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            throw OidcException.accountLocked();
        }
    }

    /**
     * Check client version compatibility
     */
    private void validateClientVersion(String clientVersion) {
        if (clientVersion == null) {
            return; // Allow null for backward compatibility
        }

        // Example version check logic - in practice, this would check against a minimum supported version
        try {
            String[] versionParts = clientVersion.split("\\.");
            int major = Integer.parseInt(versionParts[0]);

            // Example: Reject any client with major version below 2
            if (major < 2) {
                throw OidcException.unsupportedClientVersion();
            }
        } catch (NumberFormatException e) {
            // Log invalid version format but continue
            log.warn("Invalid client version format: {}", clientVersion);
        }
    }

    /**
     * Revoke all tokens for a user
     */
    @Transactional
    public void revokeAllUserTokens(String username) {
        UserEntity user = userRepository.findByPreferredUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + username));

        tokenService.revokeAllUserTokens(user.getId());
    }

    /**
     * Kill switch all tokens for a user
     */
    @Transactional
    public void killSwitchUser(String username) {
        UserEntity user = userRepository.findByPreferredUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + username));

        // Kill switch all tokens
        tokenService.killSwitchAllUserTokens(user.getId());

        // Mark user account as kill switched
        user.setKillSwitchEnabled(true);
        userRepository.save(user);
    }
}