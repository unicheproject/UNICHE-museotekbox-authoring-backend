package com.museotek.box.application.publish;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.museotek.box.application.experience.ExperienceView;
import com.museotek.box.domain.block.Block;
import com.museotek.box.domain.block.BlockType;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.experience.ExperienceFlow;
import com.museotek.box.domain.experience.ExperienceOutput;
import com.museotek.box.domain.experience.ExperienceVariable;
import com.museotek.box.domain.experience.VariableKind;
import com.museotek.box.domain.rule.Rule;
import com.museotek.box.domain.rule.RuleCondition;
import com.museotek.box.domain.rule.RuleDestination;
import com.museotek.box.domain.rule.RuleEffect;
import com.museotek.box.domain.rule.RuleTrigger;
import com.museotek.box.domain.scanobject.CardRef;
import com.museotek.box.domain.scene.Scene;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PublishedContentMapperTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PublishedContentMapper mapper = new PublishedContentMapper(objectMapper);

    private final UUID video = UUID.randomUUID();
    private final UUID sound = UUID.randomUUID();

    @Test
    void keepsWhatABoxPlays_scenesBlocksRulesAndVariables() {
        PublishedContent content = mapper.toContent(quiz());

        assertThat(content.contentSchemaVersion()).isEqualTo(PublishedContent.SCHEMA_VERSION);
        assertThat(content.output()).isEqualTo("DISPLAY");
        assertThat(content.variables()).containsExactly(new PublishedContent.Variable("correct", "NUMBER", "0"));

        PublishedContent.Scene start = content.scenes().get(0);
        assertThat(start.sceneKey()).isEqualTo("1");
        assertThat(start.isStart()).isTrue();
        assertThat(start.startCard()).isEqualTo(new PublishedContent.Card("COLOURED_CARD", "RED"));
        assertThat(start.blocks()).extracting(PublishedContent.Block::type).containsExactly("VIDEO");

        PublishedContent.Rule rule = start.rules().get(0);
        assertThat(rule.trigger()).isEqualTo(new PublishedContent.Trigger("SCAN", new PublishedContent.Card("ACTION_ROLE", "RIGHT"), null));
        assertThat(rule.conditions()).containsExactly(new RuleCondition("VAR_CMP", "correct", "GTE", "2"));
        assertThat(rule.destination()).isEqualTo(new PublishedContent.Destination("GO_TO", "2", null));
    }

    @Test
    void json_embedsBlockContentAsJson_andLeavesTheWizardFlowOut() throws Exception {
        JsonNode json = objectMapper.readTree(mapper.toJson(mapper.toContent(quiz())));

        assertThat(json.get("contentSchemaVersion").asInt()).isEqualTo(2);
        assertThat(json.at("/scenes/0/startCard/type").asText()).isEqualTo("RED");
        assertThat(json.at("/scenes/0/rules/0/trigger/card/kind").asText()).isEqualTo("ACTION_ROLE");
        assertThat(json.at("/scenes/0/blocks/0/content/mediaId").asText()).isEqualTo(video.toString());
        assertThat(json.has("flow")).isFalse();
        assertThat(json.has("nextSceneSeq")).isFalse();
    }

    @Test
    void mediaIds_listBlockFilesAndEffectSounds_onlyRealIds() {
        PublishedContent content = mapper.toContent(quiz());

        assertThat(mapper.mediaIds(content)).containsExactlyInAnyOrder(video.toString(), sound.toString());
    }

    @Test
    void boxMediaIds_keepSoundsFromTheStoredJson_leaveDisplayVideosOut() {
        String json = mapper.toJson(mapper.toContent(quiz()));

        assertThat(mapper.boxMediaIds(json)).containsExactly(sound.toString());
    }

    @Test
    void boxMediaIds_keepBoxBlocks_andAFileUsedOnBothSides() {
        UUID boxVideo = UUID.randomUUID();
        String json = "{\"scenes\":[{\"blocks\":["
                + "{\"type\":\"IMAGE\",\"content\":{\"mediaId\":\"" + video + "\"}},"
                + "{\"type\":\"AUDIO\",\"content\":{\"mediaId\":\"" + sound + "\"}},"
                + "{\"type\":\"BOX_VIDEO\",\"content\":{\"mediaId\":\"" + boxVideo + "\"}}],"
                + "\"rules\":[{\"effects\":[{\"type\":\"REPLY\",\"media\":\"" + video
                + "\",\"boxVideo\":\"" + video + "\"}]}]}]}";

        assertThat(mapper.boxMediaIds(json)).containsExactlyInAnyOrder(sound.toString(), boxVideo.toString(),
                video.toString());
    }

    // Start scene: a video, started by a red card; a SCAN rule for the RIGHT card that plays a sound. Second scene: text only.
    private ExperienceView quiz() {
        ExperienceFlow flow = new ExperienceFlow();
        flow.setOutput(ExperienceOutput.DISPLAY);
        ExperienceVariable correct = new ExperienceVariable();
        correct.setVariableKey("correct");
        correct.setKind(VariableKind.NUMBER);
        correct.setInitialValue("0");

        Scene start = scene("1", true, new CardRef(CardKind.COLOURED_CARD, "RED"));
        Block videoBlock = block("b1", BlockType.VIDEO, "{\"mediaId\":\"" + video + "\"}");
        Rule scan = new Rule();
        scan.setRuleKey("r1");
        scan.setPosition(0);
        scan.setTriggerType(RuleTrigger.SCAN);
        scan.setCard(new CardRef(CardKind.ACTION_ROLE, "RIGHT"));
        scan.setConditions(List.of(new RuleCondition("VAR_CMP", "correct", "GTE", "2")));
        scan.setEffects(List.of(
                new RuleEffect("BOX_AUDIO", null, null, null, null, null, null, null, null, sound.toString()),
                new RuleEffect("REPLY", null, null, null, "green", "Well done", null, "", null, null)));
        scan.setDestinationType(RuleDestination.GO_TO);
        scan.setTargetSceneKey("2");

        Scene second = scene("2", false, null);
        Block text = block("b2", BlockType.TEXT, "{\"text\":\"Hello\"}");

        return new ExperienceView(UUID.randomUUID(), 3, 3, 3, 2, flow, List.of(correct), List.of(
                new ExperienceView.SceneView(start, List.of(videoBlock), List.of(scan)),
                new ExperienceView.SceneView(second, List.of(text), List.of())));
    }

    private static Scene scene(String key, boolean start, CardRef startCard) {
        Scene scene = new Scene();
        scene.setSceneKey(key);
        scene.setName("Scene " + key);
        scene.setPosition(Integer.parseInt(key));
        scene.setStart(start);
        scene.setStartCard(startCard);
        return scene;
    }

    private static Block block(String key, BlockType type, String content) {
        Block block = new Block();
        block.setBlockKey(key);
        block.setType(type);
        block.setPosition(0);
        block.setContent(content);
        return block;
    }

}
