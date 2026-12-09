package com.museotek.box.web.experience;

import com.fasterxml.jackson.databind.JsonNode;
import com.museotek.box.application.experience.ExperienceDocument;
import com.museotek.box.domain.rule.RuleCondition;
import com.museotek.box.domain.rule.RuleEffect;
import com.museotek.box.domain.scanobject.CardRef;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

// Mirrors ExperienceDocument's shape field-for-field: types (block type, trigger, destination,
// condition/effect types) stay plain strings here too, resolved into real enums only once the
// write actually applies. content is bound as a JsonNode, not a String, since the client sends
// it as a nested JSON value, not a pre-escaped string - toDocument() serialises it back to text
// for the jsonb column.
public record ExperienceWriteRequest(
        @NotBlank String output,
        @NotNull @Valid FlowRequest flow,
        @NotNull @Valid List<@NotNull VariableRequest> variables,
        @NotNull @Valid List<@NotNull SceneRequest> scenes
) {

    /**
     * The curator's source (see {@code ExperienceFlow}). {@code content} is the frontend's own JSON
     * object and is stored as-is; {@code schemaVersion} is the only part this backend reads.
     */
    public record FlowRequest(@NotNull Integer schemaVersion, @NotNull JsonNode content) {

        @AssertTrue(message = "must be a JSON object")
        public boolean isContentAnObject() {
            return content == null || content.isObject();
        }

        ExperienceDocument.FlowDocument toDocument() {
            return new ExperienceDocument.FlowDocument(schemaVersion, content.toString());
        }
    }

    public record VariableRequest(@NotBlank String key, @NotBlank String kind, @NotNull String initial) {
        ExperienceDocument.VariableDocument toDocument() {
            return new ExperienceDocument.VariableDocument(key, kind, initial);
        }
    }

    public record SceneRequest(
            @NotBlank String sceneKey,
            @NotBlank @Size(max = 255) String name,
            @NotNull Integer position,
            boolean isStart,
            CardRequest startCard,
            @NotNull @Valid List<@NotNull BlockRequest> blocks,
            @NotNull @Valid List<@NotNull RuleRequest> rules
    ) {
        ExperienceDocument.SceneDocument toDocument() {
            List<ExperienceDocument.BlockDocument> blockDocuments = blocks.stream()
                    .map(BlockRequest::toDocument)
                    .toList();
            List<ExperienceDocument.RuleDocument> ruleDocuments = rules.stream()
                    .map(RuleRequest::toDocument)
                    .toList();
            return new ExperienceDocument.SceneDocument(
                    sceneKey, name, position, isStart, CardRequest.toDocument(startCard), blockDocuments, ruleDocuments);
        }
    }

    public record BlockRequest(
            @NotBlank String blockKey,
            @NotBlank String type,
            @NotNull Integer position,
            @NotNull JsonNode content
    ) {
        // content stays the client's JSON; only mediaId is lifted out, so the media reference can be
        // checked without the application layer parsing JSON.
        ExperienceDocument.BlockDocument toDocument() {
            JsonNode mediaIdNode = content.get("mediaId");
            String mediaId = mediaIdNode == null || mediaIdNode.isNull() ? null : mediaIdNode.asText();
            return new ExperienceDocument.BlockDocument(blockKey, type, position, content.toString(), mediaId);
        }
    }

    // conditions and effects bind straight to the domain value records: they are plain strings and
    // numbers, checked by ExperienceDocumentValidator like the rest of the document. conditions may
    // be left out (= always).
    public record RuleRequest(
            @NotBlank String ruleKey,
            @NotNull Integer position,
            @NotNull @Valid TriggerRequest trigger,
            List<RuleCondition> conditions,
            @NotNull List<RuleEffect> effects,
            @NotNull @Valid DestinationRequest destination
    ) {
        ExperienceDocument.RuleDocument toDocument() {
            return new ExperienceDocument.RuleDocument(
                    ruleKey, position, trigger.toDocument(), conditions == null ? List.of() : conditions, effects,
                    destination.toDocument());
        }
    }

    public record TriggerRequest(@NotBlank String type, CardRequest card, Integer seconds) {
        ExperienceDocument.TriggerDocument toDocument() {
            return new ExperienceDocument.TriggerDocument(type, CardRequest.toDocument(card), seconds);
        }
    }

    // A kind of card, e.g. {"kind": "COLOURED_CARD", "type": "RED"}: any card that matches.
    public record CardRequest(String kind, String type) {
        static ExperienceDocument.CardDocument toDocument(CardRequest card) {
            return card == null ? null : new ExperienceDocument.CardDocument(card.kind(), card.type());
        }

        static CardRequest from(CardRef card) {
            return card == null ? null : new CardRequest(card.getKind().name(), card.getType());
        }
    }

    public record DestinationRequest(@NotBlank String type, String targetSceneKey, List<String> targetSceneKeys) {
        ExperienceDocument.DestinationDocument toDocument() {
            return new ExperienceDocument.DestinationDocument(type, targetSceneKey, targetSceneKeys);
        }
    }

    public ExperienceDocument toDocument() {
        List<ExperienceDocument.VariableDocument> variableDocuments = variables.stream()
                .map(VariableRequest::toDocument)
                .toList();
        List<ExperienceDocument.SceneDocument> sceneDocuments = scenes.stream()
                .map(SceneRequest::toDocument)
                .toList();
        return new ExperienceDocument(output, flow.toDocument(), variableDocuments, sceneDocuments);
    }
}
