package com.learningqa.controller;

import com.learningqa.service.AccountService;
import com.learningqa.service.TokenRevocations;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AccountService accounts;
    private final TokenRevocations revocations;

    public AuthController(AccountService accounts, TokenRevocations revocations) {
        this.accounts = accounts;
        this.revocations = revocations;
    }

    public record Credentials(String username, String password) {
        @Override public String toString() { return "Credentials[redacted]"; }
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountService.User register(@RequestBody Credentials request) {
        return accounts.register(request.username(), request.password());
    }

    @PostMapping("/login")
    public ResponseEntity<AccountService.Login> login(@RequestBody Credentials request) {
        var result = accounts.login(request.username(), request.password());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal Jwt token) {
        revocations.revoke(token);
    }

    @GetMapping("/me")
    public AccountService.User me(Principal user) {
        return accounts.currentUser(Long.parseLong(user.getName()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> failure(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", e.getReason()));
    }
}
