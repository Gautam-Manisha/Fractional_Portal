package com.realestate.portal.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.realestate.portal.user.dto.UserResponse;
import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import org.junit.jupiter.api.Test;

class UserEntityAndDtoTest {

    @Test
    void userResponseDoesNotExposePassword() throws Exception {
        User user = new User("Alice", "alice@example.com", "hashed-secret", Role.INVESTOR);
        user.setId(1L);

        UserResponse response = UserResponse.fromUser(user);
        assertEquals(1L, response.getId());
        assertEquals("Alice", response.getName());
        assertEquals("alice@example.com", response.getEmail());
        assertEquals(Role.INVESTOR, response.getRole());

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        String userJson = mapper.writeValueAsString(user);
        String dtoJson = mapper.writeValueAsString(response);

        assertFalse(userJson.contains("hashed-secret"));
        assertFalse(userJson.contains("password"));
        assertFalse(dtoJson.contains("password"));
        assertNotNull(dtoJson);
    }
}
