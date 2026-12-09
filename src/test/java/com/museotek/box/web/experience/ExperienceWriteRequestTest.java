package com.museotek.box.web.experience;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

// The bean validation on a save body: what it refuses becomes a 400 VALIDATION_ERROR, not a 500 further on.
class ExperienceWriteRequestTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void aValidBody_hasNoViolations() throws Exception {
        assertThat(violations(body(scene("\"Hall\""), "[]", "[]"))).isEmpty();
    }

    @Test
    void aSceneNameOver255Characters_isRefused() throws Exception {
        assertThat(violations(body(scene("\"" + "x".repeat(256) + "\""), "[]", "[]")))
                .anyMatch(v -> v.getPropertyPath().toString().equals("scenes[0].name"));
    }

    @Test
    void anEmptyEntryInAList_isRefused() throws Exception {
        assertThat(violations(body("null", "[]", "[]"))).anyMatch(v -> v.getPropertyPath().toString().startsWith("scenes[0]"));
        assertThat(violations(body(scene("\"Hall\""), "[null]", "[]"))).anyMatch(v -> v.getPropertyPath().toString().contains("blocks[0]"));
        assertThat(violations(body(scene("\"Hall\""), "[]", "[null]"))).anyMatch(v -> v.getPropertyPath().toString().contains("rules[0]"));
        assertThat(violations("""
                {"output": "BOX", "flow": {"schemaVersion": 1, "content": {}}, "variables": [null], "scenes": []}
                """)).anyMatch(v -> v.getPropertyPath().toString().startsWith("variables[0]"));
    }

    private Set<ConstraintViolation<ExperienceWriteRequest>> violations(String json) throws Exception {
        return validator.validate(objectMapper.readValue(json, ExperienceWriteRequest.class));
    }

    private static String scene(String name) {
        return "{\"sceneKey\": \"1\", \"name\": " + name + ", \"position\": 0, \"isStart\": true, \"blocks\": BLOCKS, \"rules\": RULES}";
    }

    private static String body(String scene, String blocks, String rules) {
        return """
                {"output": "BOX", "flow": {"schemaVersion": 1, "content": {}}, "variables": [], "scenes": [%s]}
                """.formatted(scene.replace("BLOCKS", blocks).replace("RULES", rules));
    }
}
