package com.flowork.flowork.domain.user.controller;

import com.flowork.flowork.domain.user.dto.auth.AuthResponse;
import com.flowork.flowork.domain.user.dto.auth.LoginRequest;
import com.flowork.flowork.domain.user.dto.auth.SignupRequest;
import com.flowork.flowork.domain.user.entity.User;
import com.flowork.flowork.domain.user.service.AuthTokenService;
import com.flowork.flowork.domain.user.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private static final String BEARER = "Bearer ";

    private final UserService userService;
    private final AuthTokenService authTokenService;

    //register
    @PostMapping("/signup")
    public ResponseEntity<Void> signUp(@Valid @RequestBody SignupRequest request){
        userService.register(request.getUsername(), request.getEmail(), request.getPassword());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .build();
    }

    @PostMapping("/login") //login ==> providing access + refresh token
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request){
        User user;
        try {
            user = userService.authenticate(request.getEmail(), request.getPassword());
        } catch (IllegalArgumentException e) {
            // 없는 이메일과 틀린 비밀번호를 같은 401로 응답한다 (계정 존재 여부 노출 방지)
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(authTokenService.issue(user.getId(), user.getEmail()));
    }

    /** Refresh Token 회전: 새 토큰 쌍을 주고 쓴 토큰은 폐기한다. 이미 쓴 토큰이면 401 + 전체 폐기 */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @RequestHeader(value = "Authorization", required = false) String bearerToken){
        return authTokenService.rotate(stripBearer(bearerToken))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }

    /** 로그아웃: Refresh Token 폐기. 이미 만료·폐기된 토큰이어도 204 */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader(value = "Authorization", required = false) String bearerToken){
        authTokenService.logout(stripBearer(bearerToken));
        return ResponseEntity.noContent().build();
    }

    private static String stripBearer(String header) {
        return (header != null && header.startsWith(BEARER)) ? header.substring(BEARER.length()) : "";
    }
}
