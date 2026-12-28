package com.codewalnut.auth;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController
@RequestMapping("/api/auth")
public class LoginController {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    public LoginController(UserRepository users, PasswordEncoder passwords, TokenService tokens) {
        this.users=users; this.passwords=passwords; this.tokens=tokens;
    }
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        String username = request.username().trim();
        UserAccount account = users.findById(username).orElse(null);
        if (account == null || !passwords.matches(request.password(), account.passwordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        return new LoginResponse(tokens.issue(account), account.role());
    }
}
