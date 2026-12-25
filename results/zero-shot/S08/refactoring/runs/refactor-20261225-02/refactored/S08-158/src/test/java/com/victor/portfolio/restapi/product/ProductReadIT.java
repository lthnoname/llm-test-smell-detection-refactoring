package com.victor.portfolio.restapi.product;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProductReadIT {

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
    void listCategories_withoutToken_isPublic_andReturnsSeededData() throws Exception {
        mockMvc.perform(get("/api/categories")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(described("Category listing status", status().isOk()))
                .andExpect(described("Response code", jsonPath("$.code").value(0)))
                .andExpect(described("Response message", jsonPath("$.message").value("OK")))
                .andExpect(described("Category array", jsonPath("$.data").isArray()))
                .andExpect(described("Minimum category count", jsonPath("$.data.length()", greaterThanOrEqualTo(3))))
                .andExpect(described("First category code", jsonPath("$.data[0].code").isNotEmpty()))
                .andExpect(described("First category name", jsonPath("$.data[0].name").isNotEmpty()));
    }

    @Test
    void listProducts_withPaging_returnsPagedResponseMetadata() throws Exception {
        // data.sql has 4 products; requesting size=2 should yield 2 pages total
        mockMvc.perform(get("/api/products")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "price,desc")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(described("Product listing status", status().isOk()))
                .andExpect(described("Response code", jsonPath("$.code").value(0)))
                .andExpect(described("Response message", jsonPath("$.message").value("OK")))
                .andExpect(described("Product items", jsonPath("$.data.items").isArray()))
                .andExpect(described("Page item count", jsonPath("$.data.items.length()", is(2))))
                .andExpect(described("Page number", jsonPath("$.data.page").value(0)))
                .andExpect(described("Page size", jsonPath("$.data.size").value(2)))
                .andExpect(described("Total products", jsonPath("$.data.totalItems").value(4)))
                .andExpect(described("Total pages", jsonPath("$.data.totalPages").value(2)))
                .andExpect(described("Next page availability", jsonPath("$.data.hasNext").value(true)))
                .andExpect(described("Previous page availability", jsonPath("$.data.hasPrevious").value(false)))
                .andExpect(described("Sort order", jsonPath("$.data.sort", containsString("price: DESC"))));
    }
}