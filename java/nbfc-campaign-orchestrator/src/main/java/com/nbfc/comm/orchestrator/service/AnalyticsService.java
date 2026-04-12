package com.nbfc.comm.orchestrator.service;

import com.nbfc.comm.orchestrator.domain.Campaign;
import com.nbfc.comm.orchestrator.domain.dto.AnalyticsDTOs.CampaignAnalytics;
import com.nbfc.comm.orchestrator.domain.dto.AnalyticsDTOs.ChannelAnalyticsSummary;
import com.nbfc.comm.orchestrator.domain.dto.AnalyticsDTOs.TrendPoint;
import com.nbfc.comm.orchestrator.repository.CampaignRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final JdbcTemplate jdbcTemplate;
    private final CampaignRepository campaignRepository;

    @Transactional(readOnly = true)
    public List<ChannelAnalyticsSummary> getOverallSummary() {
        String sql = """
            SELECT
                channel,
                COUNT(*) AS total_sent,
                SUM(CASE WHEN status = 'DELIVERED' THEN 1 ELSE 0 END) AS delivered,
                SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END) AS failed,
                SUM(CASE WHEN status IN ('SKIPPED', 'DND_BLOCKED', 'OPT_OUT') THEN 1 ELSE 0 END) AS skipped,
                ROUND(SUM(CASE WHEN status = 'DELIVERED' THEN 1 ELSE 0 END)::NUMERIC / NULLIF(COUNT(*), 0) * 100, 2) AS delivery_rate_pct,
                ROUND(AVG(EXTRACT(EPOCH FROM (delivered_at - sent_at)) * 1000)::NUMERIC, 0) AS avg_delivery_ms
            FROM notification_logs
            WHERE dry_run = false
            GROUP BY channel
        """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> ChannelAnalyticsSummary.builder()
                .channel(rs.getString("channel"))
                .totalSent(rs.getLong("total_sent"))
                .delivered(rs.getLong("delivered"))
                .failed(rs.getLong("failed"))
                .skipped(rs.getLong("skipped"))
                .deliveryRatePct(rs.getBigDecimal("delivery_rate_pct"))
                .avgDeliveryMs(rs.getBigDecimal("avg_delivery_ms"))
                .build());
    }

    @Transactional(readOnly = true)
    public CampaignAnalytics getCampaignAnalytics(String campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));

        String sql = """
            SELECT
                channel,
                COUNT(*) AS total_sent,
                SUM(CASE WHEN status = 'DELIVERED' THEN 1 ELSE 0 END) AS delivered,
                SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END) AS failed,
                SUM(CASE WHEN status IN ('SKIPPED', 'DND_BLOCKED', 'OPT_OUT') THEN 1 ELSE 0 END) AS skipped,
                ROUND(SUM(CASE WHEN status = 'DELIVERED' THEN 1 ELSE 0 END)::NUMERIC / NULLIF(COUNT(*), 0) * 100, 2) AS delivery_rate_pct,
                ROUND(AVG(EXTRACT(EPOCH FROM (delivered_at - sent_at)) * 1000)::NUMERIC, 0) AS avg_delivery_ms
            FROM notification_logs
            WHERE campaign_id = ?
            GROUP BY channel
        """;

        List<ChannelAnalyticsSummary> breakdown = jdbcTemplate.query(sql, (rs, rowNum) -> ChannelAnalyticsSummary.builder()
                .channel(rs.getString("channel"))
                .totalSent(rs.getLong("total_sent"))
                .delivered(rs.getLong("delivered"))
                .failed(rs.getLong("failed"))
                .skipped(rs.getLong("skipped"))
                .deliveryRatePct(rs.getBigDecimal("delivery_rate_pct"))
                .avgDeliveryMs(rs.getBigDecimal("avg_delivery_ms"))
                .build(), campaignId);

        return CampaignAnalytics.builder()
                .campaignId(campaign.getId())
                .name(campaign.getName())
                .status(campaign.getStatus())
                .estimatedReach(campaign.getEstimatedReach())
                .channelBreakdown(breakdown)
                .build();
    }

    @Transactional(readOnly = true)
    public List<TrendPoint> getDeliveryTrends(int days) {
        String sql = """
            SELECT
                TO_CHAR(DATE_TRUNC('day', sent_at), 'YYYY-MM-DD') AS date_str,
                channel,
                COUNT(*) AS sent,
                SUM(CASE WHEN status = 'DELIVERED' THEN 1 ELSE 0 END) AS delivered,
                SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END) AS failed
            FROM notification_logs
            WHERE dry_run = false
              AND sent_at >= NOW() - INTERVAL '? days'
            GROUP BY DATE_TRUNC('day', sent_at), channel
            ORDER BY DATE_TRUNC('day', sent_at) ASC, channel
        """.replace("?", String.valueOf(days)); // Avoid prepared statement binding diff issues for intervals

        return jdbcTemplate.query(sql, (rs, rowNum) -> TrendPoint.builder()
                .dateStr(rs.getString("date_str"))
                .channel(rs.getString("channel"))
                .sent(rs.getLong("sent"))
                .delivered(rs.getLong("delivered"))
                .failed(rs.getLong("failed"))
                .build());
    }
}
