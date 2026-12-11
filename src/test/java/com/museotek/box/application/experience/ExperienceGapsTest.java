package com.museotek.box.application.experience;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.rule.Rule;
import com.museotek.box.domain.rule.RuleCondition;
import com.museotek.box.domain.rule.RuleDestination;
import com.museotek.box.domain.rule.RuleEffect;
import com.museotek.box.domain.rule.RuleTrigger;
import com.museotek.box.domain.scanobject.CardRef;
import com.museotek.box.domain.scene.Scene;
import com.museotek.box.infrastructure.repository.BlockRepository;
import com.museotek.box.infrastructure.repository.RuleRepository;
import com.museotek.box.infrastructure.repository.SceneRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExperienceGapsTest {

    private final SceneRepository sceneRepository = mock(SceneRepository.class);
    private final BlockRepository blockRepository = mock(BlockRepository.class);
    private final RuleRepository ruleRepository = mock(RuleRepository.class);
    private final ExperienceGaps gaps = new ExperienceGaps(sceneRepository, blockRepository, ruleRepository);

    private final UUID projectId = UUID.randomUUID();

    @Test
    void neverSaved_isAGap() {
        when(sceneRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of());

        assertThat(gaps.find(projectId)).containsExactly("the experience has not been saved yet");
    }

    @Test
    void complete_hasNoGaps() {
        Scene start = scene(1L, "1", "Start", true, card(7L));
        Scene video = scene(2L, "2", "Film", false, null);
        stubScenes(start, video);
        when(blockRepository.findSceneIdsWithVideo(anyCollection())).thenReturn(List.of(2L));
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                rule(start, "1", RuleTrigger.SCAN, card(8L), List.of(boxAudio("a6f0c1d2-0000-0000-0000-000000000001"))),
                rule(video, "2", RuleTrigger.VIDEO_ENDED, null, List.of())));

        assertThat(gaps.find(projectId)).isEmpty();
    }

    @Test
    void startSceneWithoutStartCard_isAGap() {
        stubScenes(scene(1L, "1", "Start", true, null));

        assertThat(gaps.find(projectId)).containsExactly("scene '1' (Start) is the start scene but has no start card");
    }

    @Test
    void mediaBlockWithoutFile_isAGap() {
        stubScenes(scene(1L, "1", "Start", true, card(7L)));
        when(blockRepository.findMediaBlockKeysWithoutMedia(anyCollection())).thenReturn(List.of("4"));

        assertThat(gaps.find(projectId)).containsExactly("block '4' has no file chosen");
    }

    @Test
    void ruleGaps_areReported() {
        Scene start = scene(1L, "1", "Start", true, card(7L));
        stubScenes(start);
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                rule(start, "1", RuleTrigger.SCAN, null, List.of()),
                rule(start, "2", RuleTrigger.VIDEO_ENDED, null, List.of()),
                rule(start, "3", RuleTrigger.SCENE_ENTERED, null, List.of(boxAudio(null)))));

        assertThat(gaps.find(projectId)).containsExactly(
                "rule '1' in scene '1' (Start) waits for a card, but no card is chosen",
                "rule '2' in scene '1' (Start) waits for a video to end, but the scene plays no video",
                "rule '3' in scene '1' (Start) plays a sound on the Box, but no sound is chosen");
    }

    @Test
    void specialCards_inTheWrongPlace_areGaps() {
        CardRef exit = new CardRef(CardKind.ACTION_ROLE, "EXIT");
        CardRef right = new CardRef(CardKind.ACTION_ROLE, "RIGHT");
        Scene start = scene(1L, "1", "Start", true, exit);
        Scene other = scene(2L, "2", "Quiz", true, right);
        stubScenes(start, other);
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                rule(start, "1", RuleTrigger.SCAN, exit, List.of()),
                rule(start, "2", RuleTrigger.SCAN, right, List.of())));

        assertThat(gaps.find(projectId)).containsExactly(
                "scene '1' (Start) starts with the EXIT card, an action role that behaves the same in every experience",
                "scene '2' (Quiz) starts with the RIGHT card, an action role that behaves the same in every experience",
                "rule '1' in scene '1' (Start) waits for the Exit card, which always ends the visit instead");
    }

    @Test
    void scanRuleAnEarlierRuleAlwaysRunsBefore_isAGap() {
        Scene start = scene(1L, "1", "Start", true, card(7L));
        Scene other = scene(2L, "2", "Quiz", false, null);
        stubScenes(start, other);
        RuleCondition twoCorrect = new RuleCondition("VAR_CMP", "correct", "GTE", "2");
        RuleCondition helped = new RuleCondition("FLAG_IS", "helped", null, "true");
        CardRef a = new CardRef(CardKind.ACTION_ROLE, "A");
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                scanRule(start, "1", a, List.of(twoCorrect)),
                scanRule(start, "2", a, List.of()),
                // Same card, same conditions in another order: rule 1 always runs first.
                scanRule(start, "3", a, List.of(helped, twoCorrect)),
                // Rule 2 has no conditions, so it runs before this one every time.
                scanRule(start, "4", a, List.of(helped)),
                // Another card, or another scene: nothing runs before them.
                scanRule(start, "5", new CardRef(CardKind.ACTION_ROLE, "B"), List.of()),
                scanRule(other, "6", a, List.of())));

        assertThat(gaps.find(projectId)).containsExactly(
                "rule '3' in scene '1' (Start) never runs: rule '1' waits for the same card before it and runs whenever this one would",
                "rule '4' in scene '1' (Start) never runs: rule '2' waits for the same card before it and runs whenever this one would");
    }

    @Test
    void scanRuleWithAConditionTheEarlierLacks_isNotAGap() {
        Scene start = scene(1L, "1", "Start", true, card(7L));
        stubScenes(start);
        CardRef a = new CardRef(CardKind.ACTION_ROLE, "A");
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                scanRule(start, "1", a, List.of(new RuleCondition("VAR_CMP", "correct", "GTE", "2"))),
                scanRule(start, "2", a, List.of())));

        assertThat(gaps.find(projectId)).isEmpty();
    }

    @Test
    void catchAllAnEarlierCatchAllAlwaysRunsBefore_isAGap_butAScanRuleAfterACatchAllIsNot() {
        Scene start = scene(1L, "1", "Start", true, card(7L));
        stubScenes(start);
        RuleCondition firstTry = new RuleCondition("VAR_CMP", "tries", "EQ", "0");
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                catchAll(start, "1", List.of(firstTry)),
                scanRule(start, "2", new CardRef(CardKind.ACTION_ROLE, "A"), List.of()),
                catchAll(start, "3", List.of()),
                catchAll(start, "4", List.of(firstTry))));

        assertThat(gaps.find(projectId)).containsExactly(
                "rule '4' in scene '1' (Start) never runs: the catch-all rule '1' comes before it and runs whenever this one would");
    }

    private static Rule catchAll(Scene scene, String key, List<RuleCondition> conditions) {
        Rule rule = rule(scene, key, RuleTrigger.SCAN_OTHER, null, List.of());
        rule.setConditions(conditions);
        return rule;
    }

    private static Rule scanRule(Scene scene, String key, CardRef card, List<RuleCondition> conditions) {
        Rule rule = rule(scene, key, RuleTrigger.SCAN, card, List.of());
        rule.setConditions(conditions);
        return rule;
    }

    private void stubScenes(Scene... scenes) {
        when(sceneRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of(scenes));
    }

    private static Scene scene(Long id, String key, String name, boolean start, CardRef startCard) {
        Scene scene = new Scene();
        scene.setId(id);
        scene.setSceneKey(key);
        scene.setName(name);
        scene.setStart(start);
        scene.setStartCard(startCard);
        return scene;
    }

    // A different colour per number, so cards can be told apart.
    private static CardRef card(Long n) {
        return new CardRef(CardKind.COLOURED_CARD, List.of("RED", "GREEN", "YELLOW", "WHITE").get((int) (n % 4)));
    }

    private static Rule rule(Scene scene, String key, RuleTrigger trigger, CardRef card, List<RuleEffect> effects) {
        Rule rule = new Rule();
        rule.setScene(scene);
        rule.setRuleKey(key);
        rule.setTriggerType(trigger);
        rule.setCard(card);
        rule.setEffects(effects);
        rule.setDestinationType(RuleDestination.STAY);
        return rule;
    }

    private static RuleEffect boxAudio(String url) {
        return new RuleEffect("BOX_AUDIO", null, null, null, null, null, null, null, null, url);
    }
}
