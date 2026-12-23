package com.alico.gateway;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ephemeral RSA-2048 JWKS HTTP server and RS256 token minter for Keycloak OAuth 2.1 tests.
 */
public final class RsaJwksTestHelper {

    private final RSAKey rsaKey;
    private final HttpServer jwksServer;

    public RsaJwksTestHelper() throws Exception {
        this.rsaKey = new RSAKeyGenerator(2048)
                .keyID("keycloak-test-kid")
                .generate();
        String jwksJson = new JWKSet(rsaKey.toPublicJWK()).toString();
        this.jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.jwksServer.createContext("/realms/loanpayment/protocol/openid-connect/certs", exchange -> {
            byte[] bytes = jwksJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        this.jwksServer.start();
    }

    public String jwkSetUri() {
        return "http://127.0.0.1:" + jwksServer.getAddress().getPort()
                + "/realms/loanpayment/protocol/openid-connect/certs";
    }

    public String issuerUri() {
        return "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/realms/loanpayment";
    }

    public String signToken(String subject, List<String> roles) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .jwtID(UUID.randomUUID().toString())
                .subject(subject)
                .issuer(issuerUri())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("azp", "loanpayment-gateway")
                .claim("realm_access", Map.of("roles", roles))
                .claim("roles", roles)
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey.getKeyID()).build(),
                claims);
        jwt.sign(new RSASSASigner(rsaKey));
        return jwt.serialize();
    }

    public void close() {
        jwksServer.stop(0);
    }
}
