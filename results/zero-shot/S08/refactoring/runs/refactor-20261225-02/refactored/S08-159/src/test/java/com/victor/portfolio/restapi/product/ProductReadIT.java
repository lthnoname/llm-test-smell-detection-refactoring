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

    @Test
    void listCategories_withoutToken_isPublic_andReturnsSeededData() throws Exception {
        int minimumCategoryCount = 3;
        mockMvc.perform(get("/api/categories")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()", greaterThanOrEqualTo(minimumCategoryCount)))
                .andExpect(jsonPath("$.data[0].code").isNotEmpty())
                .andExpect(jsonPath("$.data[0].name").isNotEmpty());
    }

    @Test
    void listProducts_withPaging_returnsPagedResponseMetadata() throws Exception {
        int pageSize = 2;
        int totalProducts = 4;
        int totalPages = 2;
        // data.sql has 4 products; requesting size=2 should yield 2 pages total
        mockMvc.perform(get("/api/products")
                        .param("page", "0")
                        .param("size", String.valueOf(pageSize))
                        .param("sort", "price,desc")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.items.length()", is(pageSize)))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(pageSize))
                .andExpect(jsonPath("$.data.totalItems").value(totalProducts))
                .andExpect(jsonPath("$.data.totalPages").value(totalPages))
                .andExpect(jsonPath("$.data.hasNext").value(true))
                .andExpect(jsonPath("$.data.hasPrevious").value(false))
                .andExpect(jsonPath("$.data.sort", containsString("price: DESC")));
    }
}