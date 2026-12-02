package com.museotek.box.web.experience;

import com.museotek.box.domain.rule.Rule;
import com.museotek.box.domain.rule.RuleCondition;
import com.museotek.box.domain.rule.RuleEffect;

import java.util.List;

// Same "when ... if ... do ... then" shape as the write request, so a client can send back what it read.
public record RuleResponse(
        String ruleKey,
        Integer position,
        TriggerResponse trigger,
        List<RuleCondition> conditions,
        List<RuleEffect> effects,
        DestinationResponse destination
) {

    public record TriggerResponse(String type, ExperienceWriteRequest.CardRequest card, Integer seconds) {
    }

    public record DestinationResponse(String type, String targetSceneKey, List<String> targetSceneKeys) {
    }

    public static RuleResponse from(Rule rule) {
        TriggerResponse trigger = new TriggerResponse(rule.getTriggerType().name(),
                ExperienceWriteRequest.CardRequest.from(rule.getCard()), rule.getTriggerSeconds());
        DestinationResponse destination = new DestinationResponse(rule.getDestinationType().name(), rule.getTargetSceneKey(),
                rule.getTargetSceneKeys());
        return new RuleResponse(rule.getRuleKey(), rule.getPosition(), trigger, rule.getConditions(), rule.getEffects(), destination);
    }
}
