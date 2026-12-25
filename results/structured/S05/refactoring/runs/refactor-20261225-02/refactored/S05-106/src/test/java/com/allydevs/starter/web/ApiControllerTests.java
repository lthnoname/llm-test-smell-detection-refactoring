package com.allydevs.starter.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

@SpringBootTest
@AutoConfigureMockMvc
class ApiControllerTests {

  @Autowired private MockMvc mockMvc;

  private static ResultMatcher withMessage(String message, ResultMatcher matcher) {
    return result -> {
      try {
        matcher.match(result);
      } catch (AssertionError error) {
        throw new AssertionError(message, error);
      }
    };
  }

  @Test
  void returnsApplicationInfo() throws Exception {
    mockMvc
        .perform(get("/api/v1"))
        .andExpect(withMessage("Application info should return HTTP 200", status().isOk()))
        .andExpect(withMessage("Application name should match", jsonPath("$.name").value("Spring Boot Starter Kit")))
        .andExpect(withMessage("Application version should match", jsonPath("$.version").value("0.1.0")))
        .andExpect(withMessage("Application status should be UP", jsonPath("$.status").value("UP")));
  }

  @Test
  void echoesValidRequest() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/echo")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {
                                  "message": "Hello AllyDevs"
                                }
                                """))
        .andExpect(withMessage("Valid echo should return HTTP 200", status().isOk()))
        .andExpect(withMessage("Echo should return the submitted message", jsonPath("$.message").value("Hello AllyDevs")));
  }

  @Test
  void rejectsInvalidRequest() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/echo")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {
                                  "message": ""
                                }
                                """))
        .andExpect(withMessage("Invalid echo should return HTTP 400", status().isBadRequest()))
        .andExpect(withMessage("Validation title should match", jsonPath("$.title").value("Invalid request")))
        .andExpect(withMessage("Validation detail should match", jsonPath("$.detail").value("Request validation failed")))
        .andExpect(withMessage("Message validation error should match", jsonPath("$.errors.message").value("message must not be blank")));
  }
}
