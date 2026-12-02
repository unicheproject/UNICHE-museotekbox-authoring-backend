package com.museotek.box.web;

import com.museotek.box.web.box.CreateBoxRequest;
import com.museotek.box.web.box.UpdateBoxRequest;
import com.museotek.box.web.scanobject.ScanObjectRequest;
import com.museotek.box.web.scanobjecttype.CreateScanObjectTypeRequest;
import com.museotek.box.web.scanobjecttype.UpdateScanObjectTypeRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The VARCHAR(255) columns of boxes, scan objects and scan object types are checked at the API
 * boundary, so a value that is too long is a 400 VALIDATION_ERROR instead of a database 500.
 */
class RequestLengthLimitsTest {

    private static final String OK = "x".repeat(255);
    private static final String TOO_LONG = "x".repeat(256);

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    static Stream<Arguments> tooLongValues() {
        return Stream.of(
                Arguments.of(new CreateBoxRequest(TOO_LONG, "SN-1"), "name"),
                Arguments.of(new CreateBoxRequest("Box", TOO_LONG), "serialNumber"),
                Arguments.of(new UpdateBoxRequest(TOO_LONG, "SN-1"), "name"),
                Arguments.of(new UpdateBoxRequest("Box", TOO_LONG), "serialNumber"),
                Arguments.of(new ScanObjectRequest("COLOURED_CARD", "RED", TOO_LONG, null), "rfidTag"),
                Arguments.of(new ScanObjectRequest("PRINTED_IMAGE", TOO_LONG, null, null), "type"),
                Arguments.of(new CreateScanObjectTypeRequest(TOO_LONG, null, null), "name"),
                Arguments.of(new UpdateScanObjectTypeRequest(TOO_LONG, null, null), "name"));
    }

    @ParameterizedTest
    @MethodSource("tooLongValues")
    void aValueOverTheColumnLength_isRejected(Object request, String field) {
        assertThat(invalidFields(request)).containsExactly(field);
    }

    static Stream<Object> valuesAtTheLimit() {
        return Stream.of(
                new CreateBoxRequest(OK, OK),
                new ScanObjectRequest("PRINTED_IMAGE", OK, OK, null),
                new CreateScanObjectTypeRequest(OK, null, null));
    }

    @ParameterizedTest
    @MethodSource("valuesAtTheLimit")
    void exactlyTheColumnLength_isAccepted(Object request) {
        assertThat(invalidFields(request)).isEmpty();
    }

    private static Set<String> invalidFields(Object request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }
}
