package com.museotek.box.application.publish;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.experience.ExperienceFlow;
import com.museotek.box.domain.experience.ExperienceOutput;
import com.museotek.box.domain.rule.Rule;
import com.museotek.box.domain.rule.RuleDestination;
import com.museotek.box.domain.rule.RuleEffect;
import com.museotek.box.domain.scanobject.ActionRole;
import com.museotek.box.domain.scanobject.CardRef;
import com.museotek.box.domain.scene.Scene;
import com.museotek.box.infrastructure.repository.ExperienceFlowRepository;
import com.museotek.box.infrastructure.repository.RuleRepository;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import com.museotek.box.infrastructure.repository.SceneRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Things worth fixing that don't stop a publish, unlike gaps ({@code ExperienceGaps}). Most depend on the
 * organisation's cards, so they can appear or go away without a new publish.
 * <ul>
 *   <li>the organisation has no tagged EXIT card, so a visitor can't leave a visit before it ends;</li>
 *   <li>the experience starts with, or waits for, a kind of card no tagged card matches yet, so nothing on a Box
 *       can trigger it;</li>
 *   <li>a scene waits for both answer cards (A, B, C, D) and RIGHT/WRONG cards: a scene usually asks one kind of
 *       question, so mixing them is probably a mistake;</li>
 *   <li>a scene no rule leads to, starting from the start scene, so no visitor ever sees it;</li>
 *   <li>a Box-only experience has a REPLY with no sound or Box video: without a screen the Box may have nothing to
 *       show for it (depends on what the Box can output, still to agree with the Box team).</li>
 * </ul>
 */
@Component
public class PublishWarnings {

    private static final CardRef EXIT = new CardRef(CardKind.ACTION_ROLE, ActionRole.EXIT.name());
    private static final Set<String> ANSWERS = Set.of(ActionRole.A.name(), ActionRole.B.name(), ActionRole.C.name(), ActionRole.D.name());
    private static final Set<String> RIGHT_OR_WRONG = Set.of(ActionRole.RIGHT.name(), ActionRole.WRONG.name());

    private final ScanObjectRepository scanObjectRepository;
    private final SceneRepository sceneRepository;
    private final RuleRepository ruleRepository;
    private final ExperienceFlowRepository experienceFlowRepository;

    public PublishWarnings(ScanObjectRepository scanObjectRepository, SceneRepository sceneRepository,
                           RuleRepository ruleRepository, ExperienceFlowRepository experienceFlowRepository) {
        this.scanObjectRepository = scanObjectRepository;
        this.sceneRepository = sceneRepository;
        this.ruleRepository = ruleRepository;
        this.experienceFlowRepository = experienceFlowRepository;
    }

    public List<String> find(UUID orgId, UUID projectId) {
        Set<CardRef> tagged = scanObjectRepository.findByOrgId(orgId).stream()
                .filter(card -> card.getRfidTag() != null)
                .map(card -> new CardRef(card.getKind(), card.getType()))
                .collect(Collectors.toSet());

        List<String> warnings = new ArrayList<>();
        if (!tagged.contains(EXIT)) {
            warnings.add("the organisation has no Exit card, so visitors can't leave a visit before it ends");
        }

        List<Scene> scenes = sceneRepository.findByProjectIdOrderByPositionAsc(projectId);
        Set<CardRef> used = new LinkedHashSet<>();
        // only the start scene's: a start card elsewhere (saved before saves refused it) is never used
        scenes.stream().filter(Scene::isStart).map(Scene::getStartCard).forEach(used::add);
        List<Long> sceneIds = scenes.stream().map(Scene::getId).toList();
        List<Rule> rules = ruleRepository.findBySceneIdInOrderByPositionAsc(sceneIds);
        rules.stream().map(Rule::getCard).forEach(used::add);
        used.remove(null);
        used.remove(EXIT);
        for (CardRef card : used) {
            if (!tagged.contains(card)) {
                warnings.add("no card with an RFID tag is " + card + ", so nothing on a Box can trigger it yet");
            }
        }

        Set<Long> scenesWithAnswers = scenesWaitingFor(rules, ANSWERS);
        Set<Long> scenesWithRightOrWrong = scenesWaitingFor(rules, RIGHT_OR_WRONG);
        for (Scene scene : scenes) {
            if (scenesWithAnswers.contains(scene.getId()) && scenesWithRightOrWrong.contains(scene.getId())) {
                warnings.add("scene '" + scene.getSceneKey() + "' (" + scene.getName() + ") waits for both answer cards"
                        + " (A, B, C, D) and RIGHT/WRONG cards, but a scene usually asks one kind of question");
            }
        }

        for (Scene scene : unreachableScenes(scenes, rules)) {
            warnings.add("scene '" + scene.getSceneKey() + "' (" + scene.getName() + ") can't be reached: no rule leads"
                    + " to it from the start scene, so no visitor will see it");
        }

        ExperienceFlow flow = experienceFlowRepository.findById(projectId).orElse(null);
        if (flow != null && flow.getOutput() == ExperienceOutput.BOX) {
            for (Rule rule : rules) {
                for (RuleEffect effect : rule.getEffects()) {
                    if ("REPLY".equals(effect.type()) && isBlank(effect.audio()) && isBlank(effect.boxVideo())) {
                        warnings.add("rule '" + rule.getRuleKey() + "' in scene '" + rule.getScene().getSceneKey()
                                + "' replies with no sound or Box video, so on a Box without a screen the visitor may"
                                + " get no reply");
                    }
                }
            }
        }
        return warnings;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // Follows GO_TO and GO_TO_RANDOM from the start scene; every scene not reached that way, in editor order. A scene
    // only reached from another unreachable scene is unreachable too. Conditions are ignored: a rule that leads
    // somewhere counts even if it may never run. With no start scene (a publish gap of its own) nothing is warned.
    private static List<Scene> unreachableScenes(List<Scene> scenes, List<Rule> rules) {
        Scene start = null;
        Map<String, Scene> byKey = new HashMap<>();
        for (Scene scene : scenes) {
            byKey.put(scene.getSceneKey(), scene);
            if (scene.isStart()) {
                start = scene;
            }
        }
        if (start == null) {
            return List.of();
        }
        Map<Long, List<String>> targetsByScene = new HashMap<>();
        for (Rule rule : rules) {
            List<String> targets = targetsByScene.computeIfAbsent(rule.getScene().getId(), id -> new ArrayList<>());
            if (rule.getDestinationType() == RuleDestination.GO_TO && rule.getTargetSceneKey() != null) {
                targets.add(rule.getTargetSceneKey());
            } else if (rule.getDestinationType() == RuleDestination.GO_TO_RANDOM && rule.getTargetSceneKeys() != null) {
                targets.addAll(rule.getTargetSceneKeys());
            }
        }
        Set<Long> reached = new HashSet<>();
        Deque<Scene> toVisit = new ArrayDeque<>();
        reached.add(start.getId());
        toVisit.add(start);
        while (!toVisit.isEmpty()) {
            Scene current = toVisit.poll();
            for (String key : targetsByScene.getOrDefault(current.getId(), List.of())) {
                Scene target = byKey.get(key);
                if (target != null && reached.add(target.getId())) {
                    toVisit.add(target);
                }
            }
        }
        List<Scene> unreachable = new ArrayList<>();
        for (Scene scene : scenes) {
            if (!reached.contains(scene.getId())) {
                unreachable.add(scene);
            }
        }
        return unreachable;
    }

    // The scenes with a rule waiting for an action role card of one of these types.
    private static Set<Long> scenesWaitingFor(List<Rule> rules, Set<String> actionRoles) {
        Set<Long> sceneIds = new HashSet<>();
        for (Rule rule : rules) {
            CardRef card = rule.getCard();
            if (card != null && card.getKind() == CardKind.ACTION_ROLE && actionRoles.contains(card.getType())) {
                sceneIds.add(rule.getScene().getId());
            }
        }
        return sceneIds;
    }
}
