package com.museotek.box.web.organisation;

import jakarta.validation.constraints.NotBlank;

// Only the name: the slug is fixed, and status changes through delete and restore.
public record RenameOrganisationRequest(
        @NotBlank String name
) {}
