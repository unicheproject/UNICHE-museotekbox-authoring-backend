package com.museotek.box.web.organisation;

import jakarta.validation.constraints.NotBlank;

// Catalogue checks the rest: name at most 200 characters, slug lower-case letters, digits and dashes (2–63), unique.
public record CreateOrganisationRequest(
        @NotBlank String name,
        @NotBlank String slug
) {}
