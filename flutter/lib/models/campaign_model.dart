// ============================================================
// campaign_model.dart — NBFC Campaign Engine data models
// ============================================================

class SegmentFilters {
  final String? productType;
  final String? loanStatus;
  final String? dpdBucket;
  final String? geography;
  final String? branch;
  final String? riskGrade;
  final String? loanAmountMin;
  final String? loanAmountMax;
  final String? customerType;

  SegmentFilters({
    this.productType,
    this.loanStatus,
    this.dpdBucket,
    this.geography,
    this.branch,
    this.riskGrade,
    this.loanAmountMin,
    this.loanAmountMax,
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
      // The API accepts a range string "min-max"; split for UI convenience
      loanAmountMin: _parseLoanAmountPart(json['loan_amount'] as String?, 0),
      loanAmountMax: _parseLoanAmountPart(json['loan_amount'] as String?, 1),
      customerType: json['customer_type'] as String?,
    );
  }

  static String? _parseLoanAmountPart(String? range, int part) {
    if (range == null) return null;
    final parts = range.split('-');
    if (parts.length != 2) return null;
    return parts[part].trim();
  }

  Map<String, dynamic> toJson() {
    final map = <String, dynamic>{};
    if (productType != null) map['product_type'] = productType;
    if (loanStatus != null) map['loan_status'] = loanStatus;
    if (dpdBucket != null) map['dpd_bucket'] = dpdBucket;
    if (geography != null) map['geography'] = geography;
    if (branch != null) map['branch'] = branch;
    if (riskGrade != null) map['risk_grade'] = riskGrade;
    // Combine min/max into range string expected by the API
    final min = loanAmountMin?.trim();
    final max = loanAmountMax?.trim();
    if (min != null && min.isNotEmpty && max != null && max.isNotEmpty) {
      map['loan_amount'] = '$min-$max';
    }
    if (customerType != null) map['customer_type'] = customerType;
    return map;
  }

  /// Returns a human-readable summary of applied filters.
  String get summary {
    final parts = <String>[];
    if (productType != null) parts.add('Product: $productType');
    if (loanStatus != null) parts.add('Status: $loanStatus');
    if (dpdBucket != null) parts.add('DPD: $dpdBucket');
    if (geography != null) parts.add('Geo: $geography');
    if (branch != null) parts.add('Branch: $branch');
    if (riskGrade != null) parts.add('Grade: $riskGrade');
    if (loanAmountMin != null && loanAmountMax != null) {
      parts.add('Amount: ₹$loanAmountMin–₹$loanAmountMax');
    }
    if (customerType != null) parts.add('Type: $customerType');
    return parts.isEmpty ? 'All customers' : parts.join(' · ');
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
      priority: json['priority'] as String? ?? 'MEDIUM',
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
  final int estimatedReach;
  final String createdAt;

  Campaign({
    required this.id,
    required this.name,
    required this.touchpoint,
    required this.status,
    required this.totalSent,
    required this.totalDelivered,
    required this.totalFailed,
    required this.estimatedReach,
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
      estimatedReach: (json['estimated_reach'] as num?)?.toInt() ?? 0,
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
      'estimated_reach': estimatedReach,
      'created_at': createdAt,
    };
  }
}

/// Data-source adapter health model returned by GET /v1/admin/datasource-status
class DataSourceStatus {
  final String adapterType;
  final bool connected;
  final int estimatedTotalRecords;
  final String? lastChecked;
  final String? connectionError;
  final Map<String, dynamic>? config;

  DataSourceStatus({
    required this.adapterType,
    required this.connected,
    required this.estimatedTotalRecords,
    this.lastChecked,
    this.connectionError,
    this.config,
  });

  factory DataSourceStatus.fromJson(Map<String, dynamic> json) {
    return DataSourceStatus(
      adapterType: json['adapter_type'] as String? ?? 'unknown',
      connected: json['connected'] as bool? ?? false,
      estimatedTotalRecords:
          (json['estimated_total_records'] as num?)?.toInt() ?? 0,
      lastChecked: json['last_checked'] as String?,
      connectionError: json['connection_error'] as String?,
      config: json['config'] as Map<String, dynamic>?,
    );
  }
}

/// Result of GET /v1/segments/estimate
class SegmentEstimate {
  final int estimatedCount;
  final String activeAdapter;
  final Map<String, String> filtersApplied;
  final bool preCheckPassed;
  final String? warning;
  final String timestamp;

  SegmentEstimate({
    required this.estimatedCount,
    required this.activeAdapter,
    required this.filtersApplied,
    required this.preCheckPassed,
    this.warning,
    required this.timestamp,
  });

  factory SegmentEstimate.fromJson(Map<String, dynamic> json) {
    final rawFilters = json['filters_applied'] as Map<String, dynamic>? ?? {};
    return SegmentEstimate(
      estimatedCount: (json['estimated_count'] as num?)?.toInt() ?? 0,
      activeAdapter: json['active_adapter'] as String? ?? 'unknown',
      filtersApplied: rawFilters.map((k, v) => MapEntry(k, v.toString())),
      preCheckPassed: json['pre_check_passed'] as bool? ?? false,
      warning: json['warning'] as String?,
      timestamp: json['timestamp'] as String? ?? '',
    );
  }
}
