package com.nbfc.comm.orchestrator.controller;

import com.nbfc.comm.orchestrator.config.DataSourceAdapterProperties;
import com.nbfc.comm.orchestrator.service.SegmentQueryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Web-layer slice tests for {@link AdminController}.
 */
@WebMvcTest(AdminController.class)
@Import(DataSourceAdapterProperties.class)
class AdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockBean
    DataSourceAdapterProperties adapterProperties;

    @MockBean
    SegmentQueryService segmentQueryService;

    @Test
    @WithMockUser
    @DisplayName("GET /v1/admin/datasource-status returns connected=true when adapter is healthy")
    void status_connectedAdapter_returnsConnectedTrue() throws Exception {
        DataSourceAdapterProperties.Source src = new DataSourceAdapterProperties.Source();
        when(adapterProperties.getAdapter()).thenReturn("mock");
        when(adapterProperties.getSource()).thenReturn(src);
        when(adapterProperties.getPageSize()).thenReturn(10000);
        when(segmentQueryService.estimateSegmentSize(any())).thenReturn(50);

        mockMvc.perform(get("/v1/admin/datasource-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.adapter_type").value("mock"))
                .andExpect(jsonPath("$.connected").value(true))
                .andExpect(jsonPath("$.estimated_total_records").value(50));
    }

    @Test
    @WithMockUser
    @DisplayName("GET /v1/admin/datasource-status returns connected=false when adapter throws")
    void status_failingAdapter_returnsConnectedFalse() throws Exception {
        DataSourceAdapterProperties.Source src = new DataSourceAdapterProperties.Source();
        when(adapterProperties.getAdapter()).thenReturn("postgresql");
        when(adapterProperties.getSource()).thenReturn(src);
        when(adapterProperties.getPageSize()).thenReturn(10000);
        when(segmentQueryService.estimateSegmentSize(any()))
                .thenThrow(new RuntimeException("Connection refused"));

        mockMvc.perform(get("/v1/admin/datasource-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connected").value(false))
                .andExpect(jsonPath("$.connection_error").isString());
    }
}
