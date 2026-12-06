package com.ecommerce.productmanagement;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * End-to-end tests for the /products API: controller, validation, service and
 * exception handler, backed by an in-memory H2 database.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:productcontroller;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password="
})
@AutoConfigureMockMvc
class ProductControllerTests {

    private static final String UUID_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ProductRepository repository;

    @BeforeEach
    void clearDatabase() {
        repository.deleteAll();
    }

    // ---- POST /products ----

    @Test
    void createReturns201WithGeneratedIdAndStrippedName() throws Exception {
        postProduct("""
                {"name": "  Desk Lamp  ", "price": 24.99, "active": true}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(matchesPattern(UUID_PATTERN)))
                .andExpect(jsonPath("$.name").value("Desk Lamp"))
                .andExpect(jsonPath("$.price").value(24.99))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void createRejectsBlankName() throws Exception {
        postProduct("""
                {"name": "   ", "price": 10.00, "active": true}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.instance").value("/products"))
                .andExpect(jsonPath("$.violations[0].field").value("name"));
    }

    @Test
    void createRejectsNameLongerThan160Characters() throws Exception {
        postProduct("{\"name\": \"" + "x".repeat(161) + "\", \"price\": 10.00, \"active\": true}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("name"));
    }

    @Test
    void createAcceptsNameOfExactly160Characters() throws Exception {
        postProduct("{\"name\": \"" + "x".repeat(160) + "\", \"price\": 10.00, \"active\": true}")
                .andExpect(status().isCreated());
    }

    @Test
    void createRejectsZeroPrice() throws Exception {
        postProduct("""
                {"name": "Freebie", "price": 0, "active": true}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("price"));
    }

    @Test
    void createRejectsNegativePrice() throws Exception {
        postProduct("""
                {"name": "Refund", "price": -5.00, "active": true}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("price"));
    }

    @Test
    void createRejectsPriceWithMoreThanTwoDecimals() throws Exception {
        postProduct("""
                {"name": "Fractional", "price": 1.005, "active": true}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("price"));
    }

    @Test
    void createAcceptsMinimumPrice() throws Exception {
        postProduct("""
                {"name": "Penny sweet", "price": 0.01, "active": false}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.price").value(0.01))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void createReportsEveryMissingFieldSortedByField() throws Exception {
        postProduct("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations", hasSize(3)))
                .andExpect(jsonPath("$.violations[0].field").value("active"))
                .andExpect(jsonPath("$.violations[1].field").value("name"))
                .andExpect(jsonPath("$.violations[2].field").value("price"));
    }

    @Test
    void createRejectsPriceSentAsString() throws Exception {
        postProduct("""
                {"name": "Stringly typed", "price": "9.99", "active": true}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Request body is missing or has invalid JSON values"));
    }

    @Test
    void createRejectsMalformedJson() throws Exception {
        postProduct("{\"name\": \"Broken\", ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Request body is missing or has invalid JSON values"));
    }

    @Test
    void createRejectsMissingBody() throws Exception {
        mvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
    }

    // ---- GET /products ----

    @Test
    void listIsEmptyWhenNoProductsExist() throws Exception {
        mvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void listReturnsAllCreatedProducts() throws Exception {
        createProduct("Keyboard", "49.00", true);
        createProduct("Mouse", "19.50", false);

        mvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.name == 'Keyboard')].price").value(49.0))
                .andExpect(jsonPath("$[?(@.name == 'Mouse')].active").value(false));
    }

    // ---- GET /products/{id} ----

    @Test
    void getReturnsProductById() throws Exception {
        String id = createProduct("Monitor", "199.99", true);

        mvc.perform(get("/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("Monitor"))
                .andExpect(jsonPath("$.price").value(199.99));
    }

    @Test
    void getReturns404ForUnknownId() throws Exception {
        mvc.perform(get("/products/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Product not found"));
    }

    @Test
    void getReturns400ForMalformedId() throws Exception {
        mvc.perform(get("/products/{id}", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Request parameter has an invalid value"))
                .andExpect(jsonPath("$.parameter").value("id"));
    }

    // ---- PUT /products/{id} ----

    @Test
    void updateReplacesAllFields() throws Exception {
        String id = createProduct("Chair", "80.00", true);

        mvc.perform(put("/products/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": " Office Chair ", "price": 95.50, "active": false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("Office Chair"))
                .andExpect(jsonPath("$.price").value(95.5))
                .andExpect(jsonPath("$.active").value(false));

        mvc.perform(get("/products/{id}", id))
                .andExpect(jsonPath("$.name").value("Office Chair"))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void updateReturns404ForUnknownId() throws Exception {
        mvc.perform(put("/products/{id}", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Ghost", "price": 1.00, "active": true}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateValidatesBodyAndLeavesProductUnchanged() throws Exception {
        String id = createProduct("Table", "150.00", true);

        mvc.perform(put("/products/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "", "price": 150.00, "active": true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("name"));

        mvc.perform(get("/products/{id}", id))
                .andExpect(jsonPath("$.name").value("Table"));
    }

    // ---- helpers ----

    private ResultActions postProduct(String json) throws Exception {
        return mvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String createProduct(String name, String price, boolean active) throws Exception {
        String body = postProduct("{\"name\": \"%s\", \"price\": %s, \"active\": %s}".formatted(name, price, active))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
