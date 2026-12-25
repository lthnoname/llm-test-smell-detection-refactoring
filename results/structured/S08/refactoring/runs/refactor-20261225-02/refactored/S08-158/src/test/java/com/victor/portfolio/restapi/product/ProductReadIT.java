package com.victor.portfolio.restapi.product;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProductReadIT {

    @Autowired
    private MockMvc mockMvc;

    private static org.springframework.test.web.servlet.ResultMatcher checked(
            String message, org.springframework.test.web.servlet.ResultMatcher matcher) {
        return result -> org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> matcher.match(result), message);
    }

    @Test
    void listCategories_withoutToken_isPublic_andReturnsSeededData() throws Exception {
        mockMvc.perform(get("/api/categories")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(checked("Category listing should succeed", status().isOk()))
                .andExpect(checked("Response code should be 0", jsonPath("$.code").value(0)))
                .andExpect(checked("Response message should be OK", jsonPath("$.message").value("OK")))
                .andExpect(checked("Categories should be an array", jsonPath("$.data").isArray()))
                .andExpect(checked("At least three categories should be seeded", jsonPath("$.data.length()", greaterThanOrEqualTo(3))))
                .andExpect(checked("First category should have a code", jsonPath("$.data[0].code").isNotEmpty()))
                .andExpect(checked("First category should have a name", jsonPath("$.data[0].name").isNotEmpty()));
    }

    @Test
    void listProducts_withPaging_returnsPagedResponseMetadata() throws Exception {
        // data.sql has 4 products; requesting size=2 should yield 2 pages total
        mockMvc.perform(get("/api/products")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "price,desc")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(checked("Product listing should succeed", status().isOk()))
                .andExpect(checked("Response code should be 0", jsonPath("$.code").value(0)))
                .andExpect(checked("Response message should be OK", jsonPath("$.message").value("OK")))
                .andExpect(checked("Items should be an array", jsonPath("$.data.items").isArray()))
                .andExpect(checked("Page should contain two items", jsonPath("$.data.items.length()", is(2))))
                .andExpect(checked("Page should be 0", jsonPath("$.data.page").value(0)))
                .andExpect(checked("Page size should be 2", jsonPath("$.data.size").value(2)))
                .andExpect(checked("Total items should be 4", jsonPath("$.data.totalItems").value(4)))
                .andExpect(checked("Total pages should be 2", jsonPath("$.data.totalPages").value(2)))
                .andExpect(checked("A next page should exist", jsonPath("$.data.hasNext").value(true)))
                .andExpect(checked("No previous page should exist", jsonPath("$.data.hasPrevious").value(false)))
                .andExpect(checked("Sort should be descending by price", jsonPath("$.data.sort", containsString("price: DESC"))));
    }
}