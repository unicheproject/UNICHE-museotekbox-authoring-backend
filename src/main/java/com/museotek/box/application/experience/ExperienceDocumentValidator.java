package com.museotek.box.application.experience;

import com.museotek.box.application.experience.ExperienceDocument.BlockDocument;
import com.museotek.box.application.experience.ExperienceDocument.CardDocument;
import com.museotek.box.application.experience.ExperienceDocument.DestinationDocument;
import com.museotek.box.application.experience.ExperienceDocument.RuleDocument;
import com.museotek.box.application.experience.ExperienceDocument.SceneDocument;
import com.museotek.box.application.experience.ExperienceDocument.TriggerDocument;
import com.museotek.box.application.experience.ExperienceDocument.VariableDocument;
import com.museotek.box.application.scanobject.ScanObjectRules;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.experience.ExperienceOutput;
import com.museotek.box.domain.experience.VariableKind;
import com.museotek.box.domain.media.MediaKind;
import com.museotek.box.domain.rule.RuleCondition;
import com.museotek.box.domain.rule.RuleDestination;
import com.museotek.box.domain.rule.RuleEffect;
import com.museotek.box.domain.rule.RuleTrigger;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.domain.scanobject.InvalidScanObjectException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The write algorithm's steps 1-3 (see the document-model proposal doc): validate keys,
 * validate the reference graph, validate freshness. Plus the flow and the variables (see the
 * flow/rule-model proposal doc). Pure — takes the document plus
 * everything it needs to know about current project state as plain data, touches no
 * repository itself. Step 4 (diff + apply) and step 5 (bump version) are a separate,
 * persistence-owning class.
 */
@Service
public class ExperienceDocumentValidator {

    // scene_key/block_key/rule_key are plain positive-integer strings (no leading zeros).
    // At most 9 digits, so every key fits in an int (the project counters) with room to count on.
    private static final Pattern KEY_PATTERN = Pattern.compile("^[1-9]\\d{0,8}$");

    // Variable keys are names the frontend picks ("correct", "found"), not counter-issued numbers.
    private static final Pattern VARIABLE_KEY_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,63}$");
    private static final Pattern INTEGER_PATTERN = Pattern.compile("^-?\\d{1,9}$");

    // Condition and effect types (see RuleCondition / RuleEffect for what each one needs).
    private static final String CONDITION_VAR_CMP = "VAR_CMP";
    private static final String CONDITION_FLAG_IS = "FLAG_IS";
    private static final Set<String> NUMBER_OPS = Set.of("GTE", "LTE", "GT", "LT", "EQ", "NEQ");
    private static final String EFFECT_REPLY = "REPLY";
    private static final String REPLY_COLOURS = "red, green, yellow or white";
    private static final String EFFECT_BOX_SCREEN = "BOX_SCREEN";
    private static final String EFFECT_BOX_AUDIO = "BOX_AUDIO";
    private static final String EFFECT_SET_NUMBER = "SET_NUMBER";
    private static final String EFFECT_ADD_NUMBER = "ADD_NUMBER";
    private static final String EFFECT_SET_FLAG = "SET_FLAG";
    private static final List<String> EFFECT_TYPES = List.of(
            EFFECT_REPLY, EFFECT_BOX_SCREEN, EFFECT_BOX_AUDIO, EFFECT_SET_NUMBER, EFFECT_ADD_NUMBER, EFFECT_SET_FLAG);

    // Block types that show a media library item, and the kinds of file each accepts.
    private static final Map<String, Set<MediaKind>> BLOCK_MEDIA_KINDS = Map.of(
            "IMAGE", Set.of(MediaKind.IMAGE),
            "ILLUSTRATION", Set.of(MediaKind.IMAGE),
            "VIDEO", Set.of(MediaKind.VIDEO),
            "SCREEN", Set.of(MediaKind.IMAGE, MediaKind.VIDEO),
            "AUDIO", Set.of(MediaKind.AUDIO),
            "BOX_VIDEO", Set.of(MediaKind.VIDEO));

    // Blocks that need the screen; a Box-only experience has none ("Where does it play?" = BOX).
    private static final Set<String> SCREEN_BLOCK_TYPES = Set.of("TEXT", "IMAGE", "ILLUSTRATION", "VIDEO", "SCREEN");

    // Flow schema versions this backend accepts. Bump together with the frontend's flow format.
    private static final Set<Integer> SUPPORTED_FLOW_SCHEMA_VERSIONS = Set.of(1);

    public ExperienceValidationResult validate(ExperienceDocument document, ExperienceWriteContext context) {
        List<String> errors = new ArrayList<>();
        validateOutput(document, context, errors);
        validateFlow(document, errors);
        validateVariables(document, errors);
        validateKeys(document, errors);
        validatePositions(document, errors);
        validateGraph(document, errors);
        validateMediaReferences(document, context, errors);
        validateBoxOnly(document, errors);
        validateFreshness(document, context, errors);
        return new ExperienceValidationResult(errors);
    }

    // Fixed when the experience is created: every media choice depends on it, so a later save
    // may repeat it but never change it.
    private void validateOutput(ExperienceDocument document, ExperienceWriteContext context, List<String> errors) {
        String output = document.output();
        if (output == null || !isExperienceOutput(output)) {
            errors.add("output '" + output + "' is not valid (expected DISPLAY or BOX)");
            return;
        }
        String existingOutput = context.existingOutput();
        if (existingOutput != null && !existingOutput.equals(output)) {
            errors.add("output can't be changed after the experience is created (it is " + existingOutput + ")");
        }
    }

    // A reply panel takes the card colours, in any letter case ("green" or "GREEN").
    private static boolean isCardColour(String value) {
        for (CardColour colour : CardColour.values()) {
            if (colour.name().equalsIgnoreCase(value.trim())) {
                return true;
            }
        }
        return false;
    }

    private boolean isExperienceOutput(String value) {
        for (ExperienceOutput output : ExperienceOutput.values()) {
            if (output.name().equals(value)) {
                return true;
            }
        }
        return false;
    }

    // The flow is the frontend's own source and isn't interpreted here: it only has to be there,
    // with a schema version this backend knows. "Is a JSON object" is enforced by the web layer.
    private void validateFlow(ExperienceDocument document, List<String> errors) {
        if (document.flow() == null || document.flow().content() == null) {
            errors.add("flow is required: the flow and the graph are always saved together");
            return;
        }
        Integer schemaVersion = document.flow().schemaVersion();
        if (schemaVersion == null || !SUPPORTED_FLOW_SCHEMA_VERSIONS.contains(schemaVersion)) {
            errors.add("flow schemaVersion '" + schemaVersion + "' is not supported (supported: "
                    + SUPPORTED_FLOW_SCHEMA_VERSIONS + ")");
        }
    }

    private void validateVariables(ExperienceDocument document, List<String> errors) {
        Set<String> seen = new HashSet<>();
        for (VariableDocument variable : document.variables()) {
            String key = variable.key();
            if (key == null || !VARIABLE_KEY_PATTERN.matcher(key).matches()) {
                errors.add("variable key '" + key + "' is not well-formed (expected a letter, then letters, digits or _)");
                continue;
            }
            if (!seen.add(key)) {
                errors.add("variable key '" + key + "' is used more than once in this document");
            }
            VariableKind kind = parseVariableKind(variable.kind());
            if (kind == null) {
                errors.add("variable '" + key + "' kind '" + variable.kind() + "' is not valid (expected NUMBER or FLAG)");
                continue;
            }
            if (!isValidInitial(kind, variable.initial())) {
                errors.add("variable '" + key + "' initial value '" + variable.initial() + "' doesn't match its kind "
                        + kind + (kind == VariableKind.NUMBER ? " (expected an integer)" : " (expected true or false)"));
            }
        }
    }

    private VariableKind parseVariableKind(String kind) {
        return parseEnum(VariableKind.class, kind);
    }

    private boolean isValidInitial(VariableKind kind, String initial) {
        if (initial == null) {
            return false;
        }
        if (kind == VariableKind.NUMBER) {
            return INTEGER_PATTERN.matcher(initial).matches();
        }
        return initial.equals("true") || initial.equals("false");
    }

    // Every key must be well-formed, and each of scene_key/block_key/rule_key must be
    // unique across the whole document - each type draws from one project-wide counter,
    // not one per scene, so a repeat in a different scene is still a collision.
    private void validateKeys(ExperienceDocument document, List<String> errors) {
        Set<String> seenSceneKeys = new HashSet<>();
        Set<String> seenBlockKeys = new HashSet<>();
        Set<String> seenRuleKeys = new HashSet<>();

        for (SceneDocument scene : document.scenes()) {
            checkKey("scene_key", scene.sceneKey(), seenSceneKeys, errors);
            for (BlockDocument block : scene.blocks()) {
                checkKey("block_key", block.blockKey(), seenBlockKeys, errors);
            }
            for (RuleDocument rule : scene.rules()) {
                checkKey("rule_key", rule.ruleKey(), seenRuleKeys, errors);
            }
        }
    }

    // Order is by position alone: scenes in the editor, blocks on screen, and rules in the order the Box checks them
    // (it runs only the first matching rule). So a position is 0 or more and unique among its siblings: two rules at
    // the same position would have no defined order, and the Box could run a different one than the editor shows.
    private void validatePositions(ExperienceDocument document, List<String> errors) {
        Set<Integer> scenePositions = new HashSet<>();
        for (SceneDocument scene : document.scenes()) {
            String sceneLabel = "scene '" + scene.sceneKey() + "'";
            checkPosition(sceneLabel, scene.position(), scenePositions, "another scene", errors);
            Set<Integer> blockPositions = new HashSet<>();
            for (BlockDocument block : scene.blocks()) {
                checkPosition("block '" + block.blockKey() + "' in " + sceneLabel, block.position(), blockPositions,
                        "another block in the scene", errors);
            }
            Set<Integer> rulePositions = new HashSet<>();
            for (RuleDocument rule : scene.rules()) {
                checkPosition("rule '" + rule.ruleKey() + "' in " + sceneLabel, rule.position(), rulePositions,
                        "another rule in the scene", errors);
            }
        }
    }

    private void checkPosition(String label, Integer position, Set<Integer> seenSoFar, String sibling, List<String> errors) {
        if (position == null || position < 0) {
            errors.add(label + " needs a position of 0 or more, not " + position);
            return;
        }
        if (!seenSoFar.add(position)) {
            errors.add(label + " has position " + position + ", the same as " + sibling);
        }
    }

    private void checkKey(String fieldName, String key, Set<String> seenSoFar, List<String> errors) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            errors.add(fieldName + " '" + key + "' is not well-formed (expected a positive integer string of at most 9 digits)");
            return;
        }
        if (!seenSoFar.add(key)) {
            errors.add(fieldName + " '" + key + "' is used more than once in this document");
        }
    }

    // Every target_scene_key/target_block_key/trigger_block_key must resolve to something
    // in the document, and exactly one scene must be the start scene. Only the start scene has a start card: it is
    // the card that picks the experience on a Box, so on any other scene it would never be used.
    private void validateGraph(ExperienceDocument document, List<String> errors) {
        int startSceneCount = 0;
        for (SceneDocument scene : document.scenes()) {
            if (scene.isStart()) {
                startSceneCount++;
            } else if (scene.startCard() != null) {
                errors.add("scene '" + scene.sceneKey() + "' has a start card, but only the start scene can have one");
                continue;
            }
            validateCard(scene.startCard(), "scene '" + scene.sceneKey() + "' start card", errors);
        }
        if (startSceneCount != 1) {
            errors.add("exactly one scene must have is_start = true, found " + startSceneCount);
        }
        validateRules(document, errors);
    }

    // Rule model v2: when (trigger) ... if (conditions, all must hold) ... do (effects, in order) ... then
    // (destination). Only structure is refused here. A gap the curator still has to fill (a SCAN
    // with no card chosen yet, a VIDEO_ENDED on a scene without a video) is not an error.
    private void validateRules(ExperienceDocument document, List<String> errors) {
        Set<String> allSceneKeys = new HashSet<>();
        for (SceneDocument scene : document.scenes()) {
            allSceneKeys.add(scene.sceneKey());
        }
        Map<String, VariableKind> declaredVariables = declaredVariables(document);
        boolean hasScreen = !ExperienceOutput.BOX.name().equals(document.output());

        for (SceneDocument scene : document.scenes()) {
            // Rule order between SCAN and SCAN_OTHER doesn't matter: the Box tries a card's SCAN rules before any
            // SCAN_OTHER. A rule that can never run is a publish gap (ExperienceGaps), not a save error.
            for (RuleDocument rule : scene.rules()) {
                String label = "rule '" + rule.ruleKey() + "'";
                validateTrigger(rule.trigger(), scene, label, errors);
                validateConditions(rule.conditions(), declaredVariables, label, errors);
                validateEffects(rule.effects(), declaredVariables, hasScreen, label, errors);
                validateDestination(rule.destination(), allSceneKeys, label, errors);
            }
        }
    }

    // Only the variables that are themselves valid: a broken declaration is already reported by
    // validateVariables, and shouldn't also produce an "undeclared" error on every use.
    private Map<String, VariableKind> declaredVariables(ExperienceDocument document) {
        Map<String, VariableKind> declared = new HashMap<>();
        for (VariableDocument variable : document.variables()) {
            VariableKind kind = parseVariableKind(variable.kind());
            if (variable.key() != null && kind != null) {
                declared.putIfAbsent(variable.key(), kind);
            }
        }
        return declared;
    }

    private RuleTrigger validateTrigger(TriggerDocument trigger, SceneDocument scene, String label, List<String> errors) {
        if (trigger == null) {
            errors.add(label + " has no trigger");
            return null;
        }
        RuleTrigger type = parseEnum(RuleTrigger.class, trigger.type());
        if (type == null) {
            errors.add(label + " trigger '" + trigger.type() + "' is not valid (expected one of "
                    + List.of(RuleTrigger.values()) + ")");
            return null;
        }
        if (type == RuleTrigger.TIMER_ELAPSED && (trigger.seconds() == null || trigger.seconds() <= 0)) {
            errors.add(label + " trigger TIMER_ELAPSED needs seconds > 0");
        }
        if (type != RuleTrigger.TIMER_ELAPSED && trigger.seconds() != null) {
            errors.add(label + " trigger " + type + " can't have seconds (only TIMER_ELAPSED)");
        }
        if (type != RuleTrigger.SCAN && trigger.card() != null) {
            errors.add(label + " trigger " + type + " can't have a card (only SCAN)");
        }
        if (type == RuleTrigger.SCAN) {
            validateCard(trigger.card(), label + " card", errors);
        }
        if (type == RuleTrigger.SESSION_STARTED && !scene.isStart()) {
            errors.add(label + " trigger SESSION_STARTED is only allowed on the start scene");
        }
        return type;
    }

    // A card is a kind of card (COLOURED_CARD/RED), checked like a scan object's kind and type. None chosen yet is a
    // gap, not an error. A draft can't be waited for: it has no type, so no scan matches it.
    private void validateCard(CardDocument card, String label, List<String> errors) {
        if (card == null) {
            return;
        }
        try {
            CardKind kind = ScanObjectRules.requireKind(card.kind());
            if (kind == CardKind.DRAFT) {
                errors.add(label + " can't be a DRAFT");
                return;
            }
            ScanObjectRules.requireType(kind, card.type());
        } catch (InvalidScanObjectException e) {
            errors.add(label + ": " + e.getMessage());
        }
    }

    private void validateConditions(List<RuleCondition> conditions, Map<String, VariableKind> declared, String label,
                                    List<String> errors) {
        if (conditions == null) {
            errors.add(label + " conditions must be a list (empty = always)");
            return;
        }
        for (int i = 0; i < conditions.size(); i++) {
            validateCondition(conditions.get(i), declared, label + " condition " + (i + 1), errors);
        }
    }

    private void validateCondition(RuleCondition condition, Map<String, VariableKind> declared, String label, List<String> errors) {
        if (condition == null) {
            errors.add(label + " is empty");
            return;
        }
        if (CONDITION_VAR_CMP.equals(condition.type())) {
            checkVariable(condition.variable(), VariableKind.NUMBER, declared, label, errors);
            if (condition.op() == null || !NUMBER_OPS.contains(condition.op())) {
                errors.add(label + " op '" + condition.op() + "' is not valid (expected one of " + NUMBER_OPS + ")");
            }
            if (condition.value() == null || !INTEGER_PATTERN.matcher(condition.value()).matches()) {
                errors.add(label + " value '" + condition.value() + "' is not an integer");
            }
        } else if (CONDITION_FLAG_IS.equals(condition.type())) {
            checkVariable(condition.variable(), VariableKind.FLAG, declared, label, errors);
            if (!isBoolean(condition.value())) {
                errors.add(label + " value '" + condition.value() + "' is not true or false");
            }
        } else {
            errors.add(label + " type '" + condition.type() + "' is not valid (expected VAR_CMP or FLAG_IS)");
        }
    }

    private void validateEffects(List<RuleEffect> effects, Map<String, VariableKind> declared, boolean hasScreen, String label, List<String> errors) {
        if (effects == null) {
            errors.add(label + " has no effects list (send [] for none)");
            return;
        }
        for (int i = 0; i < effects.size(); i++) {
            RuleEffect effect = effects.get(i);
            String effectLabel = label + " effect " + (i + 1);
            if (effect == null) {
                errors.add(effectLabel + " is empty");
                continue;
            }
            String type = effect.type();
            if (EFFECT_REPLY.equals(type)) {
                // The colour is the reply panel on the screen; a Box-only reply is just its sound.
                if (hasScreen && isBlank(effect.color())) {
                    errors.add(effectLabel + " REPLY needs a color");
                } else if (!isBlank(effect.color()) && !isCardColour(effect.color())) {
                    errors.add(effectLabel + " REPLY color '" + effect.color() + "' is not valid (" + REPLY_COLOURS + ")");
                }
            } else if (EFFECT_BOX_SCREEN.equals(type)) {
                if (isBlank(effect.text())) {
                    errors.add(effectLabel + " BOX_SCREEN needs a text");
                }
            } else if (EFFECT_BOX_AUDIO.equals(type)) {
                // the sound may still be unpicked: a gap, not a structural error
            } else if (EFFECT_SET_NUMBER.equals(type)) {
                checkVariable(effect.variable(), VariableKind.NUMBER, declared, effectLabel, errors);
                if (effect.value() == null || !INTEGER_PATTERN.matcher(effect.value()).matches()) {
                    errors.add(effectLabel + " SET_NUMBER value '" + effect.value() + "' is not an integer");
                }
            } else if (EFFECT_ADD_NUMBER.equals(type)) {
                checkVariable(effect.variable(), VariableKind.NUMBER, declared, effectLabel, errors);
                if (effect.amount() == null) {
                    errors.add(effectLabel + " ADD_NUMBER needs an amount");
                }
            } else if (EFFECT_SET_FLAG.equals(type)) {
                checkVariable(effect.variable(), VariableKind.FLAG, declared, effectLabel, errors);
                if (!isBoolean(effect.value())) {
                    errors.add(effectLabel + " SET_FLAG value '" + effect.value() + "' is not true or false");
                }
            } else {
                errors.add(effectLabel + " type '" + type + "' is not valid (expected one of " + EFFECT_TYPES + ")");
            }
        }
    }

    private void validateDestination(DestinationDocument destination, Set<String> allSceneKeys, String label, List<String> errors) {
        if (destination == null) {
            errors.add(label + " has no destination");
            return;
        }
        RuleDestination type = parseEnum(RuleDestination.class, destination.type());
        if (type == null) {
            errors.add(label + " destination '" + destination.type() + "' is not valid (expected GO_TO, GO_TO_RANDOM, STAY or END)");
            return;
        }
        if (type == RuleDestination.GO_TO) {
            if (destination.targetSceneKey() == null || !allSceneKeys.contains(destination.targetSceneKey())) {
                errors.add(label + " target_scene_key '" + destination.targetSceneKey()
                        + "' does not resolve to any scene in this document");
            }
        } else if (destination.targetSceneKey() != null) {
            errors.add(label + " destination " + type + " can't have a target scene (only GO_TO)");
        }
        if (type == RuleDestination.GO_TO_RANDOM) {
            validateRandomTargets(destination.targetSceneKeys(), allSceneKeys, label, errors);
        } else if (destination.targetSceneKeys() != null && !destination.targetSceneKeys().isEmpty()) {
            errors.add(label + " destination " + type + " can't have target scenes (only GO_TO_RANDOM)");
        }
    }

    // A random pick needs something to pick from: two or more different scenes, all in this document.
    private void validateRandomTargets(List<String> keys, Set<String> allSceneKeys, String label, List<String> errors) {
        if (keys == null || keys.size() < 2) {
            errors.add(label + " destination GO_TO_RANDOM needs at least 2 target_scene_keys");
            return;
        }
        Set<String> seen = new HashSet<>();
        for (String key : keys) {
            if (key == null || !allSceneKeys.contains(key)) {
                errors.add(label + " target_scene_keys '" + key + "' does not resolve to any scene in this document");
            } else if (!seen.add(key)) {
                errors.add(label + " target_scene_keys '" + key + "' is listed more than once");
            }
        }
    }

    private void checkVariable(String key, VariableKind expected, Map<String, VariableKind> declared, String label, List<String> errors) {
        VariableKind actual = declared.get(key);
        if (actual == null) {
            errors.add(label + " uses variable '" + key + "', which is not declared");
        } else if (actual != expected) {
            errors.add(label + " needs a " + expected + " variable, but '" + key + "' is a " + actual);
        }
    }

    private static boolean isBoolean(String value) {
        return "true".equals(value) || "false".equals(value);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        if (value == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // Blocks and reply effects point to media library items by id. A missing id is a choice the
    // curator hasn't made yet (fine); an id that isn't a UUID, doesn't exist in the org, or is the
    // wrong kind of file would break the experience on the Box, so it is refused.
    private void validateMediaReferences(ExperienceDocument document, ExperienceWriteContext context, List<String> errors) {
        Map<UUID, MediaKind> known = context.knownMedia();
        for (SceneDocument scene : document.scenes()) {
            for (BlockDocument block : scene.blocks()) {
                String label = "block '" + block.blockKey() + "'";
                Set<MediaKind> expected = BLOCK_MEDIA_KINDS.get(block.type());
                if (expected == null) {
                    if (!isBlank(block.mediaId())) {
                        errors.add(label + " of type " + block.type() + " can't reference media");
                    }
                } else {
                    checkMedia(label + " mediaId", block.mediaId(), expected, known, errors);
                }
            }
            for (RuleDocument rule : scene.rules()) {
                if (rule.effects() == null) {
                    continue; // already reported by validateEffects
                }
                for (int i = 0; i < rule.effects().size(); i++) {
                    RuleEffect effect = rule.effects().get(i);
                    if (effect == null) {
                        continue;
                    }
                    String label = "rule '" + rule.ruleKey() + "' effect " + (i + 1);
                    checkMedia(label + " media", effect.media(), Set.of(MediaKind.IMAGE), known, errors);
                    checkMedia(label + " audio", effect.audio(), Set.of(MediaKind.AUDIO), known, errors);
                    checkMedia(label + " boxVideo", effect.boxVideo(), Set.of(MediaKind.VIDEO), known, errors);
                    checkMedia(label + " url", effect.url(), Set.of(MediaKind.AUDIO), known, errors);
                }
            }
        }
    }

    private void checkMedia(String label, String value, Set<MediaKind> expected, Map<UUID, MediaKind> known, List<String> errors) {
        if (isBlank(value)) {
            return;
        }
        UUID id = parseUuid(value);
        if (id == null) {
            errors.add(label + " '" + value + "' is not a media id");
            return;
        }
        MediaKind actual = known.get(id);
        if (actual == null) {
            errors.add(label + " '" + value + "' does not exist in this organisation's media library");
        } else if (!expected.contains(actual)) {
            errors.add(label + " needs " + describeKinds(expected) + " file, but media '" + value + "' is " + actual);
        }
    }

    private static String describeKinds(Set<MediaKind> kinds) {
        return kinds.stream().map(Enum::name).sorted().collect(Collectors.joining(" or ", "a ", ""));
    }

    // "Box only" has no screen: nothing may need one, and replies are sounds (no colour panel,
    // no picture). Checked only for a valid BOX output; an invalid output is reported elsewhere.
    private void validateBoxOnly(ExperienceDocument document, List<String> errors) {
        if (!ExperienceOutput.BOX.name().equals(document.output())) {
            return;
        }
        for (SceneDocument scene : document.scenes()) {
            for (BlockDocument block : scene.blocks()) {
                if (SCREEN_BLOCK_TYPES.contains(block.type())) {
                    errors.add("block '" + block.blockKey() + "' of type " + block.type()
                            + " needs a screen, but this experience plays on the Box only");
                }
            }
            for (RuleDocument rule : scene.rules()) {
                if (rule.effects() == null) {
                    continue;
                }
                for (int i = 0; i < rule.effects().size(); i++) {
                    RuleEffect effect = rule.effects().get(i);
                    if (effect != null && EFFECT_REPLY.equals(effect.type()) && !isBlank(effect.media())) {
                        errors.add("rule '" + rule.ruleKey() + "' effect " + (i + 1)
                                + " REPLY can't show a picture: this experience plays on the Box only");
                    }
                }
            }
        }
    }

    /** Every well-formed media id the document references, so the caller can look them up in one query. */
    public static Set<UUID> referencedMediaIds(ExperienceDocument document) {
        Set<UUID> ids = new HashSet<>();
        for (SceneDocument scene : document.scenes()) {
            for (BlockDocument block : scene.blocks()) {
                addIfUuid(ids, block.mediaId());
            }
            for (RuleDocument rule : scene.rules()) {
                if (rule.effects() == null) {
                    continue;
                }
                for (RuleEffect effect : rule.effects()) {
                    if (effect != null) {
                        addIfUuid(ids, effect.media());
                        addIfUuid(ids, effect.audio());
                        addIfUuid(ids, effect.boxVideo());
                        addIfUuid(ids, effect.url());
                    }
                }
            }
        }
        return ids;
    }

    private static void addIfUuid(Set<UUID> ids, String value) {
        UUID id = parseUuid(value);
        if (id != null) {
            ids.add(id);
        }
    }

    private static UUID parseUuid(String value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // A key already present in the project (an update) is exempt - only a genuinely new key
    // has to be ahead of the project's running counter for that type.
    private void validateFreshness(ExperienceDocument document, ExperienceWriteContext context, List<String> errors) {
        for (SceneDocument scene : document.scenes()) {
            checkFreshness("scene_key", scene.sceneKey(), context.existingSceneKeys(), context.nextSceneSeq(), errors);
            for (BlockDocument block : scene.blocks()) {
                checkFreshness("block_key", block.blockKey(), context.existingBlockKeys(), context.nextBlockSeq(), errors);
            }
            for (RuleDocument rule : scene.rules()) {
                checkFreshness("rule_key", rule.ruleKey(), context.existingRuleKeys(), context.nextRuleSeq(), errors);
            }
        }
    }

    private void checkFreshness(String fieldName, String key, Set<String> existingKeys, int nextSeq, List<String> errors) {
        if (key == null || !KEY_PATTERN.matcher(key).matches() || existingKeys.contains(key)) {
            return; // malformed already reported by validateKeys; an existing key is always fresh
        }
        int value = Integer.parseInt(key);
        if (value < nextSeq) {
            errors.add(fieldName + " '" + key + "' is a new key but is behind the project's counter (next is "
                    + nextSeq + ")");
        }
    }
}
