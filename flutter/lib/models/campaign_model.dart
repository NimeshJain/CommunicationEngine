class SegmentFilters {
  final String? productType;
  final String? loanStatus;
  final String? dpdBucket;
  final String? geography;
  final String? branch;
  final String? riskGrade;
  final Map<String, dynamic>? loanAmount;
  final String? customerType;

  SegmentFilters({
    this.productType,
    this.loanStatus,
    this.dpdBucket,
    this.geography,
    this.branch,
    this.riskGrade,
    this.loanAmount,
    this.customerType,
  });

  factory SegmentFilters.fromJson(Map<String, dynamic> json) {
    return SegmentFilters(
      productType: json['product_type'] as String?,
      loanStatus: json['loan_status'] as String?,
      dpdBucket: json['dpd_bucket'] as String?,
      geography: json['geography'] as String?,
      branch: json['branch'] as String?,
      riskGrade: json['risk_grade'] as String?,
      loanAmount: json['loan_amount'] as Map<String, dynamic>?,
      customerType: json['customer_type'] as String?,
    );
  }

  Map<String, dynamic> toJson() {
    final map = <String, dynamic>{};
    if (productType != null) map['product_type'] = productType;
    if (loanStatus != null) map['loan_status'] = loanStatus;
    if (dpdBucket != null) map['dpd_bucket'] = dpdBucket;
    if (geography != null) map['geography'] = geography;
    if (branch != null) map['branch'] = branch;
    if (riskGrade != null) map['risk_grade'] = riskGrade;
    if (loanAmount != null) map['loan_amount'] = loanAmount;
    if (customerType != null) map['customer_type'] = customerType;
    return map;
  }
}

class ExecutionConfig {
  final String? sendTime;
  final String priority;
  final int throttlePerHour;
  final int retryAttempts;
  final int retryIntervalMinutes;
  final int expiryHours;

  ExecutionConfig({
    this.sendTime,
    required this.priority,
    required this.throttlePerHour,
    required this.retryAttempts,
    required this.retryIntervalMinutes,
    required this.expiryHours,
  });

  factory ExecutionConfig.fromJson(Map<String, dynamic> json) {
    return ExecutionConfig(
      sendTime: json['send_time'] as String?,
      priority: json['priority'] as String? ?? 'medium',
      throttlePerHour: (json['throttle_per_hour'] as num?)?.toInt() ?? 50000,
      retryAttempts: (json['retry_attempts'] as num?)?.toInt() ?? 2,
      retryIntervalMinutes: (json['retry_interval_minutes'] as num?)?.toInt() ?? 30,
      expiryHours: (json['expiry_hours'] as num?)?.toInt() ?? 24,
    );
  }

  Map<String, dynamic> toJson() {
    final map = <String, dynamic>{
      'priority': priority,
      'throttle_per_hour': throttlePerHour,
      'retry_attempts': retryAttempts,
      'retry_interval_minutes': retryIntervalMinutes,
      'expiry_hours': expiryHours,
    };
    if (sendTime != null) map['send_time'] = sendTime;
    return map;
  }
}

class ContentConfig {
  final String language;
  final bool personalizationEnabled;
  final String senderId;

  ContentConfig({
    required this.language,
    required this.personalizationEnabled,
    required this.senderId,
  });

  factory ContentConfig.fromJson(Map<String, dynamic> json) {
    return ContentConfig(
      language: json['language'] as String? ?? 'en',
      personalizationEnabled: json['personalization_enabled'] as bool? ?? true,
      senderId: json['sender_id'] as String? ?? 'NBFCIN',
    );
  }

  Map<String, dynamic> toJson() {
    return {
      'language': language,
      'personalization_enabled': personalizationEnabled,
      'sender_id': senderId,
    };
  }
}

class CampaignMeta {
  final String? campaignId;
  final String campaignName;
  final bool dryRun;
  final String initiatedBy;

  CampaignMeta({
    this.campaignId,
    required this.campaignName,
    required this.dryRun,
    required this.initiatedBy,
  });

  factory CampaignMeta.fromJson(Map<String, dynamic> json) {
    return CampaignMeta(
      campaignId: json['campaign_id'] as String?,
      campaignName: json['campaign_name'] as String? ?? '',
      dryRun: json['dry_run'] as bool? ?? false,
      initiatedBy: json['initiated_by'] as String? ?? 'mobile_app',
    );
  }

  Map<String, dynamic> toJson() {
    final map = <String, dynamic>{
      'campaign_name': campaignName,
      'dry_run': dryRun,
      'initiated_by': initiatedBy,
    };
    if (campaignId != null) map['campaign_id'] = campaignId;
    return map;
  }
}

class CampaignRequest {
  final String touchpoint;
  final List<String> channels;
  final SegmentFilters segmentFilters;
  final ExecutionConfig execution;
  final ContentConfig content;
  final CampaignMeta meta;

  CampaignRequest({
    required this.touchpoint,
    required this.channels,
    required this.segmentFilters,
    required this.execution,
    required this.content,
    required this.meta,
  });

  factory CampaignRequest.fromJson(Map<String, dynamic> json) {
    return CampaignRequest(
      touchpoint: json['touchpoint'] as String,
      channels: List<String>.from(json['channels'] as List),
      segmentFilters: SegmentFilters.fromJson(
          json['segment_filters'] as Map<String, dynamic>),
      execution: ExecutionConfig.fromJson(
          json['execution'] as Map<String, dynamic>),
      content: ContentConfig.fromJson(json['content'] as Map<String, dynamic>),
      meta: CampaignMeta.fromJson(json['meta'] as Map<String, dynamic>),
    );
  }

  Map<String, dynamic> toJson() {
    return {
      'touchpoint': touchpoint,
      'channels': channels,
      'segment_filters': segmentFilters.toJson(),
      'execution': execution.toJson(),
      'content': content.toJson(),
      'meta': meta.toJson(),
    };
  }
}

class CampaignResponse {
  final String campaignId;
  final String status;
  final String message;
  final int? estimatedReach;
  final String? createdAt;

  CampaignResponse({
    required this.campaignId,
    required this.status,
    required this.message,
    this.estimatedReach,
    this.createdAt,
  });

  factory CampaignResponse.fromJson(Map<String, dynamic> json) {
    return CampaignResponse(
      campaignId: json['campaign_id'] as String? ?? '',
      status: json['status'] as String? ?? '',
      message: json['message'] as String? ?? '',
      estimatedReach: (json['estimated_reach'] as num?)?.toInt(),
      createdAt: json['created_at'] as String?,
    );
  }

  Map<String, dynamic> toJson() {
    return {
      'campaign_id': campaignId,
      'status': status,
      'message': message,
      if (estimatedReach != null) 'estimated_reach': estimatedReach,
      if (createdAt != null) 'created_at': createdAt,
    };
  }
}

class Campaign {
  final String id;
  final String name;
  final String touchpoint;
  final String status;
  final int totalSent;
  final int totalDelivered;
  final int totalFailed;
  final String createdAt;

  Campaign({
    required this.id,
    required this.name,
    required this.touchpoint,
    required this.status,
    required this.totalSent,
    required this.totalDelivered,
    required this.totalFailed,
    required this.createdAt,
  });

  factory Campaign.fromJson(Map<String, dynamic> json) {
    return Campaign(
      id: json['id'] as String? ?? '',
      name: json['name'] as String? ?? '',
      touchpoint: json['touchpoint'] as String? ?? '',
      status: json['status'] as String? ?? 'DRAFT',
      totalSent: (json['total_sent'] as num?)?.toInt() ?? 0,
      totalDelivered: (json['total_delivered'] as num?)?.toInt() ?? 0,
      totalFailed: (json['total_failed'] as num?)?.toInt() ?? 0,
      createdAt: json['created_at'] as String? ?? '',
    );
  }

  Map<String, dynamic> toJson() {
    return {
      'id': id,
      'name': name,
      'touchpoint': touchpoint,
      'status': status,
      'total_sent': totalSent,
      'total_delivered': totalDelivered,
      'total_failed': totalFailed,
      'created_at': createdAt,
    };
  }
}
