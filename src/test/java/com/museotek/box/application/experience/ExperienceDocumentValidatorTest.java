package com.museotek.box.application.experience;

import com.museotek.box.application.experience.ExperienceDocument.BlockDocument;
import com.museotek.box.application.experience.ExperienceDocument.CardDocument;
import com.museotek.box.application.experience.ExperienceDocument.DestinationDocument;
import com.museotek.box.application.experience.ExperienceDocument.FlowDocument;
import com.museotek.box.application.experience.ExperienceDocument.RuleDocument;
import com.museotek.box.application.experience.ExperienceDocument.SceneDocument;
import com.museotek.box.application.experience.ExperienceDocument.TriggerDocument;
import com.museotek.box.application.experience.ExperienceDocument.VariableDocument;
import com.museotek.box.domain.media.MediaKind;
import com.museotek.box.domain.rule.RuleCondition;
import com.museotek.box.domain.rule.RuleEffect;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ExperienceDocumentValidatorTest {

    private final ExperienceDocumentValidator validator = new ExperienceDocumentValidator();

    private static final ExperienceWriteContext EMPTY_PROJECT_CONTEXT =
            new ExperienceWriteContext(Set.of(), Set.of(), Set.of(), 1, 1, 1, null, Map.of());

    private static final FlowDocument VALID_FLOW = new FlowDocument(1, "{\"details\":{},\"islands\":[]}");


    @Test
    void missingFlow_isRejected() {
        ExperienceDocument document = new ExperienceDocument("DISPLAY", null, List.of(), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("flow is required"));
    }

    @Test
    void unsupportedFlowSchemaVersion_isRejected() {
        ExperienceDocument document = new ExperienceDocument("DISPLAY", new FlowDocument(99, "{}"), List.of(), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("schemaVersion '99' is not supported"));
    }

    @Test
    void wellFormedVariables_areValid() {
        ExperienceDocument document = new ExperienceDocument("DISPLAY", VALID_FLOW, List.of(
                new VariableDocument("correct", "NUMBER", "0"),
                new VariableDocument("seen_map", "FLAG", "false")), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).isEmpty();
    }

    @Test
    void malformedVariableKey_isRejected() {
        ExperienceDocument document = new ExperienceDocument("DISPLAY", VALID_FLOW, List.of(
                new VariableDocument("1score", "NUMBER", "0")), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("variable key '1score' is not well-formed"));
    }

    @Test
    void duplicateVariableKey_isRejected() {
        ExperienceDocument document = new ExperienceDocument("DISPLAY", VALID_FLOW, List.of(
                new VariableDocument("correct", "NUMBER", "0"),
                new VariableDocument("correct", "NUMBER", "1")), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("variable key 'correct' is used more than once"));
    }

    @Test
    void unknownVariableKind_isRejected() {
        ExperienceDocument document = new ExperienceDocument("DISPLAY", VALID_FLOW, List.of(
                new VariableDocument("label", "TEXT", "hi")), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("kind 'TEXT' is not valid"));
    }

    @Test
    void initialValueNotMatchingKind_isRejected() {
        ExperienceDocument document = new ExperienceDocument("DISPLAY", VALID_FLOW, List.of(
                new VariableDocument("correct", "NUMBER", "zero"),
                new VariableDocument("seen", "FLAG", "yes")), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("variable 'correct'") && e.contains("expected an integer"))
                .anyMatch(e -> e.contains("variable 'seen'") && e.contains("expected true or false"));
    }


    @Test
    void invalidOutput_isRejected() {
        ExperienceDocument document = new ExperienceDocument("SPEAKER", VALID_FLOW, List.of(), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("output 'SPEAKER' is not valid"));
    }

    @Test
    void outputDifferentFromStoredOne_isRejected() {
        ExperienceWriteContext context = new ExperienceWriteContext(Set.of(), Set.of(), Set.of(), 1, 1, 1, "DISPLAY", Map.of());
        ExperienceDocument document = new ExperienceDocument("BOX", VALID_FLOW, List.of(), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.errors()).anyMatch(e -> e.contains("output can't be changed") && e.contains("it is DISPLAY"));
    }

    @Test
    void outputSameAsStoredOne_isValid() {
        ExperienceWriteContext context = new ExperienceWriteContext(Set.of(), Set.of(), Set.of(), 1, 1, 1, "BOX", Map.of());
        ExperienceDocument document = new ExperienceDocument("BOX", VALID_FLOW, List.of(), ONE_START_SCENE);

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.errors()).isEmpty();
    }


    @Test
    void mediaReferences_validWhenTheyExistAndAreTheRightKind() {
        UUID image = UUID.randomUUID();
        UUID sound = UUID.randomUUID();
        ExperienceWriteContext context = mediaContext(Map.of(image, MediaKind.IMAGE, sound, MediaKind.AUDIO));
        BlockDocument picture = new BlockDocument("1", "IMAGE", 0, "{}", image.toString());
        RuleEffect reply = new RuleEffect("REPLY", null, null, null, "green", "Correct!", image.toString(), sound.toString(), null, null);
        RuleDocument rule = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(reply), STAY);
        ExperienceDocument document = document(List.of(scene("1", true, List.of(picture), List.of(rule))));

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.errors()).isEmpty();
    }

    @Test
    void mediaNotPickedYet_isFine() {
        BlockDocument picture = new BlockDocument("1", "IMAGE", 0, "{}", null);
        ExperienceDocument document = document(List.of(scene("1", true, List.of(picture), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).isEmpty();
    }

    @Test
    void brokenMediaReferences_areRejected() {
        UUID image = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        ExperienceWriteContext context = mediaContext(Map.of(image, MediaKind.IMAGE));
        BlockDocument notAnId = new BlockDocument("1", "IMAGE", 0, "{}", "vase.jpg");
        BlockDocument missing = new BlockDocument("2", "IMAGE", 1, "{}", unknown.toString());
        BlockDocument wrongKind = new BlockDocument("3", "VIDEO", 2, "{}", image.toString());
        BlockDocument textWithMedia = new BlockDocument("4", "TEXT", 3, "{}", image.toString());
        RuleEffect soundIsAPicture = new RuleEffect("BOX_AUDIO", null, null, null, null, null, null, null, null, image.toString());
        RuleDocument rule = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(soundIsAPicture), STAY);
        ExperienceDocument document = document(List.of(scene("1", true, List.of(notAnId, missing, wrongKind, textWithMedia), List.of(rule))));

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("block '1' mediaId 'vase.jpg' is not a media id"))
                .anyMatch(e -> e.contains("block '2'") && e.contains("does not exist in this organisation's media library"))
                .anyMatch(e -> e.contains("block '3'") && e.contains("needs a VIDEO file") && e.contains("is IMAGE"))
                .anyMatch(e -> e.contains("block '4' of type TEXT can't reference media"))
                .anyMatch(e -> e.contains("rule '1' effect 1 url") && e.contains("needs a AUDIO file"));
    }

    @Test
    void referencedMediaIds_collectsWellFormedIdsFromBlocksAndEffects() {
        UUID image = UUID.randomUUID();
        UUID sound = UUID.randomUUID();
        BlockDocument picture = new BlockDocument("1", "IMAGE", 0, "{}", image.toString());
        BlockDocument junk = new BlockDocument("2", "IMAGE", 1, "{}", "not-an-id");
        RuleEffect reply = new RuleEffect("REPLY", null, null, null, "green", null, null, sound.toString(), null, null);
        RuleDocument rule = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(reply), STAY);
        ExperienceDocument document = document(List.of(scene("1", true, List.of(picture, junk), List.of(rule))));

        assertThat(ExperienceDocumentValidator.referencedMediaIds(document)).containsExactlyInAnyOrder(image, sound);
    }


    @Test
    void newBlockTypes_acceptTheirKindsOfMedia() {
        UUID picture = UUID.randomUUID();
        UUID video = UUID.randomUUID();
        UUID sound = UUID.randomUUID();
        ExperienceWriteContext context = mediaContext(Map.of(picture, MediaKind.IMAGE, video, MediaKind.VIDEO, sound, MediaKind.AUDIO));
        List<BlockDocument> blocks = List.of(
                new BlockDocument("1", "ILLUSTRATION", 0, "{}", picture.toString()),
                new BlockDocument("2", "SCREEN", 1, "{}", picture.toString()),
                new BlockDocument("3", "SCREEN", 2, "{}", video.toString()),
                new BlockDocument("4", "AUDIO", 3, "{}", sound.toString()),
                new BlockDocument("5", "BOX_VIDEO", 4, "{}", video.toString()));
        ExperienceDocument document = document(List.of(scene("1", true, blocks, List.of())));

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.errors()).isEmpty();
    }

    @Test
    void newBlockTypes_refuseTheWrongKind() {
        UUID sound = UUID.randomUUID();
        ExperienceWriteContext context = mediaContext(Map.of(sound, MediaKind.AUDIO));
        List<BlockDocument> blocks = List.of(
                new BlockDocument("1", "ILLUSTRATION", 0, "{}", sound.toString()),
                new BlockDocument("2", "SCREEN", 1, "{}", sound.toString()));
        ExperienceDocument document = document(List.of(scene("1", true, blocks, List.of())));

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("block '1'") && e.contains("needs a IMAGE file"))
                .anyMatch(e -> e.contains("block '2'") && e.contains("needs a IMAGE or VIDEO file"));
    }

    @Test
    void boxOnly_refusesWhatNeedsAScreen() {
        UUID picture = UUID.randomUUID();
        ExperienceWriteContext context = mediaContext(Map.of(picture, MediaKind.IMAGE));
        List<BlockDocument> blocks = List.of(
                new BlockDocument("1", "TEXT", 0, "{}", null),
                new BlockDocument("2", "IMAGE", 1, "{}", null),
                new BlockDocument("3", "SCREEN", 2, "{}", null));
        RuleEffect replyWithPicture = new RuleEffect("REPLY", null, null, null, null, null, picture.toString(), null, null, null);
        RuleDocument rule = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(replyWithPicture), STAY);
        ExperienceDocument document = new ExperienceDocument("BOX", VALID_FLOW, List.of(),
                List.of(scene("1", true, blocks, List.of(rule))));

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("block '1' of type TEXT needs a screen"))
                .anyMatch(e -> e.contains("block '2' of type IMAGE needs a screen"))
                .anyMatch(e -> e.contains("block '3' of type SCREEN needs a screen"))
                .anyMatch(e -> e.contains("REPLY can't show a picture"));
    }

    @Test
    void boxOnly_acceptsSoundsBoxVideoAndRepliesWithoutAColour() {
        UUID sound = UUID.randomUUID();
        UUID video = UUID.randomUUID();
        ExperienceWriteContext context = mediaContext(Map.of(sound, MediaKind.AUDIO, video, MediaKind.VIDEO));
        List<BlockDocument> blocks = List.of(
                new BlockDocument("1", "AUDIO", 0, "{}", sound.toString()),
                new BlockDocument("2", "BOX_VIDEO", 1, "{}", video.toString()));
        RuleEffect spokenReply = new RuleEffect("REPLY", null, null, null, null, null, null, sound.toString(), null, null);
        RuleDocument rule = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(spokenReply), STAY);
        ExperienceDocument document = new ExperienceDocument("BOX", VALID_FLOW, List.of(),
                List.of(scene("1", true, blocks, List.of(rule))));

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.errors()).isEmpty();
    }

    private static ExperienceWriteContext mediaContext(Map<UUID, MediaKind> knownMedia) {
        return new ExperienceWriteContext(Set.of(), Set.of(), Set.of(), 1, 1, 1, null, knownMedia);
    }

    private static ExperienceDocument document(List<SceneDocument> scenes) {
        return new ExperienceDocument("DISPLAY", VALID_FLOW, List.of(), scenes);
    }
    private static final List<SceneDocument> ONE_START_SCENE = List.of(new SceneDocument("1", "Start", 0, true, null, List.of(), List.of()));

    @Test
    void wellFormedNewDocument_isValid() {
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(block("1")), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.isValid()).isTrue();
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void malformedKey_isRejected() {
        ExperienceDocument document = document(List.of(
                scene("01", true, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("scene_key") && e.contains("not well-formed"));
    }

    @Test
    void aKeyOver9Digits_isRejected_insteadOfOverflowing() {
        ExperienceDocument document = document(List.of(
                scene("1234567890", true, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("'1234567890'") && e.contains("not well-formed"));
    }

    @Test
    void duplicateSceneKey_isRejected() {
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(), List.of()),
                scene("1", false, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("scene_key") && e.contains("used more than once"));
    }

    @Test
    void duplicateBlockKeyAcrossDifferentScenes_isRejected() {
        // block_key draws from one project-wide counter, not one per scene, so a repeat
        // in a different scene is still a collision even though the DB constraint alone
        // would allow it.
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(block("1")), List.of()),
                scene("2", false, List.of(block("1")), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("block_key") && e.contains("used more than once"));
    }

    @Test
    void goToUnknownScene_isRejected() {
        RuleDocument rule = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(), goTo("99"));
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(), List.of(rule))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("target_scene_key '99'"));
    }

    @Test
    void quizStyleRules_areValid() {
        // What the prototype generates for a question: right card -> reply + score + next,
        // anything else -> reply, stay; nobody playing -> end.
        RuleDocument right = rule("1", 0, scan(new CardDocument("COLOURED_CARD", "RED")), null, List.of(reply("green"), addNumber("correct", 1)), goTo("2"));
        RuleDocument other = rule("2", 1, trigger("SCAN_OTHER"), null, List.of(reply("red"), addNumber("wrong", 1)), STAY);
        RuleDocument idle = rule("3", 2, new TriggerDocument("TIMER_ELAPSED", null, 30), null, List.of(), END);
        RuleDocument win = rule("4", 0, trigger("SCENE_ENTERED"), new RuleCondition("VAR_CMP", "correct", "GTE", "2"),
                List.of(reply("green")), STAY);
        ExperienceDocument document = withVariables(List.of(
                scene("1", true, List.of(), List.of(right, other, idle)),
                scene("2", false, List.of(), List.of(win))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).isEmpty();
    }

    @Test
    void scanWithoutCardYet_isAcceptedAsAGap() {
        RuleDocument rule = rule("1", 0, scan(null), null, List.of(reply("green")), STAY);
        ExperienceDocument document = document(List.of(scene("1", true, List.of(), List.of(rule))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).isEmpty();
    }

    @Test
    void cards_mustFitTheirKind_andCanNotBeADraft() {
        RuleDocument colourOnImage = rule("1", 0, scan(new CardDocument("PRINTED_IMAGE", "RED")), null, List.of(), STAY);
        RuleDocument draft = rule("2", 1, scan(new CardDocument("DRAFT", null)), null, List.of(), STAY);
        RuleDocument unknownKind = rule("3", 2, scan(new CardDocument("STICKER", "x")), null, List.of(), STAY);
        RuleDocument fine = rule("4", 3, scan(new CardDocument("ACTION_ROLE", "right")), null, List.of(), STAY);
        SceneDocument start = new SceneDocument("1", "Start", 0, true, new CardDocument("COLOURED_CARD", "PURPLE"), List.of(),
                List.of(colourOnImage, draft, unknownKind, fine));

        ExperienceValidationResult result = validator.validate(document(List.of(start)), EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("rule '1' card") && e.contains("only a COLOURED_CARD"))
                .anyMatch(e -> e.contains("rule '2' card can't be a DRAFT"))
                .anyMatch(e -> e.contains("rule '3' card") && e.contains("Unknown kind STICKER"))
                .anyMatch(e -> e.contains("scene '1' start card") && e.contains("not PURPLE"))
                .noneMatch(e -> e.contains("rule '4'"));
    }

    @Test
    void invalidTriggers_areRejected() {
        RuleDocument unknown = rule("1", 0, trigger("TAG_SCANNED"), null, List.of(), STAY);
        RuleDocument timerNoSeconds = rule("2", 1, trigger("TIMER_ELAPSED"), null, List.of(), STAY);
        RuleDocument secondsOnScan = rule("3", 2, new TriggerDocument("SCAN", new CardDocument("COLOURED_CARD", "RED"), 10), null, List.of(), STAY);
        RuleDocument cardOnEnter = rule("4", 3, new TriggerDocument("SCENE_ENTERED", new CardDocument("COLOURED_CARD", "RED"), null), null, List.of(), STAY);
        RuleDocument sessionOnSecondScene = rule("5", 0, trigger("SESSION_STARTED"), null, List.of(), STAY);
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(), List.of(unknown, timerNoSeconds, secondsOnScan, cardOnEnter)),
                scene("2", false, List.of(), List.of(sessionOnSecondScene))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("rule '1' trigger 'TAG_SCANNED' is not valid"))
                .anyMatch(e -> e.contains("rule '2'") && e.contains("needs seconds > 0"))
                .anyMatch(e -> e.contains("rule '3'") && e.contains("can't have seconds"))
                .anyMatch(e -> e.contains("rule '4'") && e.contains("can't have a card (only SCAN)"))
                .anyMatch(e -> e.contains("rule '5'") && e.contains("only allowed on the start scene"));
    }

    @Test
    void invalidConditions_areRejected() {
        RuleDocument undeclared = rule("1", 0, trigger("SCENE_ENTERED"), new RuleCondition("VAR_CMP", "score", "GTE", "1"), List.of(), STAY);
        RuleDocument wrongKindAndOp = rule("2", 1, trigger("SCENE_ENTERED"), new RuleCondition("VAR_CMP", "seen", "ABOUT", "x"), List.of(), STAY);
        RuleDocument badFlag = rule("3", 2, trigger("SCENE_ENTERED"), new RuleCondition("FLAG_IS", "seen", null, "maybe"), List.of(), STAY);
        RuleDocument unknownType = rule("4", 3, trigger("SCENE_ENTERED"), new RuleCondition("ALWAYS", null, null, null), List.of(), STAY);
        ExperienceDocument document = withVariables(List.of(
                scene("1", true, List.of(), List.of(undeclared, wrongKindAndOp, badFlag, unknownType))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("rule '1'") && e.contains("'score', which is not declared"))
                .anyMatch(e -> e.contains("rule '2'") && e.contains("needs a NUMBER variable, but 'seen' is a FLAG"))
                .anyMatch(e -> e.contains("rule '2'") && e.contains("op 'ABOUT' is not valid"))
                .anyMatch(e -> e.contains("rule '2'") && e.contains("value 'x' is not an integer"))
                .anyMatch(e -> e.contains("rule '3'") && e.contains("not true or false"))
                .anyMatch(e -> e.contains("rule '4' condition 1 type 'ALWAYS' is not valid"));
    }

    @Test
    void compoundConditions_areValidWhenEachOneIs() {
        // MIET's hidden link: only once both tracks are played.
        RuleDocument both = ruleWithConditions("1", 0, trigger("SCENE_ENTERED"), List.of(
                new RuleCondition("FLAG_IS", "seen", null, "true"),
                new RuleCondition("VAR_CMP", "correct", "GTE", "2")), List.of(reply("green")), STAY);
        ExperienceDocument document = withVariables(List.of(scene("1", true, List.of(), List.of(both))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).isEmpty();
    }

    @Test
    void compoundConditions_reportTheBrokenOneByNumber() {
        RuleDocument secondBad = ruleWithConditions("1", 0, trigger("SCENE_ENTERED"), List.of(
                new RuleCondition("FLAG_IS", "seen", null, "true"),
                new RuleCondition("VAR_CMP", "correct", "ABOUT", "2")), List.of(), STAY);
        List<RuleCondition> withEmpty = new ArrayList<>();
        withEmpty.add(null);
        RuleDocument emptyOne = ruleWithConditions("2", 1, trigger("SCENE_ENTERED"), withEmpty, List.of(), STAY);
        RuleDocument noList = ruleWithConditions("3", 2, trigger("SCENE_ENTERED"), null, List.of(), STAY);
        ExperienceDocument document = withVariables(List.of(
                scene("1", true, List.of(), List.of(secondBad, emptyOne, noList))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("rule '1' condition 2 op 'ABOUT' is not valid"))
                .noneMatch(e -> e.contains("rule '1' condition 1"))
                .anyMatch(e -> e.contains("rule '2' condition 1 is empty"))
                .anyMatch(e -> e.contains("rule '3' conditions must be a list"));
    }

    @Test
    void invalidEffects_areRejected() {
        RuleEffect flagOnNumber = new RuleEffect("SET_FLAG", "correct", "true", null, null, null, null, null, null, null);
        RuleEffect replyNoColor = new RuleEffect("REPLY", null, null, null, null, "Correct!", null, null, null, null);
        RuleEffect addNoAmount = new RuleEffect("ADD_NUMBER", "correct", null, null, null, null, null, null, null, null);
        RuleEffect unknown = new RuleEffect("CONFETTI", null, null, null, null, null, null, null, null, null);
        RuleDocument rule = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(flagOnNumber, replyNoColor, addNoAmount, unknown), STAY);
        RuleDocument noEffects = rule("2", 1, trigger("SCENE_ENTERED"), null, null, STAY);
        ExperienceDocument document = withVariables(List.of(scene("1", true, List.of(), List.of(rule, noEffects))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("effect 1") && e.contains("needs a FLAG variable, but 'correct' is a NUMBER"))
                .anyMatch(e -> e.contains("effect 2 REPLY needs a color"))
                .anyMatch(e -> e.contains("effect 3 ADD_NUMBER needs an amount"))
                .anyMatch(e -> e.contains("effect 4 type 'CONFETTI' is not valid"))
                .anyMatch(e -> e.contains("rule '2' has no effects list"));
    }

    @Test
    void invalidDestinations_areRejected() {
        RuleDocument stayWithTarget = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(), new DestinationDocument("STAY", "1", null));
        RuleDocument noDestination = rule("2", 1, trigger("SCENE_ENTERED"), null, List.of(), null);
        RuleDocument unknown = rule("3", 2, trigger("SCENE_ENTERED"), null, List.of(), new DestinationDocument("GO_TO_SCENE", null, null));
        ExperienceDocument document = document(List.of(scene("1", true, List.of(), List.of(stayWithTarget, noDestination, unknown))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("rule '1' destination STAY can't have a target scene"))
                .anyMatch(e -> e.contains("rule '2' has no destination"))
                .anyMatch(e -> e.contains("rule '3' destination 'GO_TO_SCENE' is not valid"));
    }

    @Test
    void twoRulesAtTheSamePosition_areRejected_becauseTheBoxRunsOnlyTheFirstMatch() {
        RuleDocument red = rule("1", 1, scan(new CardDocument("COLOURED_CARD", "RED")), null, List.of(), goTo("2"));
        RuleDocument other = rule("2", 1, trigger("SCAN_OTHER"), null, List.of(), STAY);
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(), List.of(red, other)),
                scene("2", false, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).containsExactly("rule '2' in scene '1' has position 1, the same as another rule in the scene");
    }

    @Test
    void twoBlocksOrTwoScenesAtTheSamePosition_areRejected() {
        BlockDocument first = new BlockDocument("1", "TEXT", 0, "{}", null);
        BlockDocument second = new BlockDocument("2", "TEXT", 0, "{}", null);
        ExperienceDocument document = document(List.of(
                new SceneDocument("1", "Start", 0, true, null, List.of(first, second), List.of()),
                new SceneDocument("2", "Next", 0, false, null, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).contains(
                "block '2' in scene '1' has position 0, the same as another block in the scene",
                "scene '2' has position 0, the same as another scene");
    }

    @Test
    void theSamePositionInDifferentScenes_isFine_andANegativeOneIsRejected() {
        RuleDocument inFirst = rule("1", 0, trigger("SCAN_OTHER"), null, List.of(), goTo("2"));
        RuleDocument inSecond = rule("2", 0, trigger("SCAN_OTHER"), null, List.of(), STAY);
        RuleDocument negative = rule("3", -1, trigger("SCENE_ENTERED"), null, List.of(), STAY);
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(), List.of(inFirst)),
                scene("2", false, List.of(), List.of(inSecond, negative))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).containsExactly("rule '3' in scene '2' needs a position of 0 or more, not -1");
    }

    @Test
    void randomDestination_isValidWithTwoOrMoreScenes() {
        // MIET's dice: the sixth face lets the Box pick one of the key scenes.
        RuleDocument dice = rule("1", 0, scan(new CardDocument("COLOURED_CARD", "RED")), null, List.of(), random(List.of("2", "3")));
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(), List.of(dice)),
                scene("2", false, List.of(), List.of()),
                scene("3", false, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).isEmpty();
    }

    @Test
    void invalidRandomDestinations_areRejected() {
        RuleDocument oneScene = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(), random(List.of("2")));
        RuleDocument noList = rule("2", 1, trigger("SCENE_ENTERED"), null, List.of(), random(null));
        RuleDocument unknownAndTwice = rule("3", 2, trigger("SCENE_ENTERED"), null, List.of(), random(List.of("2", "99", "2")));
        RuleDocument singleTargetToo = rule("4", 3, trigger("SCENE_ENTERED"), null, List.of(),
                new DestinationDocument("GO_TO_RANDOM", "2", List.of("1", "2")));
        RuleDocument listOnGoTo = rule("5", 4, trigger("SCENE_ENTERED"), null, List.of(),
                new DestinationDocument("GO_TO", "2", List.of("1", "2")));
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(), List.of(oneScene, noList, unknownAndTwice, singleTargetToo, listOnGoTo)),
                scene("2", false, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("rule '1' destination GO_TO_RANDOM needs at least 2 target_scene_keys"))
                .anyMatch(e -> e.contains("rule '2' destination GO_TO_RANDOM needs at least 2 target_scene_keys"))
                .anyMatch(e -> e.contains("rule '3' target_scene_keys '99' does not resolve"))
                .anyMatch(e -> e.contains("rule '3' target_scene_keys '2' is listed more than once"))
                .anyMatch(e -> e.contains("rule '4' destination GO_TO_RANDOM can't have a target scene (only GO_TO)"))
                .anyMatch(e -> e.contains("rule '5' destination GO_TO can't have target scenes (only GO_TO_RANDOM)"));
    }

    @Test
    void rulesAfterACatchAll_areAccepted() {
        // The Box tries SCAN rules before SCAN_OTHER whatever their position, so this order is fine. A catch-all
        // shadowed by an earlier one is a publish gap (ExperienceGaps), not a save error.
        RuleDocument catchAll = rule("1", 0, trigger("SCAN_OTHER"), null, List.of(), STAY);
        RuleDocument scanAfter = rule("2", 1, scan(new CardDocument("COLOURED_CARD", "RED")), null, List.of(), STAY);
        RuleDocument secondCatchAll = rule("3", 2, trigger("SCAN_OTHER"), null, List.of(), STAY);
        ExperienceDocument document = document(List.of(scene("1", true, List.of(), List.of(catchAll, scanAfter, secondCatchAll))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).noneMatch(e -> e.contains("can never run"));
    }

    @Test
    void replyColour_mustBeACardColour_inAnyCase() {
        RuleEffect lower = new RuleEffect("REPLY", null, null, null, "green", "Correct!", null, null, null, null);
        RuleEffect upper = new RuleEffect("REPLY", null, null, null, "YELLOW", null, null, null, null, null);
        RuleEffect banana = new RuleEffect("REPLY", null, null, null, "banana", "Wrong", null, null, null, null);
        RuleDocument rule = rule("1", 0, trigger("SCENE_ENTERED"), null, List.of(lower, upper, banana), STAY);
        ExperienceDocument document = document(List.of(scene("1", true, List.of(), List.of(rule))));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).containsExactly(
                "rule '1' effect 3 REPLY color 'banana' is not valid (red, green, yellow or white)");
    }

    @Test
    void zeroStartScenes_isRejected() {
        ExperienceDocument document = document(List.of(
                scene("1", false, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("exactly one scene must have is_start"));
    }

    @Test
    void twoStartScenes_isRejected() {
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(), List.of()),
                scene("2", true, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).anyMatch(e -> e.contains("exactly one scene must have is_start"));
    }

    @Test
    void startCardOnASceneThatIsNotTheStartScene_isRejected() {
        SceneDocument start = new SceneDocument("1", "Start", 0, true, new CardDocument("COLOURED_CARD", "RED"),
                List.of(), List.of());
        SceneDocument second = new SceneDocument("2", "Second", 1, false, new CardDocument("COLOURED_CARD", "GREEN"),
                List.of(), List.of());

        ExperienceValidationResult result = validator.validate(document(List.of(start, second)), EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors()).containsExactly(
                "scene '2' has a start card, but only the start scene can have one");
    }

    @Test
    void newKeyBehindProjectCounter_isRejected() {
        ExperienceWriteContext context = new ExperienceWriteContext(Set.of(), Set.of(), Set.of(), 5, 1, 1, null, Map.of());
        ExperienceDocument document = document(List.of(
                scene("3", true, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.errors()).anyMatch(e -> e.contains("scene_key") && e.contains("behind the project's counter"));
    }

    @Test
    void newKeyAtOrAheadOfProjectCounter_isValid() {
        ExperienceWriteContext context = new ExperienceWriteContext(Set.of(), Set.of(), Set.of(), 5, 1, 1, null, Map.of());
        ExperienceDocument document = document(List.of(
                scene("5", true, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.isValid()).isTrue();
    }

    @Test
    void existingKeyBehindProjectCounter_isExemptFromFreshnessCheck() {
        // "1" already exists (this write is just updating it), so the counter having moved
        // past it doesn't make it stale - only a genuinely NEW key must be ahead of the counter.
        ExperienceWriteContext context = new ExperienceWriteContext(Set.of("1"), Set.of(), Set.of(), 5, 1, 1, null, Map.of());
        ExperienceDocument document = document(List.of(
                scene("1", true, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, context);

        assertThat(result.isValid()).isTrue();
    }

    @Test
    void multipleProblems_areAllReportedTogether() {
        ExperienceDocument document = document(List.of(
                scene("1", false, List.of(), List.of()),
                scene("1", false, List.of(), List.of())));

        ExperienceValidationResult result = validator.validate(document, EMPTY_PROJECT_CONTEXT);

        assertThat(result.errors())
                .anyMatch(e -> e.contains("used more than once"))
                .anyMatch(e -> e.contains("exactly one scene must have is_start"));
    }

    // Each scene made in a test gets the next position, as the editor sends them (positions must differ).
    private int nextScenePosition = 0;

    private SceneDocument scene(String sceneKey, boolean isStart, List<BlockDocument> blocks, List<RuleDocument> rules) {
        return new SceneDocument(sceneKey, "Scene " + sceneKey, nextScenePosition++, isStart, null, blocks, rules);
    }

    private BlockDocument block(String blockKey) {
        return new BlockDocument(blockKey, "TEXT", 0, "{}", null);
    }

    // Most rules here have one condition or none (null).
    private RuleDocument rule(String ruleKey, int position, TriggerDocument trigger, RuleCondition condition,
                              List<RuleEffect> effects, DestinationDocument destination) {
        return ruleWithConditions(ruleKey, position, trigger, condition == null ? List.of() : List.of(condition), effects,
                destination);
    }

    private RuleDocument ruleWithConditions(String ruleKey, int position, TriggerDocument trigger,
                                            List<RuleCondition> conditions, List<RuleEffect> effects, DestinationDocument destination) {
        return new RuleDocument(ruleKey, position, trigger, conditions, effects, destination);
    }

    private static final DestinationDocument STAY = new DestinationDocument("STAY", null, null);
    private static final DestinationDocument END = new DestinationDocument("END", null, null);

    private static DestinationDocument goTo(String sceneKey) {
        return new DestinationDocument("GO_TO", sceneKey, null);
    }

    private static DestinationDocument random(List<String> sceneKeys) {
        return new DestinationDocument("GO_TO_RANDOM", null, sceneKeys);
    }

    private static TriggerDocument trigger(String type) {
        return new TriggerDocument(type, null, null);
    }

    private static TriggerDocument scan(CardDocument card) {
        return new TriggerDocument("SCAN", card, null);
    }

    private static RuleEffect reply(String color) {
        return new RuleEffect("REPLY", null, null, null, color, "text", null, null, null, null);
    }

    private static RuleEffect addNumber(String variable, int amount) {
        return new RuleEffect("ADD_NUMBER", variable, null, amount, null, null, null, null, null, null);
    }

    // The Quiz's variables, plus a flag.
    private static ExperienceDocument withVariables(List<SceneDocument> scenes) {
        return new ExperienceDocument("DISPLAY", VALID_FLOW, List.of(
                new VariableDocument("correct", "NUMBER", "0"),
                new VariableDocument("wrong", "NUMBER", "0"),
                new VariableDocument("seen", "FLAG", "false")), scenes);
    }
}
