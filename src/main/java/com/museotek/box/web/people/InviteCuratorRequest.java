package com.museotek.box.web.people;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record InviteCuratorRequest(@NotBlank @Email String email) {
}
