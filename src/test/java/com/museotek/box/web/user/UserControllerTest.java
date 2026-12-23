package com.museotek.box.web.user;

import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.application.user.ListUsersQuery;
import com.museotek.box.application.user.UserView;
import com.museotek.box.web.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserControllerTest {

    private final ListUsersQuery listUsersQuery = mock(ListUsersQuery.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new UserController(listUsersQuery))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void list_returnsEachUserWithTheirOrganisations() throws Exception {
        UUID orgId = UUID.randomUUID();
        when(listUsersQuery.execute()).thenReturn(List.of(new UserView("u-1", "Maria", "maria@museum.gr", null,
                List.of(new UserView.Membership(orgId, "Museum A", "MANAGER", "ACTIVE", null)), "ACTIVE",
                Instant.parse("2026-11-02T10:00:00Z"))));

        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value("u-1"))
                .andExpect(jsonPath("$[0].name").value("Maria"))
                .andExpect(jsonPath("$[0].email").value("maria@museum.gr"))
                .andExpect(jsonPath("$[0].organisations[0].orgId").value(orgId.toString()))
                .andExpect(jsonPath("$[0].organisations[0].orgName").value("Museum A"))
                .andExpect(jsonPath("$[0].organisations[0].role").value("MANAGER"))
                .andExpect(jsonPath("$[0].organisations[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    void list_byNonAdmin_is403() throws Exception {
        when(listUsersQuery.execute()).thenThrow(new PlatformAdminRequiredException("no"));

        mockMvc.perform(get("/api/v1/users")).andExpect(status().isForbidden());
    }
}
