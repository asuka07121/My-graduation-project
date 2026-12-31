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

    public record Credentials(String username, String password, String role) {
        @Override public String toString() { return "Credentials[redacted]"; }
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody Credentials request,
                                      @RequestParam(defaultValue = "false") boolean withRecoveryCode) {
        var registration = accounts.register(request.username(), request.password(), withRecoveryCode);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(withRecoveryCode ? registration :
                        new AccountService.User(registration.id(), registration.username()));
    }

    public record PasswordChange(String currentPassword, String newPassword) {
        @Override public String toString() { return "PasswordChange[redacted]"; }
    }

    public record Reset(String username, String recoveryCode, String newPassword) {
        @Override public String toString() { return "Reset[redacted]"; }
    }

    public record RecoveryCode(String recoveryCode) {
        @Override public String toString() { return "RecoveryCode[redacted]"; }
    }

    private ResponseEntity<RecoveryCode> codeResponse(String code) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new RecoveryCode(code));
    }

    @PostMapping("/recovery-code")
    public ResponseEntity<RecoveryCode> issue(Principal principal, @RequestBody PasswordChange request) {
        return codeResponse(accounts.issueRecoveryCode(Long.parseLong(principal.getName()), request.currentPassword()));
    }

    @PostMapping("/change-password")
    public ResponseEntity<RecoveryCode> change(Principal principal, @RequestBody PasswordChange request) {
        return codeResponse(accounts.changePassword(Long.parseLong(principal.getName()),
                request.currentPassword(), request.newPassword()));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<RecoveryCode> reset(@RequestBody Reset request) {
        return codeResponse(accounts.resetPassword(request.username(), request.recoveryCode(), request.newPassword()));
    }

    @PostMapping("/login")
    public ResponseEntity<AccountService.Login> login(@RequestBody Credentials request) {
        var result = accounts.login(request.username(), request.password());
        if (request.role() != null && !request.role().equals(result.user().role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "账号与所选身份不符，请切换登录身份");
        }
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
