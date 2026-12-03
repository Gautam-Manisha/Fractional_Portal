package com.realestate.portal.user.controller;

import com.realestate.portal.common.ApiResponse;
import com.realestate.portal.security.CurrentUserService;
import com.realestate.portal.user.dto.UserResponse;
import com.realestate.portal.user.entity.User;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes authenticated user profile endpoints.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final CurrentUserService currentUserService;

    public UserController(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> getCurrentUser() {
        User currentUser = currentUserService.getCurrentUser();
        return ResponseEntity.ok(
                ApiResponse.ok("Current user retrieved successfully", UserResponse.fromUser(currentUser))
        );
    }
}
