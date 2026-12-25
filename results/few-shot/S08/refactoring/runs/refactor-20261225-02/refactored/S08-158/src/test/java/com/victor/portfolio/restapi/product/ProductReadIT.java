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
    void listCategories_withoutToken_isPublic_andReturnsSeededData() throws Exception {
        mockMvc.perform(get("/api/categories")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(described("Public category listing must succeed", status().isOk()))
                .andExpect(described("Category response code must indicate success", jsonPath("$.code").value(0)))
                .andExpect(described("Category response message must be OK", jsonPath("$.message").value("OK")))
                .andExpect(described("Category data must be an array", jsonPath("$.data").isArray()))
                .andExpect(described("At least three seeded categories must be returned", jsonPath("$.data.length()", greaterThanOrEqualTo(3))))
                .andExpect(described("First category must have a code", jsonPath("$.data[0].code").isNotEmpty()))
                .andExpect(described("First category must have a name", jsonPath("$.data[0].name").isNotEmpty()));
    }

    @Test
    void listProducts_withPaging_returnsPagedResponseMetadata() throws Exception {
        // data.sql has 4 products; requesting size=2 should yield 2 pages total
        mockMvc.perform(get("/api/products")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "price,desc")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(described("Paged product listing must succeed", status().isOk()))
                .andExpect(described("Product response code must indicate success", jsonPath("$.code").value(0)))
                .andExpect(described("Product response message must be OK", jsonPath("$.message").value("OK")))
                .andExpect(described("Page items must be an array", jsonPath("$.data.items").isArray()))
                .andExpect(described("Page must contain two products", jsonPath("$.data.items.length()", is(2))))
                .andExpect(described("Page index must be zero", jsonPath("$.data.page").value(0)))
                .andExpect(described("Reported page size must be two", jsonPath("$.data.size").value(2)))
                .andExpect(described("Total product count must be four", jsonPath("$.data.totalItems").value(4)))
                .andExpect(described("Total page count must be two", jsonPath("$.data.totalPages").value(2)))
                .andExpect(described("First page must have a next page", jsonPath("$.data.hasNext").value(true)))
                .andExpect(described("First page must have no previous page", jsonPath("$.data.hasPrevious").value(false)))
                .andExpect(described("Products must be sorted by descending price", jsonPath("$.data.sort", containsString("price: DESC"))));
    }
}