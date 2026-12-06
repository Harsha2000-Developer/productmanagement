package com.ecommerce.productmanagement.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.productmanagement.domain.NotFoundException;
import com.ecommerce.productmanagement.domain.PreconditionFailedException;
import com.ecommerce.productmanagement.domain.ProductDetails;
import com.ecommerce.productmanagement.domain.ProductEntity;
import com.ecommerce.productmanagement.domain.ProductService;
import com.ecommerce.productmanagement.security.ProblemSecurityHandler;
import com.ecommerce.productmanagement.security.SecurityConfig;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * HTTP contract of the product API: security rules, validation, ETags and error format. The
 * validation cases carry over the tests written for the original H2 version of this service.
 */
@WebMvcTest(ProductController.class)
@Import({SecurityConfig.class, ProblemSecurityHandler.class})
class ProductControllerTest {

    private static final String PATH = "/api/v1/products";
    private static final String LAMP = """
            {"name":"Desk Lamp","price":24.99,"active":true}""";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ProductService products;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    // ---- security ----

    @Test
    void rejectsRequestsWithoutToken() throws Exception {
        mvc.perform(get(PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void customersCannotCreateOrUpdate() throws Exception {
        postProduct(LAMP, customer()).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(json(put(PATH + "/" + UUID.randomUUID()), LAMP).with(customer()))
                .andExpect(status().isForbidden());
        verify(products, never()).create(any());
    }

    // ---- create ----

    @Test
    void createReturns201WithLocationAndEtag() throws Exception {
        ProductEntity lamp = product("Desk Lamp", "24.99", true, 0);
        when(products.create(new ProductDetails("  Desk Lamp  ", null, new BigDecimal("24.99"), true))).thenReturn(lamp);

        postProduct("""
                {"name":"  Desk Lamp  ","price":24.99,"active":true}""", admin())
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", PATH + "/" + lamp.getId()))
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.id").value(lamp.getId().toString()))
                .andExpect(jsonPath("$.name").value("Desk Lamp"))
                .andExpect(jsonPath("$.price").value(24.99))
                .andExpect(jsonPath("$.version").value(0));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            blank name             | {"name":"   ","price":10.00,"active":true}         | name
            zero price             | {"name":"Freebie","price":0,"active":true}         | price
            negative price         | {"name":"Refund","price":-5.00,"active":true}      | price
            three decimals         | {"name":"Fraction","price":1.005,"active":true}    | price
            missing active         | {"name":"Lamp","price":1.00}                       | active
            """)
    void createRejectsInvalidFields(String label, String body, String field) throws Exception {
        postProduct(body, admin())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.instance").value(PATH))
                .andExpect(jsonPath("$.violations[0].field").value(field));
    }

    @Test
    void nameLengthBoundaryIs160() throws Exception {
        when(products.create(any())).thenReturn(product("x".repeat(160), "10.00", true, 0));
        postProduct("{\"name\":\"" + "x".repeat(160) + "\",\"price\":10.00,\"active\":true}", admin())
                .andExpect(status().isCreated());
        postProduct("{\"name\":\"" + "x".repeat(161) + "\",\"price\":10.00,\"active\":true}", admin())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("name"));
    }

    @Test
    void reportsEveryMissingFieldSortedByField() throws Exception {
        postProduct("{}", admin())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations", hasSize(3)))
                .andExpect(jsonPath("$.violations[0].field").value("active"))
                .andExpect(jsonPath("$.violations[1].field").value("name"))
                .andExpect(jsonPath("$.violations[2].field").value("price"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"name":"Stringly","price":"9.99","active":true}
            {"name":"Broken",
            {"name":"Lamp","price":1.00,"active":true,"stock":5}
            """)
    void rejectsMalformedBodies(String body) throws Exception {
        postProduct(body, admin())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_BODY"));
    }

    @Test
    void rejectsMissingBody() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_BODY"));
    }

    // ---- read ----

    @Test
    void customersListOnlyActiveProductsEvenIfTheyAskForInactive() throws Exception {
        when(products.list(eq("lamp"), eq(false), any()))
                .thenReturn(new PageImpl<>(List.of(product("Desk Lamp", "24.99", true, 0)), PageRequest.of(0, 20), 1));

        mvc.perform(get(PATH).param("q", "lamp").param("includeInactive", "true").with(customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Desk Lamp"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void adminsCanIncludeInactiveProducts() throws Exception {
        when(products.list(isNull(), eq(true), any())).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mvc.perform(get(PATH).param("includeInactive", "true").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void validatesPagingParameters() throws Exception {
        mvc.perform(get(PATH).param("size", "101").with(customer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("size"));
    }

    @Test
    void getReturnsProductWithEtag() throws Exception {
        ProductEntity lamp = product("Monitor", "199.99", true, 4);
        when(products.get(lamp.getId(), false)).thenReturn(lamp);

        mvc.perform(get(PATH + "/" + lamp.getId()).with(customer()))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"4\""))
                .andExpect(jsonPath("$.price").value(199.99));
    }

    @Test
    void getMapsMissingProductTo404AndBadIdTo400() throws Exception {
        UUID id = UUID.randomUUID();
        when(products.get(id, false)).thenThrow(new NotFoundException("PRODUCT_NOT_FOUND", "Product not found"));

        mvc.perform(get(PATH + "/" + id).with(customer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        mvc.perform(get(PATH + "/not-a-uuid").with(customer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.parameter").value("id"));
    }

    // ---- update ----

    @Test
    void updatePassesIfMatchVersionAndReturnsNewEtag() throws Exception {
        ProductEntity chair = product("Office Chair", "95.50", false, 3);
        when(products.update(eq(chair.getId()), any(), eq(2L))).thenReturn(chair);

        mvc.perform(json(put(PATH + "/" + chair.getId()), """
                        {"name":"Office Chair","price":95.50,"active":false}""")
                        .header("If-Match", "\"2\"").with(admin()))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"3\""))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void staleIfMatchIs412() throws Exception {
        UUID id = UUID.randomUUID();
        when(products.update(eq(id), any(), eq(1L)))
                .thenThrow(new PreconditionFailedException("PRODUCT_VERSION_MISMATCH", "changed"));

        mvc.perform(json(put(PATH + "/" + id), LAMP).header("If-Match", "\"1\"").with(admin()))
                .andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.code").value("PRODUCT_VERSION_MISMATCH"));
    }

    @Test
    void unexpectedErrorsHideDetails() throws Exception {
        when(products.list(any(), eq(false), any())).thenThrow(new IllegalStateException("secret sql"));

        mvc.perform(get(PATH).with(customer()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("secret"))));
    }

    // ---- helpers ----

    private ResultActions postProduct(String body, RequestPostProcessor caller) throws Exception {
        return mvc.perform(json(post(PATH), body).with(caller));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static RequestPostProcessor customer() {
        return jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static ProductEntity product(String name, String price, boolean active, long version) {
        ProductEntity product = new ProductEntity(new ProductDetails(name, null, new BigDecimal(price), active));
        ReflectionTestUtils.setField(product, "version", version);
        return product;
    }
}
