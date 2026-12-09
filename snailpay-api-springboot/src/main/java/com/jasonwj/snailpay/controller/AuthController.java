package com.jasonwj.snailpay.controller;

import com.jasonwj.snailpay.dto.LoginRequest;
import com.jasonwj.snailpay.dto.OnboardingStatusResponse;
import com.jasonwj.snailpay.service.AuthService;
import com.jasonwj.snailpay.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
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
    public Mono<OnboardingStatusResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest http,
            HttpServletResponse response
    ) {
        return authService.login(
                request,
                http.getHeader("X-Forwarded-For"),
                http.getHeader(HttpHeaders.USER_AGENT),
                response
        );
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> logout(
            HttpServletRequest http,
            HttpServletResponse response
    ) {
        sessionService.clearCookie(response);

        return Mono.justOrEmpty(
                        sessionService.extractToken(extractHeaders(http))
                )
                .flatMap(sessionService::revoke);
    }

    private HttpHeaders extractHeaders(HttpServletRequest request) {
        HttpHeaders headers = new HttpHeaders();

        java.util.Collections.list(request.getHeaderNames())
                .forEach(name -> headers.put(
                        name,
                        java.util.Collections.list(request.getHeaders(name))
                ));

        return headers;
    }
}