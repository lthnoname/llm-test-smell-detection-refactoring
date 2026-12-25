package com.victor.portfolio.restapi.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProductSecurityIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void createProduct_withoutToken_isForbidden() throws Exception {

        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void createProduct_withAdminToken_reachesController_andReturnsValidationError() throws Exception {

        String token = loginAndGetToken("admin", "admin123");

        mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(checked("Invalid product should return bad request", status().isBadRequest()))
                .andExpect(checked("Validation response code should be 1", jsonPath("$.code").value(1)))
                .andExpect(checked("Response should report validation failure", jsonPath("$.message").value("Validation failed")))
                .andExpect(checked("Validation details should be a map", jsonPath("$.data").isMap()));
    }

    private static org.springframework.test.web.servlet.ResultMatcher checked(
            String message, org.springframework.test.web.servlet.ResultMatcher matcher) {
        return result -> org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> matcher.match(result), message);
    }

    private String loginAndGetToken(String username, String password) throws Exception {

        String body = """
                {
                  "username": "%s",
                  "password": "%s"
                }
                """.formatted(username, password);

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("data").get("accessToken").asText();
    }
}