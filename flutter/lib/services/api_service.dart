import 'dart:convert';
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import '../models/campaign_model.dart';
import '../models/data_source_status.dart'; // Ensure this model exists or use Map

class ApiException implements Exception {
  final String message;
  final int? statusCode;

  ApiException(this.message, {this.statusCode});

  @override
  String toString() => 'ApiException($statusCode): $message';
}

class ApiService extends ChangeNotifier {
  static String get baseUrl {
    if (kIsWeb) return 'http://localhost:8081';
    // Use 10.0.2.2 for Android emulators, localhost for iOS simulators
    return Platform.isAndroid
        ? 'http://10.0.2.2:8081'
        : 'http://localhost:8081';
  }

  final http.Client _client;

  ApiService({http.Client? client}) : _client = client ?? http.Client();

  Map<String, String> get _headers => {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
      };

  void _checkResponse(http.Response response) {
    if (response.statusCode < 200 || response.statusCode >= 300) {
      String errorMessage = 'Request failed';
      try {
        final body = jsonDecode(response.body) as Map<String, dynamic>;
        errorMessage = body['message'] as String? ??
            body['error'] as String? ??
            errorMessage;
      } catch (_) {
        errorMessage = 'HTTP ${response.statusCode}: ${response.reasonPhrase}';
      }
      throw ApiException(errorMessage, statusCode: response.statusCode);
    }
  }

  // ── Campaign endpoints ─────────────────────────────────────────────────

  Future<CampaignResponse> createCampaign(CampaignRequest req) async {
    try {
      final response = await _client.post(
        Uri.parse('$baseUrl/v1/campaigns'),
        headers: _headers,
        body: jsonEncode(req.toJson()),
      );
      _checkResponse(response);
      final data = jsonDecode(response.body) as Map<String, dynamic>;
      return CampaignResponse.fromJson(data);
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  Future<Campaign> getCampaign(String id) async {
    try {
      final response = await _client.get(
        Uri.parse('$baseUrl/v1/campaigns/$id'),
        headers: _headers,
      );
      _checkResponse(response);
      final data = jsonDecode(response.body) as Map<String, dynamic>;
      return Campaign.fromJson(data);
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  Future<List<Campaign>> listCampaigns() async {
    try {
      final response = await _client.get(
        Uri.parse('$baseUrl/v1/campaigns'),
        headers: _headers,
      );
      _checkResponse(response);
      final data = jsonDecode(response.body);
      if (data is List) {
        return data
            .map((item) => Campaign.fromJson(item as Map<String, dynamic>))
            .toList();
      } else if (data is Map<String, dynamic>) {
        final list = data['campaigns'] as List? ?? data['data'] as List? ?? [];
        return list
            .map((item) => Campaign.fromJson(item as Map<String, dynamic>))
            .toList();
      }
      return [];
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  Future<Map<String, dynamic>> dryRun(CampaignRequest req) async {
    try {
      final response = await _client.post(
        Uri.parse('$baseUrl/v1/test/dry-run'),
        headers: _headers,
        body: jsonEncode(req.toJson()),
      );
      _checkResponse(response);
      return jsonDecode(response.body) as Map<String, dynamic>;
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  // ── Segment estimate (pre-flight check) ────────────────────────────────

  /// Estimate the eligible customer pool for given filters without launching
  /// a campaign. Call this as a pre-flight check before [createCampaign].
  Future<SegmentEstimate> estimateSegment(SegmentFilters filters) async {
    try {
      final queryParams = <String, String>{};
      final filterMap = filters.toJson();
      filterMap.forEach((k, v) {
        if (v != null) queryParams[k] = v.toString();
      });

      final uri = Uri.parse('$baseUrl/v1/segments/estimate')
          .replace(queryParameters: queryParams.isEmpty ? null : queryParams);

      final response = await _client.get(uri, headers: _headers);
      _checkResponse(response);
      return SegmentEstimate.fromJson(
          jsonDecode(response.body) as Map<String, dynamic>);
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  // ── Admin endpoints ────────────────────────────────────────────────────

  /// Fetch current data-source adapter status, connectivity, and configuration.
  Future<DataSourceStatus> getDataSourceStatus() async {
    try {
      final response = await _client.get(
        Uri.parse('$baseUrl/v1/admin/datasource-status'),
        headers: _headers,
      );
      _checkResponse(response);
      return DataSourceStatus.fromJson(
          jsonDecode(response.body) as Map<String, dynamic>);
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  // ── Channel Configuration Admin ────────────────────────────────────────

  Future<Map<String, dynamic>> getChannelConfig(String channel) async {
    try {
      final response = await _client.get(
        Uri.parse('$baseUrl/v1/admin/config/$channel'),
        headers: _headers,
      );
      _checkResponse(response);
      return jsonDecode(response.body) as Map<String, dynamic>;
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  Future<void> saveChannelConfig(
      String channel, String provider, Map<String, dynamic> config) async {
    try {
      final response = await _client.put(
        Uri.parse('$baseUrl/v1/admin/config/$channel'),
        headers: _headers,
        body: jsonEncode({
          'provider': provider,
          'config': config,
        }),
      );
      _checkResponse(response);
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  Future<Map<String, dynamic>> testChannelConfig(
      String channel, String provider, Map<String, dynamic> config) async {
    try {
      final response = await _client.post(
        Uri.parse('$baseUrl/v1/admin/config/$channel/test'),
        headers: _headers,
        body: jsonEncode({
          'provider': provider,
          'config': config,
        }),
      );
      _checkResponse(response);
      return jsonDecode(response.body) as Map<String, dynamic>;
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  // ── Analytics ──────────────────────────────────────────────────────────

  Future<List<ChannelAnalyticsSummary>> getOverallSummary() async {
    try {
      final response = await _client.get(
        Uri.parse('$baseUrl/v1/analytics/summary'),
        headers: _headers,
      );
      _checkResponse(response);
      final jsonList = jsonDecode(response.body) as List;
      return jsonList.map((i) => ChannelAnalyticsSummary.fromJson(i)).toList();
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  Future<CampaignAnalytics> getCampaignAnalytics(String campaignId) async {
    try {
      final response = await _client.get(
        Uri.parse('$baseUrl/v1/analytics/campaigns/$campaignId'),
        headers: _headers,
      );
      _checkResponse(response);
      return CampaignAnalytics.fromJson(jsonDecode(response.body));
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }

  Future<List<TrendPoint>> getDeliveryTrends({int days = 7}) async {
    try {
      final response = await _client.get(
        Uri.parse('$baseUrl/v1/analytics/trends?days=$days'),
        headers: _headers,
      );
      _checkResponse(response);
      final jsonList = jsonDecode(response.body) as List;
      return jsonList.map((i) => TrendPoint.fromJson(i)).toList();
    } on ApiException {
      rethrow;
    } catch (e) {
      throw ApiException('Network error: ${e.toString()}');
    }
  }
}
