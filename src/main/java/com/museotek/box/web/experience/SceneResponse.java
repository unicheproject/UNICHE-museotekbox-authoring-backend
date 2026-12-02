package com.museotek.box.web.experience;

import com.museotek.box.application.experience.ExperienceView;
import com.museotek.box.domain.scene.Scene;

import java.util.List;

public record SceneResponse(
        String sceneKey,
        String name,
        Integer position,
        boolean isStart,
        ExperienceWriteRequest.CardRequest startCard,
        List<BlockResponse> blocks,
        List<RuleResponse> rules
) {

    public static SceneResponse from(ExperienceView.SceneView sceneView) {
        Scene scene = sceneView.scene();

        List<BlockResponse> blocks = sceneView.blocks().stream()
                .map(BlockResponse::from)
                .toList();
        List<RuleResponse> rules = sceneView.rules().stream()
                .map(RuleResponse::from)
                .toList();

        return new SceneResponse(scene.getSceneKey(), scene.getName(), scene.getPosition(), scene.isStart(),
                ExperienceWriteRequest.CardRequest.from(scene.getStartCard()), blocks, rules);
    }
}
