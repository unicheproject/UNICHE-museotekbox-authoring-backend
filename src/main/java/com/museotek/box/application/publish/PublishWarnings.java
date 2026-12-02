package com.museotek.box.application.publish;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.rule.Rule;
import com.museotek.box.domain.scanobject.ActionRole;
import com.museotek.box.domain.scanobject.CardRef;
import com.museotek.box.domain.scene.Scene;
import com.museotek.box.infrastructure.repository.RuleRepository;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import com.museotek.box.infrastructure.repository.SceneRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Things worth fixing that don't stop a publish, unlike gaps ({@code ExperienceGaps}). They depend on the
 * organisation's cards, so they can appear or go away without a new publish.
 * <ul>
 *   <li>the organisation has no tagged EXIT card, so a visitor can't leave a visit before it ends;</li>
 *   <li>the experience starts with, or waits for, a kind of card no tagged card matches yet, so nothing on a Box
 *       can trigger it.</li>
 * </ul>
 */
@Component
public class PublishWarnings {

    private static final CardRef EXIT = new CardRef(CardKind.ACTION_ROLE, ActionRole.EXIT.name());

    private final ScanObjectRepository scanObjectRepository;
    private final SceneRepository sceneRepository;
    private final RuleRepository ruleRepository;

    public PublishWarnings(ScanObjectRepository scanObjectRepository, SceneRepository sceneRepository,
                           RuleRepository ruleRepository) {
        this.scanObjectRepository = scanObjectRepository;
        this.sceneRepository = sceneRepository;
        this.ruleRepository = ruleRepository;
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
        scenes.stream().map(Scene::getStartCard).forEach(used::add);
        List<Long> sceneIds = scenes.stream().map(Scene::getId).toList();
        ruleRepository.findBySceneIdInOrderByPositionAsc(sceneIds).stream().map(Rule::getCard).forEach(used::add);
        used.remove(null);
        used.remove(EXIT);
        for (CardRef card : used) {
            if (!tagged.contains(card)) {
                warnings.add("no card with an RFID tag is " + card + ", so nothing on a Box can trigger it yet");
            }
        }
        return warnings;
    }
}
