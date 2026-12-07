package com.flowork.flowork.domain.user.controller;

import com.flowork.flowork.domain.user.dto.auth.AuthResponse;
import com.flowork.flowork.domain.user.dto.auth.LoginRequest;
import com.flowork.flowork.domain.user.dto.auth.SignupRequest;
import com.flowork.flowork.domain.user.service.UserService;
import com.flowork.flowork.security.jwt.JwtTokenProvider;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final UserService userService;
    private final JwtTokenProvider jwtTokenProvider;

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
        try {
            // 없는 이메일과 틀린 비밀번호를 같은 401로 응답한다 (계정 존재 여부 노출 방지)
            return ResponseEntity.ok(
                    userService.login(request.getEmail(), request.getPassword(), jwtTokenProvider));
        } catch (IllegalArgumentException e) {
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED) //401
                    .build();
        }
    }
    //Refresh Token으로 Access Token 재발급
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@RequestHeader("Authorization") String bearerToken){
        String refreshToken = bearerToken.replace("Bearer ", "");
        if(!jwtTokenProvider.validateRefreshToken(refreshToken)){
            return ResponseEntity.
                    status(HttpStatus.UNAUTHORIZED)//401
                    .build();
        }
        Long userId = jwtTokenProvider.getUserId(refreshToken);
        String email = jwtTokenProvider.getEmail(refreshToken);

        String newAccessToken = jwtTokenProvider.generateAccessToken(userId, email);
        String newRefreshToken = jwtTokenProvider.generateRefreshToken(userId, email);

        return ResponseEntity.ok(new AuthResponse(newAccessToken, newRefreshToken));
    }

}
