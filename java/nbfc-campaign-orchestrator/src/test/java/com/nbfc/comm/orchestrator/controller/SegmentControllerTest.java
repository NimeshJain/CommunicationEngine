package com.nbfc.comm.orchestrator.controller;

import com.nbfc.comm.orchestrator.service.SegmentQueryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Web-layer slice tests for {@link SegmentController}.
 * Uses MockMvc to validate HTTP contract and response structure.
 */
@WebMvcTest(SegmentController.class)
class SegmentControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockBean
    SegmentQueryService segmentQueryService;

    @Test
    @WithMockUser
    @DisplayName("GET /v1/segments/estimate returns estimated count and adapter name")
    void estimate_noFilters_returnsCount() throws Exception {
        when(segmentQueryService.estimateSegmentSize(any())).thenReturn(500);
        when(segmentQueryService.getActiveAdapterName()).thenReturn("mock");

        mockMvc.perform(get("/v1/segments/estimate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimated_count").value(500))
                .andExpect(jsonPath("$.active_adapter").value("mock"))
                .andExpect(jsonPath("$.pre_check_passed").value(true))
                .andExpect(jsonPath("$.warning").doesNotExist());
    }

    @Test
    @WithMockUser
    @DisplayName("GET /v1/segments/estimate with filters passes all params to service")
    void estimate_withFilters_passesThroughFilters() throws Exception {
        when(segmentQueryService.estimateSegmentSize(any())).thenReturn(120);
        when(segmentQueryService.getActiveAdapterName()).thenReturn("postgresql");

        mockMvc.perform(get("/v1/segments/estimate")
                        .param("productType", "HOME_LOAN")
                        .param("loanStatus", "ACTIVE")
                        .param("dpdBucket", "1-30")
                        .param("geography", "SOUTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimated_count").value(120))
                .andExpect(jsonPath("$.filters_applied.product_type").value("HOME_LOAN"))
                .andExpect(jsonPath("$.filters_applied.loan_status").value("ACTIVE"))
                .andExpect(jsonPath("$.filters_applied.dpd_bucket").value("1-30"))
                .andExpect(jsonPath("$.filters_applied.geography").value("SOUTH"));

        verify(segmentQueryService).estimateSegmentSize(Mockito.argThat(m ->
                "HOME_LOAN".equals(m.get("product_type")) &&
                "ACTIVE".equals(m.get("loan_status"))));
    }

    @Test
    @WithMockUser
    @DisplayName("GET /v1/segments/estimate returns pre_check_passed=false and warning when count is zero")
    void estimate_zeroCount_returnsWarning() throws Exception {
        when(segmentQueryService.estimateSegmentSize(any())).thenReturn(0);
        when(segmentQueryService.getActiveAdapterName()).thenReturn("mock");

        mockMvc.perform(get("/v1/segments/estimate")
                        .param("productType", "UNKNOWN_TYPE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimated_count").value(0))
                .andExpect(jsonPath("$.pre_check_passed").value(false))
                .andExpect(jsonPath("$.warning").isNotEmpty());
    }
}
