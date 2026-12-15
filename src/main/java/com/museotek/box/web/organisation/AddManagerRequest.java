package com.museotek.box.web.organisation;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

// An existing platform user's email.
public record AddManagerRequest(
        @NotBlank @Email String email
) {}
