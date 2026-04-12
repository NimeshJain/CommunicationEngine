package com.nbfc.comm.orchestrator.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

public class AnalyticsDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChannelAnalyticsSummary {
        private String channel;
        private Long totalSent;
        private Long delivered;
        private Long failed;
        private Long skipped;
        private BigDecimal deliveryRatePct;
        private BigDecimal avgDeliveryMs;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CampaignAnalytics {
        private String campaignId;
        private String name;
        private String status;
        private Integer estimatedReach;
        private List<ChannelAnalyticsSummary> channelBreakdown;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendPoint {
        private String dateStr;
        private String channel;
        private Long sent;
        private Long delivered;
        private Long failed;
    }
}
