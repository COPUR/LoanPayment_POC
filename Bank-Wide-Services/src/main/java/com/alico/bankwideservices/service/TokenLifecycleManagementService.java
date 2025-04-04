package com.alico.bankwideservices.service;

import com.alico.bankwideservices.entity.oidc.OidcTokenEntity;
import com.alico.bankwideservices.repository.TokenRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class TokenLifecycleManagementService {

    private final TokenRepository tokenRepo;

    public TokenLifecycleManagementService(TokenRepository tokenRepo) {
        this.tokenRepo = tokenRepo;
    }

    public Optional<OidcTokenEntity> findToken(String tokenId) {
        return tokenRepo.findByTokenId(tokenId);
    }

    public boolean decrementQuota(String tokenId) {
        Optional<OidcTokenEntity> opt = tokenRepo.findByTokenId(tokenId);
        if (opt.isPresent()) {
            OidcTokenEntity tok = opt.get();
            if (Boolean.TRUE.equals(tok.getKillSwitch())) {
                return false;
            }
            if (tok.getQuota() > 0) {
                tok.setQuota(tok.getQuota() - 1);
                tok.setLastUsedAt(LocalDateTime.now());
                tokenRepo.save(tok);
                return true;
            }
            return false;
        }
        return false;
    }

    public void killSwitchToken(String tokenId) {
        Optional<OidcTokenEntity> opt = tokenRepo.findByTokenId(tokenId);
        opt.ifPresent(tok -> {
            tok.setKillSwitch(true);
            tokenRepo.save(tok);
        });
    }

    public void killSwitchUserTokens(String username) {
        // find all tokens for that user, set killSwitch=true
        var allTokens = tokenRepo.findAll();
        for (OidcTokenEntity t : allTokens) {
            if (username.equals(t.getUsername())) {
                t.setKillSwitch(true);
                tokenRepo.save(t);
            }
        }
    }
}