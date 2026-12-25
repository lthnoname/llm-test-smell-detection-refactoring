package com.victor.portfolio.restapi.product;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProductPaginationIT {

    @Autowired
    private MockMvc mockMvc;

    private static org.springframework.test.web.servlet.ResultMatcher checked(
            String message, org.springframework.test.web.servlet.ResultMatcher matcher) {
        return result -> org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> matcher.match(result), message);
    }

    @Test
    void listProducts_shouldReturnPagedResponse() throws Exception {
        mockMvc.perform(get("/api/products")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "price,desc")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(checked("Product listing should succeed", status().isOk()))
                .andExpect(checked("Response should be JSON", content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)))
                .andExpect(checked("Response code should be 0", jsonPath("$.code").value(0)))
                .andExpect(checked("Page should be 0", jsonPath("$.data.page").value(0)))
                .andExpect(checked("Page size should be 2", jsonPath("$.data.size").value(2)))
                .andExpect(checked("Items should be an array", jsonPath("$.data.items").isArray()));
    }
}