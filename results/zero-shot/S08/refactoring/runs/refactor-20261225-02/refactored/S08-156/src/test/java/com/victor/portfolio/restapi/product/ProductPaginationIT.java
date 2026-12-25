package com.victor.portfolio.restapi.product;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProductPaginationIT {

    @Autowired
    private MockMvc mockMvc;

    private static ResultMatcher described(String message, ResultMatcher matcher) {
        return result -> {
            try {
                matcher.match(result);
            } catch (AssertionError error) {
                throw new AssertionError(message, error);
            }
        };
    }

    @Test
    void listProducts_shouldReturnPagedResponse() throws Exception {
        mockMvc.perform(get("/api/products")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "price,desc")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(described("Listing status", status().isOk()))
                .andExpect(described("Response content type", content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)))
                .andExpect(described("Response code", jsonPath("$.code").value(0)))
                .andExpect(described("Page number", jsonPath("$.data.page").value(0)))
                .andExpect(described("Page size", jsonPath("$.data.size").value(2)))
                .andExpect(described("Product items", jsonPath("$.data.items").isArray()));
    }
}