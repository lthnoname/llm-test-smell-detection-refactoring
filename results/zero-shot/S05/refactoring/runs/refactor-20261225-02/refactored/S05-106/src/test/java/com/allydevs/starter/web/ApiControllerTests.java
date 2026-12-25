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

@SpringBootTest
@AutoConfigureMockMvc
class ApiControllerTests {

  @Autowired private MockMvc mockMvc;

  private static org.springframework.test.web.servlet.ResultMatcher described(
      String message, org.springframework.test.web.servlet.ResultMatcher matcher) {
    return result -> {
      try {
        matcher.match(result);
      } catch (AssertionError failure) {
        throw new AssertionError(message, failure);
      }
    };
  }

  @Test
  void returnsApplicationInfo() throws Exception {
    mockMvc
        .perform(get("/api/v1"))
        .andExpect(described("Expected HTTP 200", status().isOk()))
        .andExpect(described("Unexpected application name", jsonPath("$.name").value("Spring Boot Starter Kit")))
        .andExpect(described("Unexpected application version", jsonPath("$.version").value("0.1.0")))
        .andExpect(described("Unexpected application status", jsonPath("$.status").value("UP")));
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
        .andExpect(described("Expected HTTP 200", status().isOk()))
        .andExpect(described("Unexpected echoed message", jsonPath("$.message").value("Hello AllyDevs")));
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
        .andExpect(described("Expected HTTP 400", status().isBadRequest()))
        .andExpect(described("Unexpected validation title", jsonPath("$.title").value("Invalid request")))
        .andExpect(described("Unexpected validation detail", jsonPath("$.detail").value("Request validation failed")))
        .andExpect(described("Unexpected message validation error", jsonPath("$.errors.message").value("message must not be blank")));
  }
}
