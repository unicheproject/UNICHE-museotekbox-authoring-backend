package com.museotek.box.web.error;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.application.orgaccess.OrgManagerRequiredException;
import com.museotek.box.domain.box.BoxNotFoundException;
import com.museotek.box.domain.box.DuplicateSerialNumberException;
import com.museotek.box.domain.box.ExperienceNotReadyException;
import com.museotek.box.domain.box.ProjectNotInBoxOrgException;
import com.museotek.box.domain.box.StartCardInUseException;
import com.museotek.box.domain.organisation.OrganisationHasBoxesException;
import com.museotek.box.domain.cardset.CardSetNameTakenException;
import com.museotek.box.domain.cardset.CardSetNotFoundException;
import com.museotek.box.domain.cardset.InvalidCardSetException;
import com.museotek.box.domain.collection.CollectionNameTakenException;
import com.museotek.box.domain.collection.CollectionNotFoundException;
import com.museotek.box.domain.collection.InvalidCollectionException;
import com.museotek.box.domain.comment.CommentDeleteForbiddenException;
import com.museotek.box.domain.comment.CommentHasRepliesException;
import com.museotek.box.domain.comment.CommentNotFoundException;
import com.museotek.box.domain.comment.InvalidCommentException;
import com.museotek.box.domain.display.DisplaySessionNotFoundException;
import com.museotek.box.domain.display.InvalidMediaLinkException;
import com.museotek.box.domain.experience.ExperienceValidationException;
import com.museotek.box.domain.media.InvalidMediaNameException;
import com.museotek.box.domain.media.InvalidMediaUploadException;
import com.museotek.box.domain.media.MediaInUseException;
import com.museotek.box.domain.media.MediaNotFoundException;
import com.museotek.box.domain.media.MediaTooLargeException;
import com.museotek.box.domain.media.UnsupportedMediaFileException;
import com.museotek.box.domain.order.InvalidOrderException;
import com.museotek.box.domain.order.OrderNotFoundException;
import com.museotek.box.domain.order.OrderNotPendingException;
import com.museotek.box.domain.publish.ExperienceNotPublishedException;
import com.museotek.box.domain.publish.UnpublishedExperienceNotAssignableException;
import com.museotek.box.domain.scanobject.DuplicateRfidTagException;
import com.museotek.box.domain.scanobject.InvalidScanObjectException;
import com.museotek.box.domain.scanobject.ScanObjectNotFoundException;
import com.museotek.box.domain.template.ExperienceTemplateNotFoundException;
import com.museotek.box.domain.template.InvalidTemplateException;
import com.museotek.box.domain.template.TemplateNotEditableException;
import com.museotek.box.infrastructure.catalogue.CatalogueBadResponseException;
import com.museotek.box.infrastructure.catalogue.CatalogueConflictException;
import com.museotek.box.infrastructure.catalogue.CatalogueForbiddenException;
import com.museotek.box.infrastructure.catalogue.CatalogueNotFoundException;
import com.museotek.box.infrastructure.catalogue.CatalogueTimeoutException;
import com.museotek.box.infrastructure.catalogue.CatalogueUnavailableException;
import com.museotek.box.infrastructure.catalogue.CatalogueUnprocessableException;
import com.museotek.box.infrastructure.logging.CorrelationIdFilter;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(CatalogueNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleNotFound(CatalogueNotFoundException e) {
        // The Catalogue exceptions name the Catalogue call that failed: useful in the log, but
        // the internal API layout is not for the client, so the client gets a fixed text.
        log.info("Not found: {}", e.getMessage());
        return new ErrorEnvelope("NOT_FOUND", "The resource does not exist or you have no access to it", List.of(), requestId());
    }

    @ExceptionHandler(BoxNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleBoxNotFound(BoxNotFoundException e) {
        return new ErrorEnvelope("BOX_NOT_FOUND", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(DuplicateSerialNumberException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleDuplicateSerialNumber(DuplicateSerialNumberException e) {
        return new ErrorEnvelope("DUPLICATE_SERIAL_NUMBER", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(ProjectNotInBoxOrgException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorEnvelope handleProjectNotInBoxOrg(ProjectNotInBoxOrgException e) {
        return new ErrorEnvelope("PROJECT_NOT_IN_BOX_ORG", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(ExperienceNotReadyException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorEnvelope handleExperienceNotReady(ExperienceNotReadyException e) {
        return new ErrorEnvelope("EXPERIENCE_NOT_READY", e.getMessage(), e.getGaps(), requestId());
    }

    @ExceptionHandler(OrganisationHasBoxesException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleOrganisationHasBoxes(OrganisationHasBoxesException e) {
        return new ErrorEnvelope("ORGANISATION_HAS_BOXES", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(StartCardInUseException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleStartCardInUse(StartCardInUseException e) {
        return new ErrorEnvelope("START_CARD_IN_USE", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(ExperienceNotPublishedException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleExperienceNotPublished(ExperienceNotPublishedException e) {
        return new ErrorEnvelope("EXPERIENCE_NOT_PUBLISHED", e.getMessage(), List.of(), requestId());
    }

    // The more specific handler wins over the 404 one above.
    @ExceptionHandler(UnpublishedExperienceNotAssignableException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorEnvelope handleUnpublishedNotAssignable(UnpublishedExperienceNotAssignableException e) {
        return new ErrorEnvelope("EXPERIENCE_NOT_PUBLISHED", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(CommentNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleCommentNotFound(CommentNotFoundException e) {
        return new ErrorEnvelope("COMMENT_NOT_FOUND", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(InvalidCommentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleInvalidComment(InvalidCommentException e) {
        return new ErrorEnvelope("INVALID_COMMENT", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(CommentHasRepliesException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleCommentHasReplies(CommentHasRepliesException e) {
        return new ErrorEnvelope("COMMENT_HAS_REPLIES", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(CommentDeleteForbiddenException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorEnvelope handleCommentDeleteForbidden(CommentDeleteForbiddenException e) {
        log.warn("Forbidden: {}", e.getMessage());
        return new ErrorEnvelope("FORBIDDEN", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(MediaInUseException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleMediaInUse(MediaInUseException e) {
        return new ErrorEnvelope("MEDIA_IN_USE", e.getMessage(), List.of(), requestId());
    }

    // 403, not 401: the display's token may be fine; only this link is wrong, expired or of a revoked display.
    @ExceptionHandler(InvalidMediaLinkException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorEnvelope handleInvalidMediaLink(InvalidMediaLinkException e) {
        return new ErrorEnvelope("MEDIA_LINK_INVALID", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(DisplaySessionNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleDisplaySessionNotFound(DisplaySessionNotFoundException e) {
        return new ErrorEnvelope("DISPLAY_SESSION_NOT_FOUND", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(MediaNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleMediaNotFound(MediaNotFoundException e) {
        return new ErrorEnvelope("MEDIA_NOT_FOUND", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(InvalidMediaNameException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleInvalidMediaName(InvalidMediaNameException e) {
        return new ErrorEnvelope("INVALID_MEDIA_NAME", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler({InvalidMediaUploadException.class, MissingServletRequestPartException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleInvalidMediaUpload(Exception e) {
        String message = e instanceof MissingServletRequestPartException
                ? "The upload needs the file in a multipart field named 'file'"
                : e.getMessage();
        return new ErrorEnvelope("INVALID_UPLOAD", message, List.of(), requestId());
    }

    // Spring's own limit (spring.servlet.multipart.*), hit before our per-kind check can run.
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public ErrorEnvelope handleMaxUploadSizeExceeded(MaxUploadSizeExceededException e) {
        return new ErrorEnvelope("MEDIA_TOO_LARGE", "The file is larger than the server accepts", List.of(), requestId());
    }

    // Not multipart at all, or a broken multipart body.
    @ExceptionHandler(MultipartException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleMultipart(MultipartException e) {
        return new ErrorEnvelope("INVALID_UPLOAD", "The request is not a valid multipart/form-data upload", List.of(), requestId());
    }

    @ExceptionHandler(MediaTooLargeException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public ErrorEnvelope handleMediaTooLarge(MediaTooLargeException e) {
        return new ErrorEnvelope("MEDIA_TOO_LARGE", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(UnsupportedMediaFileException.class)
    @ResponseStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    public ErrorEnvelope handleUnsupportedMediaFile(UnsupportedMediaFileException e) {
        return new ErrorEnvelope("UNSUPPORTED_MEDIA_TYPE", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(ExperienceTemplateNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleTemplateNotFound(ExperienceTemplateNotFoundException e) {
        return new ErrorEnvelope("TEMPLATE_NOT_FOUND", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(InvalidTemplateException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleInvalidTemplate(InvalidTemplateException e) {
        return new ErrorEnvelope("INVALID_TEMPLATE", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(TemplateNotEditableException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorEnvelope handleTemplateNotEditable(TemplateNotEditableException e) {
        return new ErrorEnvelope("TEMPLATE_NOT_EDITABLE", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(ScanObjectNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleScanObjectNotFound(ScanObjectNotFoundException e) {
        return new ErrorEnvelope("SCAN_OBJECT_NOT_FOUND", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(DuplicateRfidTagException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleDuplicateRfidTag(DuplicateRfidTagException e) {
        return new ErrorEnvelope("DUPLICATE_RFID_TAG", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(OrderNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleOrderNotFound(OrderNotFoundException e) {
        return new ErrorEnvelope("ORDER_NOT_FOUND", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(OrderNotPendingException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleOrderNotPending(OrderNotPendingException e) {
        return new ErrorEnvelope("ORDER_NOT_PENDING", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(InvalidOrderException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleInvalidOrder(InvalidOrderException e) {
        return new ErrorEnvelope("INVALID_ORDER", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(CardSetNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleCardSetNotFound(CardSetNotFoundException e) {
        return new ErrorEnvelope("SET_NOT_FOUND", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(CardSetNameTakenException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleCardSetNameTaken(CardSetNameTakenException e) {
        return new ErrorEnvelope("SET_NAME_TAKEN", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(InvalidCardSetException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleInvalidCardSet(InvalidCardSetException e) {
        return new ErrorEnvelope("INVALID_SET", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(CollectionNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleCollectionNotFound(CollectionNotFoundException e) {
        return new ErrorEnvelope("COLLECTION_NOT_FOUND", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(CollectionNameTakenException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleCollectionNameTaken(CollectionNameTakenException e) {
        return new ErrorEnvelope("COLLECTION_NAME_TAKEN", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(InvalidScanObjectException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleInvalidScanObject(InvalidScanObjectException e) {
        return new ErrorEnvelope("INVALID_SCAN_OBJECT", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(InvalidCollectionException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleInvalidCollection(InvalidCollectionException e) {
        return new ErrorEnvelope("INVALID_COLLECTION", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(CatalogueForbiddenException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorEnvelope handleForbidden(CatalogueForbiddenException e) {
        // Unlike 404/400 (expected, routine traffic), 403 is worth a security-audit trail.
        log.warn("Forbidden: {}", e.getMessage());
        return new ErrorEnvelope("FORBIDDEN", "You do not have access to this resource", List.of(), requestId());
    }

    @ExceptionHandler(PlatformAdminRequiredException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorEnvelope handlePlatformAdminRequired(PlatformAdminRequiredException e) {
        log.warn("Forbidden: {}", e.getMessage());
        return new ErrorEnvelope("FORBIDDEN", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(OrgManagerRequiredException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorEnvelope handleOrgManagerRequired(OrgManagerRequiredException e) {
        log.warn("Forbidden: {}", e.getMessage());
        return new ErrorEnvelope("FORBIDDEN", e.getMessage(), List.of(), requestId());
    }

    @ExceptionHandler(CatalogueConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorEnvelope handleConflict(CatalogueConflictException e) {
        log.info("Conflict: {}", e.getMessage());
        return new ErrorEnvelope("CONFLICT", "The UNICHE Catalogue reported a conflict with the current state", List.of(), requestId());
    }

    @ExceptionHandler(CatalogueUnprocessableException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorEnvelope handleUnprocessable(CatalogueUnprocessableException e) {
        log.info("Catalogue validation failed: {}", e.getMessage());
        return new ErrorEnvelope("UPSTREAM_VALIDATION_ERROR", "The UNICHE Catalogue rejected the request as invalid", List.of(), requestId());
    }

    @ExceptionHandler(CatalogueTimeoutException.class)
    @ResponseStatus(HttpStatus.GATEWAY_TIMEOUT)
    public ErrorEnvelope handleTimeout(CatalogueTimeoutException e) {
        log.error("Catalogue timed out", e);
        return new ErrorEnvelope("UPSTREAM_TIMEOUT", "The UNICHE Catalogue did not respond in time.", List.of(), requestId());
    }

    @ExceptionHandler(CatalogueUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ErrorEnvelope handleUnavailable(CatalogueUnavailableException e) {
        log.error("Catalogue unavailable, authorisation cannot be verified", e);
        return new ErrorEnvelope("UPSTREAM_UNAVAILABLE", "The UNICHE Catalogue is unavailable, so access cannot be verified.", List.of(), requestId());
    }

    @ExceptionHandler(CatalogueBadResponseException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public ErrorEnvelope handleBadResponse(CatalogueBadResponseException e) {
        log.error("Catalogue returned an unexpected response: {}", e.getMessage());
        return new ErrorEnvelope("UPSTREAM_INVALID_RESPONSE", "The UNICHE Catalogue returned a response this backend cannot use.", List.of(), requestId());
    }

    @ExceptionHandler(ExperienceValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleExperienceValidation(ExperienceValidationException e) {
        return new ErrorEnvelope("VALIDATION_ERROR", "Invalid experience document", e.getErrors(), requestId());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleValidation(MethodArgumentNotValidException e) {
        List<String> details = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .toList();
        return new ErrorEnvelope("VALIDATION_ERROR", "Invalid request", details, requestId());
    }

    // A request body that isn't valid JSON, isn't valid UTF-8, or can't be read into the expected
    // shape (e.g. a string where an object is expected). Never echoes the body: only where the
    // parser stopped, when it knows, so the client can find the problem.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleNotReadable(HttpMessageNotReadableException e) {
        String message = "The request body is not valid JSON or doesn't have the expected shape";
        if (e.getCause() instanceof JsonProcessingException parseError && parseError.getLocation() != null) {
            message += " (at line " + parseError.getLocation().getLineNr()
                    + ", column " + parseError.getLocation().getColumnNr() + ")";
        }
        return new ErrorEnvelope("MALFORMED_REQUEST", message, List.of(), requestId());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        // Don't echo the rejected value back (same rationale as handleValidation above).
        String expectedType;
        if (e.getRequiredType() != null) {
            expectedType = e.getRequiredType().getSimpleName();
        } else {
            expectedType = "a different type";
        }
        String message = "Invalid value for parameter '" + e.getName() + "': expected " + expectedType;
        return new ErrorEnvelope("INVALID_PARAMETER", message, List.of(), requestId());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorEnvelope handleNoResourceFound(NoResourceFoundException e) {
        // Without this, an unmapped route (typo, method the path doesn't support, an endpoint
        // that isn't built yet) falls through to handleUnexpected below and 500s instead of the
        // clean 404 Spring itself intends for this exception.
        return new ErrorEnvelope("NOT_FOUND", "No endpoint for " + e.getHttpMethod() + " " + e.getResourcePath(), List.of(), requestId());
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorEnvelope handleMissingHeader(MissingRequestHeaderException e) {
        return new ErrorEnvelope("MISSING_HEADER", "Required header '" + e.getHeaderName() + "' is missing", List.of(), requestId());
    }

    // The use cases check uniqueness before saving, so this is two requests doing the same thing at the same moment:
    // both passed the check and the database refused the second. A known unique constraint answers with the code the
    // check itself would have given; any other unique or foreign key violation with CONCURRENT_CHANGE. Anything else
    // (a value too long, a missing value) is a bug the checks should have caught, so it stays a 500.
    private static final Map<String, String> CODE_BY_CONSTRAINT = Map.of(
            "uk_scan_objects_rfid_tag", "DUPLICATE_RFID_TAG",
            "uk_collections_org_name", "COLLECTION_NAME_TAKEN",
            "uk_card_sets_name", "SET_NAME_TAKEN",
            "uk_boxes_serial_number", "DUPLICATE_SERIAL_NUMBER");
    // PostgreSQL's SQLSTATE for unique_violation and foreign_key_violation.
    private static final Set<String> CONFLICT_STATES = Set.of("23505", "23503");

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorEnvelope> handleDataIntegrityViolation(DataIntegrityViolationException e) {
        ConstraintViolationException violation = constraintViolation(e);
        if (violation == null || !CONFLICT_STATES.contains(violation.getSQLState())) {
            return handleUnexpected(e);
        }
        String constraint = violation.getConstraintName();
        log.info("Refused by database constraint {}", constraint);
        String code = constraint == null ? null : CODE_BY_CONSTRAINT.get(constraint);
        if (code != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ErrorEnvelope(code, "Already taken (by a request at the same moment)", List.of(), requestId()));
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorEnvelope("CONCURRENT_CHANGE",
                "Another request changed the same data at the same moment; reload and try again", List.of(), requestId()));
    }

    private static ConstraintViolationException constraintViolation(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return violation;
            }
        }
        return null;
    }

    /**
     * Last resort. Spring's own request errors (wrong method, wrong content type, ...) carry their status, so they
     * keep it, with the status name as code, instead of turning into a 500. Anything else is a bug: logged at ERROR,
     * and the client gets a fixed text plus the request id to report.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorEnvelope> handleUnexpected(Exception e) {
        if (e instanceof ErrorResponse springError && springError.getStatusCode().is4xxClientError()) {
            HttpStatusCode status = springError.getStatusCode();
            log.debug("Rejected request: {}", e.getClass().getSimpleName());
            return ResponseEntity.status(status)
                    .body(new ErrorEnvelope(codeFor(status), "The request was rejected", List.of(), requestId()));
        }
        log.error("Unhandled exception", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorEnvelope("INTERNAL_ERROR", "An unexpected error occurred", List.of(), requestId()));
    }

    private static String codeFor(HttpStatusCode status) {
        HttpStatus known = HttpStatus.resolve(status.value());
        if (known == null) {
            return "BAD_REQUEST";
        }
        return known.name();
    }

    private static String requestId() {
        return MDC.get(CorrelationIdFilter.MDC_KEY);
    }
}
