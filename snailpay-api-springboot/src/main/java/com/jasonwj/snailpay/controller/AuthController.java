package com.jasonwj.snailpay.controller;

import com.jasonwj.snailpay.dto.LoginRequest;
import com.jasonwj.snailpay.dto.OnboardingStatusResponse;
import com.jasonwj.snailpay.service.AuthService;
import com.jasonwj.snailpay.service.SessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final SessionService sessionService;

    @PostMapping("/login")
    public Mono<OnboardingStatusResponse> login(@Valid @RequestBody LoginRequest request,
                                                ServerHttpRequest http,
                                                ServerHttpResponse response) {
        HttpHeaders headers = http.getHeaders();
        return authService.login(request,
                headers.getFirst("X-Forwarded-For"),
                headers.getFirst(HttpHeaders.USER_AGENT),
                response);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> logout(ServerHttpRequest http, ServerHttpResponse response) {
        sessionService.clearCookie(response);
        return Mono.justOrEmpty(sessionService.extractToken(http.getHeaders()))
                .flatMap(sessionService::revoke);
    }
}