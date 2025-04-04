package com.alico.bankwideservices.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

/**
 * DTO containing the token response as per OAuth2/OIDC standards
 */
@Getter
@Setter
@Builder
public class TokenResponseDto {
    private String accessToken;
    private String tokenType;
    private long expiresIn;
    private long issuedAt;
    private String refreshToken;
    private String scope;
    private String idToken;
}