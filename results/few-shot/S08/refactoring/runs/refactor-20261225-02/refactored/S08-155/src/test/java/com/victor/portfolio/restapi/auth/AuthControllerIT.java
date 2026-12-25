package com.victor.portfolio.restapi.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerIT {

    private static ResultMatcher described(String message, ResultMatcher matcher) {
        return result -> {
            try {
                matcher.match(result);
            } catch (AssertionError error) {
                throw new AssertionError(message, error);
            }
        };
    }

    @Autowired
    private MockMvc mockMvc;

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
                .andExpect(described("Valid admin login must succeed", status().isOk()))
                .andExpect(described("Login response must indicate success", jsonPath("$.code").value(0)))
                .andExpect(described("Login response message must be OK", jsonPath("$.message").value("OK")))
                .andExpect(described("Token type must be Bearer", jsonPath("$.data.tokenType").value("Bearer")))
                .andExpect(described("Access token must be present", jsonPath("$.data.accessToken").isNotEmpty()));
    }
}