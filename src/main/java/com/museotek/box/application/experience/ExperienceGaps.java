package com.museotek.box.application.experience;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.rule.Rule;
import com.museotek.box.domain.rule.RuleEffect;
import com.museotek.box.domain.rule.RuleTrigger;
import com.museotek.box.domain.scanobject.ActionRole;
import com.museotek.box.domain.scanobject.CardRef;
import com.museotek.box.domain.scene.Scene;
import com.museotek.box.infrastructure.repository.BlockRepository;
import com.museotek.box.infrastructure.repository.RuleRepository;
import com.museotek.box.infrastructure.repository.SceneRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What a saved experience still misses before a Box can run it: the choices a curator may leave
 * open while editing (a save accepts them) but which must be made before it is published: Boxes
 * only play published copies (see PublishExperienceUseCase).
 * The frontend shows its own to-fix banner; this is the backend's last check, so a Box never gets
 * an experience it can't play.
 * <ul>
 *   <li>never saved;</li>
 *   <li>the start card is an ACTION_ROLE card (EXIT, RIGHT...), which behaves the same in every experience, or a
 *       rule waits for the EXIT card, which always ends the visit;</li>
 *   <li>the start scene has no start card;</li>
 *   <li>a media block with no file chosen;</li>
 *   <li>a SCAN rule with no card chosen;</li>
 *   <li>a SCAN rule that can never run: an earlier rule in its scene waits for the same card and has no condition
 *       it lacks, so the earlier one always runs first (a Box runs only the first matching rule);</li>
 *   <li>a catch-all (SCAN_OTHER) rule that can never run, for the same reason: an earlier catch-all in its scene has
 *       no condition it lacks;</li>
 *   <li>a VIDEO_ENDED rule in a scene that plays no video;</li>
 *   <li>a BOX_AUDIO effect with no sound chosen.</li>
 * </ul>
 */
@Service
public class ExperienceGaps {

    private static final CardRef EXIT = new CardRef(CardKind.ACTION_ROLE, ActionRole.EXIT.name());

    private final SceneRepository sceneRepository;
    private final BlockRepository blockRepository;
    private final RuleRepository ruleRepository;

    public ExperienceGaps(SceneRepository sceneRepository, BlockRepository blockRepository, RuleRepository ruleRepository) {
        this.sceneRepository = sceneRepository;
        this.blockRepository = blockRepository;
        this.ruleRepository = ruleRepository;
    }

    public List<String> find(UUID projectId) {
        List<Scene> scenes = sceneRepository.findByProjectIdOrderByPositionAsc(projectId);
        if (scenes.isEmpty()) {
            return List.of("the experience has not been saved yet");
        }

        List<String> gaps = new ArrayList<>();
        for (Scene scene : scenes) {
            if (scene.isStart() && scene.getStartCard() == null) {
                gaps.add(label(scene) + " is the start scene but has no start card");
            }
            if (scene.isStart() && scene.getStartCard() != null && scene.getStartCard().getKind() == CardKind.ACTION_ROLE) {
                gaps.add(label(scene) + " starts with the " + scene.getStartCard().getType()
                        + " card, an action role that behaves the same in every experience");
            }
        }

        List<Long> sceneIds = scenes.stream().map(Scene::getId).toList();
        for (String blockKey : blockRepository.findMediaBlockKeysWithoutMedia(sceneIds)) {
            gaps.add("block '" + blockKey + "' has no file chosen");
        }

        Map<Long, Scene> sceneById = scenes.stream().collect(Collectors.toMap(Scene::getId, Function.identity()));
        Set<Long> scenesWithVideo = new HashSet<>(blockRepository.findSceneIdsWithVideo(sceneIds));
        Map<Long, List<Rule>> earlierScanRules = new HashMap<>();
        Map<Long, List<Rule>> earlierCatchAlls = new HashMap<>();
        for (Rule rule : ruleRepository.findBySceneIdInOrderByPositionAsc(sceneIds)) {
            Long sceneId = rule.getScene().getId();
            String ruleLabel = "rule '" + rule.getRuleKey() + "' in " + label(sceneById.get(sceneId));
            if (rule.getTriggerType() == RuleTrigger.SCAN && rule.getCard() == null) {
                gaps.add(ruleLabel + " waits for a card, but no card is chosen");
            }
            if (EXIT.equals(rule.getCard())) {
                gaps.add(ruleLabel + " waits for the Exit card, which always ends the visit instead");
            }
            if (rule.getTriggerType() == RuleTrigger.SCAN && rule.getCard() != null) {
                List<Rule> earlierInScene = earlierScanRules.computeIfAbsent(sceneId, id -> new ArrayList<>());
                Rule shadowing = shadowingRule(earlierInScene, rule);
                if (shadowing != null) {
                    gaps.add(ruleLabel + " never runs: rule '" + shadowing.getRuleKey()
                            + "' waits for the same card before it and runs whenever this one would");
                }
                earlierInScene.add(rule);
            }
            if (rule.getTriggerType() == RuleTrigger.SCAN_OTHER) {
                List<Rule> earlierInScene = earlierCatchAlls.computeIfAbsent(sceneId, id -> new ArrayList<>());
                Rule shadowing = shadowingCatchAll(earlierInScene, rule);
                if (shadowing != null) {
                    gaps.add(ruleLabel + " never runs: the catch-all rule '" + shadowing.getRuleKey()
                            + "' comes before it and runs whenever this one would");
                }
                earlierInScene.add(rule);
            }
            if (rule.getTriggerType() == RuleTrigger.VIDEO_ENDED && !scenesWithVideo.contains(sceneId)) {
                gaps.add(ruleLabel + " waits for a video to end, but the scene plays no video");
            }
            for (RuleEffect effect : rule.getEffects()) {
                if ("BOX_AUDIO".equals(effect.type()) && isBlank(effect.url())) {
                    gaps.add(ruleLabel + " plays a sound on the Box, but no sound is chosen");
                }
            }
        }
        return gaps;
    }

    // An earlier rule for the same card whose conditions are all among this rule's: whenever this rule's conditions
    // hold, so do the earlier one's, and the Box runs only the first matching rule.
    private static Rule shadowingRule(List<Rule> earlierInScene, Rule rule) {
        for (Rule earlier : earlierInScene) {
            if (earlier.getCard().equals(rule.getCard()) && rule.getConditions().containsAll(earlier.getConditions())) {
                return earlier;
            }
        }
        return null;
    }

    // The same for catch-alls (SCAN_OTHER): an earlier one with no condition this one lacks always runs instead.
    private static Rule shadowingCatchAll(List<Rule> earlierInScene, Rule rule) {
        for (Rule earlier : earlierInScene) {
            if (rule.getConditions().containsAll(earlier.getConditions())) {
                return earlier;
            }
        }
        return null;
    }

    private static String label(Scene scene) {
        return "scene '" + scene.getSceneKey() + "' (" + scene.getName() + ")";
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
