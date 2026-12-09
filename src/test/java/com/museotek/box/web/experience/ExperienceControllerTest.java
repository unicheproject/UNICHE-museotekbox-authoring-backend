package com.museotek.box.web.experience;

import com.museotek.box.application.experience.ExperienceView;
import com.museotek.box.application.experience.GetExperienceQuery;
import com.museotek.box.application.experience.SaveExperienceUseCase;
import com.museotek.box.domain.experience.StaleExperienceVersionException;
import com.museotek.box.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The HTTP side of load and save: the version as ETag, If-Match, the stale-save 409 with the current document, and
// the 400s. The query and use case are mocked.
class ExperienceControllerTest {

    private static final String EXPERIENCE = "/api/v1/projects/{projectId}/experience";
    private static final String BODY = """
            {"output": "BOX", "flow": {"schemaVersion": 1, "content": {}}, "variables": [],
             "scenes": [{"sceneKey": "1", "name": "Welcome", "position": 0, "isStart": true, "blocks": [], "rules": []}]}
            """;

    private final GetExperienceQuery getQuery = mock(GetExperienceQuery.class);
    private final SaveExperienceUseCase saveUseCase = mock(SaveExperienceUseCase.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ExperienceController(getQuery, saveUseCase))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private final UUID projectId = UUID.randomUUID();

    @Test
    void load_answersTheDocument_withItsVersionAsETag() throws Exception {
        when(getQuery.execute(projectId)).thenReturn(view(3));

        mockMvc.perform(get(EXPERIENCE, projectId))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"3\""))
                .andExpect(jsonPath("$.version").value(3));
    }

    @Test
    void save_passesTheIfMatchVersion_andAnswersTheNewETag() throws Exception {
        when(saveUseCase.execute(eq(projectId), eq(3), any())).thenReturn(view(4));

        mockMvc.perform(put(EXPERIENCE, projectId).header("If-Match", "\"3\"")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"4\""))
                .andExpect(jsonPath("$.version").value(4));
    }

    @Test
    void save_aStaleIfMatch_is409_withTheCurrentDocumentAndItsETag() throws Exception {
        when(saveUseCase.execute(eq(projectId), eq(3), any())).thenThrow(new StaleExperienceVersionException(projectId, 3, 5));
        when(getQuery.execute(projectId)).thenReturn(view(5));

        mockMvc.perform(put(EXPERIENCE, projectId).header("If-Match", "\"3\"")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(header().string("ETag", "\"5\""))
                .andExpect(jsonPath("$.version").value(5));
    }

    @Test
    void save_withoutIfMatch_is400_andSavesNothing() throws Exception {
        mockMvc.perform(put(EXPERIENCE, projectId).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_HEADER"));
        verifyNoInteractions(saveUseCase);
    }

    @Test
    void save_aMalformedIfMatch_is400_andSavesNothing() throws Exception {
        mockMvc.perform(put(EXPERIENCE, projectId).header("If-Match", "\"abc\"")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(saveUseCase);
    }

    @Test
    void save_anEmptySceneEntry_is400_insteadOfA500() throws Exception {
        mockMvc.perform(put(EXPERIENCE, projectId).header("If-Match", "\"3\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"output": "BOX", "flow": {"schemaVersion": 1, "content": {}}, "variables": [], "scenes": [null]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(saveUseCase);
    }

    @Test
    void save_aSceneNameOver255Characters_is400_insteadOfA500() throws Exception {
        mockMvc.perform(put(EXPERIENCE, projectId).header("If-Match", "\"3\"")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("Welcome", "x".repeat(256))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(saveUseCase);
    }

    private ExperienceView view(int version) {
        return new ExperienceView(projectId, version, 1, 1, 1, null, List.of(), List.of());
    }
}
