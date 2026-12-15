package com.museotek.box.web.scanobject;

import com.museotek.box.application.scanobject.CreateScanObjectUseCase;
import com.museotek.box.application.scanobject.DeleteScanObjectUseCase;
import com.museotek.box.application.scanobject.GetScanObjectQuery;
import com.museotek.box.application.scanobject.ListScanObjectsForOrgQuery;
import com.museotek.box.application.scanobject.UpdateScanObjectUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ScanObjectControllerTest {

    private final GetScanObjectQuery getQuery = mock(GetScanObjectQuery.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ScanObjectController(mock(ListScanObjectsForOrgQuery.class), getQuery,
                    mock(DeleteScanObjectUseCase.class), mock(CreateScanObjectUseCase.class), mock(UpdateScanObjectUseCase.class)))
            .build();

    @Test
    void kinds_listsEveryKind_withItsTypeRule() throws Exception {
        mockMvc.perform(get("/api/v1/organisations/{orgId}/scan-objects/kinds", UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].kind").value(contains("COLOURED_CARD", "PRINTED_IMAGE", "THREE_D_PRINTED_OBJECT", "ACTION_ROLE", "DRAFT")))
                .andExpect(jsonPath("$[*].label").value(contains("Coloured card", "Printed image", "3D printed object", "Action role", "Draft")))
                .andExpect(jsonPath("$[0].type.required").value(true))
                .andExpect(jsonPath("$[0].type.values").value(contains("RED", "GREEN", "YELLOW", "WHITE")))
                .andExpect(jsonPath("$[1].type.required").value(true))
                .andExpect(jsonPath("$[1].type.values").doesNotExist())
                .andExpect(jsonPath("$[3].type.values").value(contains("EXIT", "RIGHT", "WRONG", "A", "B", "C", "D")))
                .andExpect(jsonPath("$[4].type.required").value(false));

        verifyNoInteractions(getQuery);
    }
}
