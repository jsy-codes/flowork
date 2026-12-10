package com.flowork.flowork.domain.user.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;

@Getter
public class SignupRequest {
    // 멘션 파싱 규칙(@\w+)과 맞춘다: 영문·숫자·밑줄 2~20자
    @NotBlank
    @Pattern(regexp = "^\\w{2,20}$", message = "username은 영문, 숫자, 밑줄 2~20자여야 합니다.")
    private String username;
    @Email @NotBlank
    private String email;
    @NotBlank
    @Size(min = 8, max = 64, message = "비밀번호는 8~64자여야 합니다.")
    private String password;

}
