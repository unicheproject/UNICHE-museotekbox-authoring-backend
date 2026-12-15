package com.museotek.box.web.organisation;

import com.museotek.box.application.organisation.OrganisationImageUseCases;
import com.museotek.box.application.organisation.OrganisationManagersUseCases;
import com.museotek.box.application.organisation.OrganisationViews;
import com.museotek.box.infrastructure.catalogue.CatalogueImage;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/** An organisation's managers and logo, both kept by Catalogue. */
@RestController
@RequestMapping("/api/v1/organisations/{orgId}")
public class OrganisationBrandingController {

    private final OrganisationManagersUseCases managersUseCases;
    private final OrganisationImageUseCases imageUseCases;
    private final OrganisationViews organisationViews;

    public OrganisationBrandingController(OrganisationManagersUseCases managersUseCases,
                                          OrganisationImageUseCases imageUseCases,
                                          OrganisationViews organisationViews) {
        this.managersUseCases = managersUseCases;
        this.imageUseCases = imageUseCases;
        this.organisationViews = organisationViews;
    }

    /** Managers and platform admins. An existing platform user only (404 otherwise). 201. */
    @PostMapping("/managers")
    public ResponseEntity<ManagerResponse> addManager(@PathVariable UUID orgId,
                                                      @Valid @RequestBody AddManagerRequest request) {
        ManagerResponse added = ManagerResponse.from(managersUseCases.add(orgId, request.email()));
        return ResponseEntity.status(HttpStatus.CREATED).body(added);
    }

    /** Managers and platform admins. userId is the one the members list gives for a manager. 204. */
    @DeleteMapping("/managers/{userId}")
    public ResponseEntity<Void> removeManager(@PathVariable UUID orgId, @PathVariable UUID userId) {
        managersUseCases.remove(orgId, userId);
        return ResponseEntity.noContent().build();
    }

    /** The logo's bytes. 404 if there is none. Needs the bearer token, so fetch it, then show it from a blob URL. */
    @GetMapping("/image")
    public ResponseEntity<byte[]> getImage(@PathVariable UUID orgId) {
        CatalogueImage image = imageUseCases.get(orgId);
        MediaType type = image.contentType() == null
                ? MediaType.APPLICATION_OCTET_STREAM
                : MediaType.parseMediaType(image.contentType());
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.noCache().cachePrivate())
                .body(image.bytes());
    }

    /** Managers and platform admins. Multipart field 'file': PNG, JPEG or WebP, at most 2 MB. Returns the organisation. */
    @PostMapping("/image")
    public OrganisationResponse setImage(@PathVariable UUID orgId, @RequestParam("file") MultipartFile file)
            throws IOException {
        var updated = imageUseCases.set(orgId, file.getBytes(), file.getOriginalFilename(), file.getContentType());
        return OrganisationResponse.from(organisationViews.of(updated));
    }

    /** Managers and platform admins. 204. */
    @DeleteMapping("/image")
    public ResponseEntity<Void> removeImage(@PathVariable UUID orgId) {
        imageUseCases.remove(orgId);
        return ResponseEntity.noContent().build();
    }
}
