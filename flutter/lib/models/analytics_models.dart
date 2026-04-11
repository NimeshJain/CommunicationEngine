class ChannelAnalyticsSummary {
  final String channel;
  final int totalSent;
  final int delivered;
  final int failed;
  final int skipped;
  final double deliveryRatePct;
  final double avgDeliveryMs;

  ChannelAnalyticsSummary({
    required this.channel,
    required this.totalSent,
    required this.delivered,
    required this.failed,
    required this.skipped,
    required this.deliveryRatePct,
    required this.avgDeliveryMs,
  });

  factory ChannelAnalyticsSummary.fromJson(Map<String, dynamic> json) {
    return ChannelAnalyticsSummary(
      channel: json['channel'] ?? '',
      totalSent: json['totalSent'] ?? 0,
      delivered: json['delivered'] ?? 0,
      failed: json['failed'] ?? 0,
      skipped: json['skipped'] ?? 0,
      deliveryRatePct: (json['deliveryRatePct'] ?? 0).toDouble(),
      avgDeliveryMs: (json['avgDeliveryMs'] ?? 0).toDouble(),
    );
  }
}

class CampaignAnalytics {
  final String campaignId;
  final String name;
  final String status;
  final int estimatedReach;
  final List<ChannelAnalyticsSummary> channelBreakdown;

  CampaignAnalytics({
    required this.campaignId,
    required this.name,
    required this.status,
    required this.estimatedReach,
    required this.channelBreakdown,
  });

  factory CampaignAnalytics.fromJson(Map<String, dynamic> json) {
    var list = json['channelBreakdown'] as List? ?? [];
    return CampaignAnalytics(
      campaignId: json['campaignId'] ?? '',
      name: json['name'] ?? '',
      status: json['status'] ?? 'UNKNOWN',
      estimatedReach: json['estimatedReach'] ?? 0,
      channelBreakdown: list.map((i) => ChannelAnalyticsSummary.fromJson(i)).toList(),
    );
  }
}

class TrendPoint {
  final String dateStr;
  final String channel;
  final int sent;
  final int delivered;
  final int failed;

  TrendPoint({
    required this.dateStr,
    required this.channel,
    required this.sent,
    required this.delivered,
    required this.failed,
  });

  factory TrendPoint.fromJson(Map<String, dynamic> json) {
    return TrendPoint(
      dateStr: json['dateStr'] ?? '',
      channel: json['channel'] ?? '',
      sent: json['sent'] ?? 0,
      delivered: json['delivered'] ?? 0,
      failed: json['failed'] ?? 0,
    );
  }
}
