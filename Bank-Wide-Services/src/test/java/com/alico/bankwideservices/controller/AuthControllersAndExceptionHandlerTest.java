package com.alico.bankwideservices.controller;

import com.alico.bankwideservices.dto.TokenResponseDto;
import com.alico.bankwideservices.exception.AuthorizationException;
import com.alico.bankwideservices.exception.GlobalExceptionHandler;
import com.alico.bankwideservices.exception.OidcException;
import com.alico.bankwideservices.service.AuthenticationManagementService;
import com.alico.bankwideservices.service.AuthorizationService;
import com.alico.bankwideservices.service.TokenManagementService;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllersAndExceptionHandlerTest {

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authAndAuthorizationControllersHandleLoginRefreshRevokeAndAdminCheck() throws Exception {
        AuthenticationManagementService authSvc = mock(AuthenticationManagementService.class);
        TokenManagementService tokenSvc = mock(TokenManagementService.class);
        AuthorizationService authzSvc = mock(AuthorizationService.class);

        AuthController authController = new AuthController(authSvc, tokenSvc);
        AuthorizationController authzController = new AuthorizationController(authzSvc);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(authController, authzController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        when(authSvc.authenticate(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(TokenResponseDto.builder().accessToken("jwt-1").tokenType("Bearer").build());
        when(tokenSvc.refreshToken(any(), any(), any()))
                .thenReturn(TokenResponseDto.builder().accessToken("jwt-2").tokenType("Bearer").build());

        mockMvc.perform(post("/auth/v1/login")
                        .header("username", "alice")
                        .header("password", "secret")
                        .header("deviceId", "dev-1")
                        .header("deviceType", "WEB"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-1"));

        mockMvc.perform(post("/auth/v1/refresh")
                        .header("refreshToken", "ref-1")
                        .header("deviceId", "dev-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-2"));

        mockMvc.perform(post("/auth/v1/revoke")
                        .header("token", "jwt-1"))
                .andExpect(status().isNoContent());
        verify(tokenSvc).revokeToken("jwt-1");

        // Missing header -> 400 OAuthErrorResponse
        mockMvc.perform(post("/auth/v1/revoke"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));

        // Non-admin caller -> 403
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user", "pw", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        mockMvc.perform(post("/authorization/v1/api-resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"httpMethod\":\"GET\",\"path\":\"/loan\",\"roleNames\":[\"ROLE_USER\"]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("insufficient_scope"));

        // Admin caller -> 200
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", "pw", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        mockMvc.perform(post("/authorization/v1/api-resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"httpMethod\":\"GET\",\"path\":\"/loan\",\"roleNames\":[\"ROLE_USER\"]}"))
                .andExpect(status().isOk());
        verify(authzSvc).registerApiResource(any());
    }

    @Test
    void globalExceptionHandlerAndFactoriesCoverAllOAuthErrorMappings() throws Exception {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ServletWebRequest req = new ServletWebRequest(new MockHttpServletRequest("POST", "/auth/v1/login"));

        assertThat(handler.handleBadCredentialsException(new BadCredentialsException("bad"), req).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(handler.handleUsernameNotFoundException(new UsernameNotFoundException("no"), req).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(handler.handleDisabledException(new DisabledException("dis"), req).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(handler.handleLockedException(new LockedException("lck"), req).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(handler.handleOidcException(OidcException.invalidScope("s"), req).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(handler.handleAuthorizationException(AuthorizationException.resourceNotFound("r"), req).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(handler.handleAccessDeniedException(new AccessDeniedException("no"), req).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(handler.handleConstraintViolationException(new ConstraintViolationException(Set.of()), req).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(handler.handleGlobalException(new RuntimeException("boom"), req).getStatusCode())
                .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);

        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "req");
        binding.addError(new FieldError("req", "field", "must not be blank"));
        var methodParam = new org.springframework.core.MethodParameter(
                AuthControllersAndExceptionHandlerTest.class.getDeclaredMethod("dummyMethod", String.class), 0);
        assertThat(handler.handleValidationExceptions(new MethodArgumentNotValidException(methodParam, binding), req).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // Verify additional OidcException & AuthorizationException factory error codes
        assertThat(OidcException.invalidClient().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(OidcException.insufficientPermissions().getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(OidcException.unregisteredDevice().getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(AuthorizationException.resourceAlreadyExists("x").getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(AuthorizationException.invalidPermission().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @SuppressWarnings("unused")
    private void dummyMethod(String s) {}
}
