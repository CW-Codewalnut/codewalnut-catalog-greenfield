package com.codewalnut.auth;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginControllerTest {
    @Mock UserRepository users;
    @Mock PasswordEncoder passwords;
    @Mock TokenService tokens;
    @InjectMocks LoginController controller;

    @Test
    void unknownUserReturnsGenericUnauthorized() {
        when(users.findById("nobody")).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> controller.login(new LoginRequest("nobody", "wrong")));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        assertEquals("Invalid username or password", exception.getReason());
    }

    @Test
    void wrongPasswordReturnsGenericUnauthorized() {
        var account = new UserAccount("viewer", "encoded", "VIEWER");
        when(users.findById("viewer")).thenReturn(Optional.of(account));
        when(passwords.matches("wrong", "encoded")).thenReturn(false);

        var exception = assertThrows(ResponseStatusException.class,
            () -> controller.login(new LoginRequest("viewer", "wrong")));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        assertEquals("Invalid username or password", exception.getReason());
    }

    @Test
    void validCredentialsReturnIssuedTokenAndStoredRole() {
        var account = new UserAccount("viewer", "encoded", "VIEWER");
        when(users.findById("viewer")).thenReturn(Optional.of(account));
        when(passwords.matches("ViewerDemo123!", "encoded")).thenReturn(true);
        when(tokens.issue(account)).thenReturn("signed-token");

        var response = controller.login(
            new LoginRequest("viewer", "ViewerDemo123!"));

        assertEquals("signed-token", response.accessToken());
        assertEquals("VIEWER", response.role());
    }
}
