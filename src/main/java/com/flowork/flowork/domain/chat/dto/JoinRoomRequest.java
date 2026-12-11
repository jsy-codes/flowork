package com.flowork.flowork.domain.chat.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;

@Getter
public class JoinRoomRequest {
    @NotBlank
    private String inviteCode;
}
