package com.museotek.box.web.user;

import com.museotek.box.application.user.ListUsersQuery;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final ListUsersQuery listUsersQuery;

    public UserController(ListUsersQuery listUsersQuery) {
        this.listUsersQuery = listUsersQuery;
    }

    @Operation(summary = "List every user",
            description = "Platform admins only (403 otherwise). Everyone who logged in to Museotek Box, plus every "
                    + "manager and invitee of a Museotek Box project, with their organisations. platformAdmin is "
                    + "always null (no source); lastSignInAt is the last request to Museotek Box.")
    @GetMapping
    public List<UserResponse> list() {
        return listUsersQuery.execute().stream().map(UserResponse::from).toList();
    }
}
