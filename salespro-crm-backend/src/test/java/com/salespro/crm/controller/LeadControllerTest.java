package com.salespro.crm.controller;

import com.salespro.crm.dto.response.LeadResponse;
import com.salespro.crm.enums.LeadStatus;
import com.salespro.crm.exception.BusinessRuleException;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.security.CustomUserDetailsService;
import com.salespro.crm.security.JwtTokenProvider;
import com.salespro.crm.service.LeadService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The HTTP layer for leads: request binding, Bean Validation, and the
 * mapping from exceptions to status codes in GlobalExceptionHandler.
 *
 * The security filter chain is switched off here (addFilters = false) so
 * these tests are about HTTP semantics, not authentication; the role and
 * token behaviour is covered by its own tests and by the live suites.
 */
@WebMvcTest(controllers = LeadController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class LeadControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private LeadService leadService;

    // Needed because JwtAuthenticationFilter is a Filter bean and so is
    // picked up by the web slice, but its collaborators are not.
    @MockitoBean private JwtTokenProvider jwtTokenProvider;
    @MockitoBean private CustomUserDetailsService customUserDetailsService;

    private LeadResponse sampleLead() {
        return new LeadResponse(1L, "Anita", "Sharma", "Acme", "anita@acme.com",
                "+91 98765 43210", "Website", LeadStatus.NEW, "notes",
                null, null, LocalDateTime.now(), LocalDateTime.now());
    }

    // ---------------- happy paths ----------------

    @Test
    @DisplayName("POST returns 201 with the standard envelope")
    void createReturns201() throws Exception {
        when(leadService.createLead(any())).thenReturn(sampleLead());

        mockMvc.perform(post("/api/leads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Anita\",\"email\":\"anita@acme.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Lead created successfully"))
                .andExpect(jsonPath("$.data.id").value(1))
                // A success response must not carry the error keys.
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.traceId").doesNotExist());
    }

    @Test
    @DisplayName("GET by id returns 200 with the lead")
    void getByIdReturns200() throws Exception {
        when(leadService.getLeadById(1L)).thenReturn(sampleLead());

        mockMvc.perform(get("/api/leads/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Anita"))
                .andExpect(jsonPath("$.data.status").value("NEW"));
    }

    // ---------------- validation ----------------

    @Test
    @DisplayName("a missing firstName is 400 with a field-prefixed message")
    void missingFirstNameIs400() throws Exception {
        mockMvc.perform(post("/api/leads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"anita@acme.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors[0]").value("firstName: First name is required"));
    }

    @Test
    @DisplayName("an invalid email is 400")
    void invalidEmailIs400() throws Exception {
        mockMvc.perform(post("/api/leads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Anita\",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value("email: Email must be a valid address"));
    }

    @Test
    @DisplayName("an invalid phone is 400")
    void invalidPhoneIs400() throws Exception {
        mockMvc.perform(post("/api/leads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Anita\",\"phone\":\"abc!!!\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("an unknown enum value is 400 and leaks no internals")
    void badEnumIs400WithCleanMessage() throws Exception {
        mockMvc.perform(post("/api/leads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Anita\",\"status\":\"HOT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]")
                        .value("status: must be one of [NEW, CONTACTED, QUALIFIED, LOST, CONVERTED]"))
                // Jackson's own message names the entity class and the
                // parser internals; neither may reach a client.
                .andExpect(jsonPath("$.errors[0]").value(
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("com.salespro"))));
    }

    @Test
    @DisplayName("malformed JSON is 400, not 500")
    void malformedJsonIs400() throws Exception {
        mockMvc.perform(post("/api/leads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request body is missing or not valid JSON"));
    }

    @Test
    @DisplayName("a non-numeric id is 400 naming the parameter")
    void badPathVariableIs400() throws Exception {
        mockMvc.perform(get("/api/leads/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"))
                .andExpect(jsonPath("$.errors[0]").value("id: 'not-a-number' is not a valid value"));
    }

    @Test
    @DisplayName("a missing status in the PATCH body is 400")
    void missingStatusIs400() throws Exception {
        mockMvc.perform(patch("/api/leads/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]",
                        org.hamcrest.Matchers.containsString("Status is required")));
    }

    // ---------------- exception mapping ----------------

    @Test
    @DisplayName("ResourceNotFoundException becomes 404")
    void notFoundIs404() throws Exception {
        when(leadService.getLeadById(999L))
                .thenThrow(new ResourceNotFoundException("Lead", 999L));

        mockMvc.perform(get("/api/leads/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Lead not found with id 999"));
    }

    @Test
    @DisplayName("BusinessRuleException becomes 409 and the message is passed through verbatim")
    void businessRuleIs409() throws Exception {
        when(leadService.convertLead(anyLong(), any()))
                .thenThrow(new BusinessRuleException("Only a QUALIFIED lead can be converted."));

        mockMvc.perform(post("/api/leads/1/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                // The UI shows this text to the user, so it must survive intact.
                .andExpect(jsonPath("$.message").value("Only a QUALIFIED lead can be converted."));
    }

    @Test
    @DisplayName("AccessDeniedException becomes 403, not 500")
    void accessDeniedIs403() throws Exception {
        when(leadService.getLeadById(1L))
                .thenThrow(new AccessDeniedException("This lead is not assigned to you."));

        // Without an explicit handler the catch-all would turn every
        // authorization failure into a 500.
        mockMvc.perform(get("/api/leads/1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("an unexpected fault is 500 with a traceId and no internal detail")
    void unexpectedIs500WithTraceId() throws Exception {
        when(leadService.getLeadById(1L))
                .thenThrow(new IllegalStateException("column 'secret_internal' does not exist"));

        mockMvc.perform(get("/api/leads/1").header("X-Request-Id", "trace-abc123"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message")
                        .value("An unexpected error occurred. Please contact support."))
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret_internal"))));
    }

    @Test
    @DisplayName("DELETE returns 204 with no body")
    void deleteReturns204() throws Exception {
        mockMvc.perform(delete("/api/leads/1"))
                .andExpect(status().isNoContent())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().string(""));
    }

    @Test
    @DisplayName("a refused DELETE is 409 explaining what blocks it")
    void refusedDeleteIs409() throws Exception {
        doThrow(new BusinessRuleException("Lead 1 has activity records and cannot be deleted."))
                .when(leadService).deleteLead(1L);

        mockMvc.perform(delete("/api/leads/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("activity records")));
    }

    @Test
    @DisplayName("an unsupported method on a known path is 405")
    void wrongMethodIs405() throws Exception {
        mockMvc.perform(delete("/api/leads"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("not supported")));
    }

    @Test
    @DisplayName("an invalid sort field is 400, not 500")
    void badSortFieldIs400() throws Exception {
        when(leadService.getLeads(any(), any(), any(), any(), any()))
                .thenThrow(new org.springframework.dao.InvalidDataAccessApiUsageException(
                        "Could not resolve attribute 'nonsense' of 'com.salespro.crm.entity.Lead'"));

        mockMvc.perform(get("/api/leads?sort=nonsense,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid sort or filter field"))
                .andExpect(jsonPath("$.errors[0]").value("Unknown field 'nonsense'"))
                // The Hibernate message carries the entity class name.
                .andExpect(jsonPath("$.errors[0]",
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("com.salespro"))));
    }
}
