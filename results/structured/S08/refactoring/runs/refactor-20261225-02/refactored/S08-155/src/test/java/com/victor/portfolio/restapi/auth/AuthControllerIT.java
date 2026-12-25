package com.victor.portfolio.restapi.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerIT {

    @Autowired
    private MockMvc mockMvc;

    private static org.springframework.test.web.servlet.ResultMatcher checked(
            String message, org.springframework.test.web.servlet.ResultMatcher matcher) {
        return result -> org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> matcher.match(result), message);
    }

    @Test
    void login_withValidAdminCredentials_returnsJwtToken() throws Exception {

        String body = """
                {
                  "username": "admin",
                  "password": "admin123"
                }
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(checked("Login should succeed", status().isOk()))
                .andExpect(checked("Login response code should be 0", jsonPath("$.code").value(0)))
                .andExpect(checked("Login message should be OK", jsonPath("$.message").value("OK")))
                .andExpect(checked("Token type should be Bearer", jsonPath("$.data.tokenType").value("Bearer")))
                .andExpect(checked("Access token should be present", jsonPath("$.data.accessToken").isNotEmpty()));
    }
}