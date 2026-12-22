package com.museotek.box.web.people;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ChangeRoleRequest(
        @NotBlank @Pattern(regexp = "MANAGER|MEMBER", message = "must be MANAGER or MEMBER") String role
) {
}
