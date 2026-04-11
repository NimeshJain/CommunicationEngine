import 'package:flutter/material.dart';
import '../models/campaign_model.dart';

import '../services/api_service.dart';
import '../models/analytics_models.dart';

class CampaignMonitorScreen extends StatefulWidget {
  const CampaignMonitorScreen({super.key});

  @override
  State<CampaignMonitorScreen> createState() => _CampaignMonitorScreenState();
}

class _CampaignMonitorScreenState extends State<CampaignMonitorScreen> {
  final ApiService _apiService = ApiService();
  late Future<CampaignAnalytics> _analyticsFuture;
  Campaign? _campaign;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_campaign == null) {
      _campaign = ModalRoute.of(context)?.settings.arguments as Campaign?;
      if (_campaign != null) {
        _analyticsFuture = _apiService.getCampaignAnalytics(_campaign!.id);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_campaign == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Campaign Monitor')),
        body: const Center(child: Text('No campaign selected.')),
      );
    }

    return Scaffold(
      appBar: AppBar(
        title: Text('${_campaign!.name} - Analytics'),
        actions: [
          IconButton(
            icon: const Icon(Icons.refresh),
            onPressed: () {
              setState(() {
                _analyticsFuture = _apiService.getCampaignAnalytics(_campaign!.id);
              });
            },
          )
        ],
      ),
      backgroundColor: Colors.grey.shade50,
      body: FutureBuilder<CampaignAnalytics>(
        future: _analyticsFuture,
        builder: (context, snapshot) {
          if (snapshot.connectionState == ConnectionState.waiting) {
            return const Center(child: CircularProgressIndicator());
          }
          if (snapshot.hasError) {
            return Center(child: Text('Failed to load analytics: ${snapshot.error}'));
          }
          final analytics = snapshot.data!;
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              _buildSummaryHeader(analytics),
              const SizedBox(height: 24),
              const Text('Channel Breakdown', style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
              const SizedBox(height: 12),
              ...analytics.channelBreakdown.map((ch) => _buildChannelCard(ch)),
            ],
          );
        },
      ),
    );
  }

  Widget _buildSummaryHeader(CampaignAnalytics analytics) {
    return Card(
      elevation: 2,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      child: Padding(
        padding: const EdgeInsets.all(20),
        child: Column(
          children: [
            Text(analytics.status, style: TextStyle(
              fontSize: 14, 
              fontWeight: FontWeight.bold, 
              color: analytics.status == 'COMPLETED' ? Colors.green : Colors.blue
            )),
            const SizedBox(height: 8),
            Text('Target Audience: ${analytics.estimatedReach}', style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w600)),
            const SizedBox(height: 16),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceEvenly,
              children: [
                _StatTile(label: 'Delivered', value: _sumDelivered(analytics).toString(), color: Colors.green),
                _StatTile(label: 'Failed', value: _sumFailed(analytics).toString(), color: Colors.red),
                _StatTile(label: 'Skipped', value: _sumSkipped(analytics).toString(), color: Colors.orange),
              ],
            )
          ],
        ),
      ),
    );
  }

  Widget _buildChannelCard(ChannelAnalyticsSummary ch) {
    return Card(
      margin: const EdgeInsets.only(bottom: 12),
      child: ListTile(
        leading: CircleAvatar(
          backgroundColor: Colors.deepPurple.shade50,
          child: Icon(_getIconForChannel(ch.channel), color: Colors.deepPurple),
        ),
        title: Text(ch.channel.toUpperCase(), style: const TextStyle(fontWeight: FontWeight.bold)),
        subtitle: Text('Sent: ${ch.totalSent} | Delivered: ${ch.delivered} | Avg: ${ch.avgDeliveryMs.toInt()}ms'),
        trailing: Text('${ch.deliveryRatePct}%', style: const TextStyle(fontWeight: FontWeight.bold, color: Colors.green, fontSize: 16)),
      ),
    );
  }

  int _sumDelivered(CampaignAnalytics a) => a.channelBreakdown.fold(0, (sum, i) => sum + i.delivered);
  int _sumFailed(CampaignAnalytics a) => a.channelBreakdown.fold(0, (sum, i) => sum + i.failed);
  int _sumSkipped(CampaignAnalytics a) => a.channelBreakdown.fold(0, (sum, i) => sum + i.skipped);

  IconData _getIconForChannel(String channel) {
    switch (channel.toLowerCase()) {
      case 'sms': return Icons.sms;
      case 'whatsapp': return Icons.chat;
      case 'email': return Icons.email;
      case 'ivr': return Icons.phone;
      default: return Icons.device_hub;
    }
  }
}

class _StatTile extends StatelessWidget {
  final String label;
  final String value;
  final Color color;

  const _StatTile({required this.label, required this.value, required this.color});

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Text(value, style: TextStyle(fontSize: 22, fontWeight: FontWeight.bold, color: color)),
        Text(label, style: const TextStyle(fontSize: 12, color: Colors.grey)),
      ],
    );
  }
}
