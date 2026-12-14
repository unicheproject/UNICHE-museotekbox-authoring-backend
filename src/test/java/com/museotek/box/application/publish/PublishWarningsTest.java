package com.museotek.box.application.publish;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.experience.ExperienceFlow;
import com.museotek.box.domain.experience.ExperienceOutput;
import com.museotek.box.domain.rule.Rule;
import com.museotek.box.domain.rule.RuleDestination;
import com.museotek.box.domain.rule.RuleEffect;
import com.museotek.box.domain.rule.RuleTrigger;
import com.museotek.box.domain.scanobject.CardRef;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.domain.scene.Scene;
import com.museotek.box.infrastructure.repository.ExperienceFlowRepository;
import com.museotek.box.infrastructure.repository.RuleRepository;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import com.museotek.box.infrastructure.repository.SceneRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublishWarningsTest {

    private static final String NO_EXIT = "the organisation has no Exit card, so visitors can't leave a visit before it ends";

    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final SceneRepository sceneRepository = mock(SceneRepository.class);
    private final RuleRepository ruleRepository = mock(RuleRepository.class);
    private final ExperienceFlowRepository experienceFlowRepository = mock(ExperienceFlowRepository.class);
    private final PublishWarnings publishWarnings =
            new PublishWarnings(scanObjectRepository, sceneRepository, ruleRepository, experienceFlowRepository);

    private final UUID orgId = UUID.randomUUID();
    private final UUID projectId = UUID.randomUUID();

    @Test
    void orgWithoutATaggedExitCard_isWarned() {
        when(scanObjectRepository.findByOrgId(orgId)).thenReturn(List.of(card(CardKind.ACTION_ROLE, "EXIT", null)));

        assertThat(publishWarnings.find(orgId, projectId)).containsExactly(NO_EXIT);
    }

    @Test
    void cardsTheExperienceUses_withNoTaggedCardToMatch_areWarned_onceEach() {
        when(scanObjectRepository.findByOrgId(orgId)).thenReturn(List.of(
                card(CardKind.ACTION_ROLE, "EXIT", "04E1"), card(CardKind.COLOURED_CARD, "RED", "04A1"),
                card(CardKind.COLOURED_CARD, "GREEN", null)));
        Scene start = new Scene();
        start.setId(1L);
        start.setStartCard(new CardRef(CardKind.COLOURED_CARD, "RED"));
        when(sceneRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of(start));
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                rule(new CardRef(CardKind.COLOURED_CARD, "GREEN")), rule(new CardRef(CardKind.COLOURED_CARD, "GREEN")),
                rule(new CardRef(CardKind.ACTION_ROLE, "EXIT")), rule(null)));

        assertThat(publishWarnings.find(orgId, projectId)).containsExactly(
                "no card with an RFID tag is COLOURED_CARD/GREEN, so nothing on a Box can trigger it yet");
    }

    @Test
    void sceneWaitingForAnswerCardsAndRightOrWrong_isWarned() {
        when(scanObjectRepository.findByOrgId(orgId)).thenReturn(List.of(
                card(CardKind.ACTION_ROLE, "EXIT", "04E1"), card(CardKind.ACTION_ROLE, "A", "04A1"),
                card(CardKind.ACTION_ROLE, "B", "04B1"), card(CardKind.ACTION_ROLE, "RIGHT", "04C1"),
                card(CardKind.ACTION_ROLE, "D", "04D1"), card(CardKind.ACTION_ROLE, "WRONG", "04F1")));
        Scene mixed = scene(1L, "1", "Mixed");
        Scene answers = scene(2L, "2", "Answers");
        Scene rightOrWrong = scene(3L, "3", "Right or wrong");
        Scene fourth = scene(4L, "4", "Fourth answer");
        when(sceneRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of(mixed, answers, rightOrWrong, fourth));
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                rule(mixed, "A"), rule(mixed, "RIGHT"),
                rule(answers, "A"), rule(answers, "B"),
                rule(rightOrWrong, "RIGHT"), rule(rightOrWrong, "EXIT"),
                rule(fourth, "D"), rule(fourth, "WRONG")));

        assertThat(publishWarnings.find(orgId, projectId)).containsExactly(
                "scene '1' (Mixed) waits for both answer cards (A, B, C, D) and RIGHT/WRONG cards, but a scene usually asks one kind of question",
                "scene '4' (Fourth answer) waits for both answer cards (A, B, C, D) and RIGHT/WRONG cards, but a scene usually asks one kind of question");
    }

    @Test
    void boxOnlyReplyWithNoSoundOrBoxVideo_isWarned_butNotOnADisplay() {
        when(scanObjectRepository.findByOrgId(orgId)).thenReturn(List.of(card(CardKind.ACTION_ROLE, "EXIT", "04E1")));
        Scene start = scene(1L, "1", "Start");
        start.setStartCard(null);
        when(sceneRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of(start));
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                reply(start, "1", null, null), reply(start, "2", "a6f0c1d2-0000-0000-0000-000000000001", null),
                reply(start, "3", null, "a6f0c1d2-0000-0000-0000-000000000002")));
        String silent = "rule '1' in scene '1' replies with no sound or Box video, so on a Box without a screen the"
                + " visitor may get no reply";

        when(experienceFlowRepository.findById(projectId)).thenReturn(Optional.of(flow(ExperienceOutput.BOX)));
        assertThat(publishWarnings.find(orgId, projectId)).containsExactly(silent);

        when(experienceFlowRepository.findById(projectId)).thenReturn(Optional.of(flow(ExperienceOutput.DISPLAY)));
        assertThat(publishWarnings.find(orgId, projectId)).isEmpty();
    }

    @Test
    void scenesNoRuleLeadsTo_fromTheStartScene_areWarned() {
        when(scanObjectRepository.findByOrgId(orgId)).thenReturn(List.of(
                card(CardKind.ACTION_ROLE, "EXIT", "04E1"), card(CardKind.ACTION_ROLE, "A", "04A1")));
        Scene start = scene(1L, "1", "Start");
        start.setStart(true);
        Scene roomA = scene(2L, "2", "Room A");
        Scene roomB = scene(3L, "3", "Room B");
        Scene roomC = scene(4L, "4", "Room C");
        Scene orphan = scene(5L, "5", "Orphan");
        Scene onlyFromOrphan = scene(6L, "6", "Only from orphan");
        when(sceneRepository.findByProjectIdOrderByPositionAsc(projectId))
                .thenReturn(List.of(start, roomA, roomB, roomC, orphan, onlyFromOrphan));
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(
                goTo(start, "2"), random(roomA, List.of("3", "4")), goTo(roomB, "1"), goTo(orphan, "6"),
                goTo(onlyFromOrphan, "5")));

        assertThat(publishWarnings.find(orgId, projectId)).containsExactly(
                "scene '5' (Orphan) can't be reached: no rule leads to it from the start scene, so no visitor will see it",
                "scene '6' (Only from orphan) can't be reached: no rule leads to it from the start scene, so no visitor"
                        + " will see it");
    }

    @Test
    void startCardOnASceneThatIsNotTheStartScene_isNotWarnedAbout() {
        when(scanObjectRepository.findByOrgId(orgId)).thenReturn(List.of(
                card(CardKind.ACTION_ROLE, "EXIT", "04E1"), card(CardKind.ACTION_ROLE, "A", "04A1")));
        Scene start = scene(1L, "1", "Start");
        start.setStart(true);
        Scene second = scene(2L, "2", "Second");
        second.setStartCard(new CardRef(CardKind.COLOURED_CARD, "RED"));
        when(sceneRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of(start, second));
        when(ruleRepository.findBySceneIdInOrderByPositionAsc(anyCollection())).thenReturn(List.of(goTo(start, "2")));

        assertThat(publishWarnings.find(orgId, projectId)).isEmpty();
    }

    private static Rule goTo(Scene scene, String target) {
        Rule rule = new Rule();
        rule.setScene(scene);
        rule.setDestinationType(RuleDestination.GO_TO);
        rule.setTargetSceneKey(target);
        return rule;
    }

    private static Rule random(Scene scene, List<String> targets) {
        Rule rule = new Rule();
        rule.setScene(scene);
        rule.setDestinationType(RuleDestination.GO_TO_RANDOM);
        rule.setTargetSceneKeys(targets);
        return rule;
    }

    private static ExperienceFlow flow(ExperienceOutput output) {
        ExperienceFlow flow = new ExperienceFlow();
        flow.setOutput(output);
        return flow;
    }

    private static Rule reply(Scene scene, String key, String audio, String boxVideo) {
        Rule rule = new Rule();
        rule.setScene(scene);
        rule.setRuleKey(key);
        rule.setTriggerType(RuleTrigger.SCENE_ENTERED);
        rule.setEffects(List.of(new RuleEffect("REPLY", null, null, null, null, "Hi", null, audio, boxVideo, null)));
        return rule;
    }

    private static Scene scene(Long id, String key, String name) {
        Scene scene = new Scene();
        scene.setId(id);
        scene.setSceneKey(key);
        scene.setName(name);
        scene.setStartCard(new CardRef(CardKind.ACTION_ROLE, "A"));
        return scene;
    }

    private static Rule rule(Scene scene, String actionRole) {
        Rule rule = rule(new CardRef(CardKind.ACTION_ROLE, actionRole));
        rule.setScene(scene);
        return rule;
    }

    private static ScanObject card(CardKind kind, String type, String rfidTag) {
        ScanObject card = new ScanObject();
        card.setKind(kind);
        card.setType(type);
        card.setRfidTag(rfidTag);
        return card;
    }

    private static Rule rule(CardRef card) {
        Rule rule = new Rule();
        rule.setCard(card);
        return rule;
    }
}
