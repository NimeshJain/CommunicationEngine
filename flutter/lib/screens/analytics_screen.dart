import 'package:flutter/material.dart';
import 'package:fl_chart/fl_chart.dart';
import '../services/api_service.dart';
import '../models/analytics_models.dart';
import '../models/campaign_model.dart';

class AnalyticsScreen extends StatefulWidget {
  const AnalyticsScreen({super.key});

  @override
  State<AnalyticsScreen> createState() => _AnalyticsScreenState();
}

class _AnalyticsScreenState extends State<AnalyticsScreen> with SingleTickerProviderStateMixin {
  late TabController _tabController;
  final ApiService _apiService = ApiService();

  List<ChannelAnalyticsSummary> _overallSummary = [];
  List<Campaign> _campaigns = [];
  List<TrendPoint> _trends = [];
  bool _isLoading = false;

  @override
  void initState() {
    super.initState();
    _tabController = TabController(length: 3, vsync: this);
    _loadData();
  }

  Future<void> _loadData() async {
    setState(() => _isLoading = true);
    try {
      final summary = await _apiService.getOverallSummary();
      final campaigns = await _apiService.listCampaigns();
      final trends = await _apiService.getDeliveryTrends(days: 7);
      
      setState(() {
        _overallSummary = summary;
        _campaigns = campaigns;
        _trends = trends;
      });
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Failed to load analytics: $e')));
      }
    } finally {
      if (mounted) {
        setState(() => _isLoading = false);
      }
    }
  }

  @override
  void dispose() {
    _tabController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.grey.shade50,
      appBar: AppBar(
        title: const Text('Delivery Analytics', style: TextStyle(fontWeight: FontWeight.bold)),
        backgroundColor: Colors.white,
        foregroundColor: Colors.black87,
        elevation: 0,
        actions: [
          IconButton(
            icon: const Icon(Icons.refresh),
            onPressed: _loadData,
          ),
        ],
        bottom: TabBar(
          controller: _tabController,
          labelColor: Colors.deepPurple,
          unselectedLabelColor: Colors.grey,
          indicatorColor: Colors.deepPurple,
          tabs: const [
            Tab(text: 'Overview', icon: Icon(Icons.dashboard)),
            Tab(text: 'Campaigns', icon: Icon(Icons.campaign)),
            Tab(text: 'Trends', icon: Icon(Icons.timeline)),
          ],
        ),
      ),
      body: _isLoading 
        ? const Center(child: CircularProgressIndicator())
        : TabBarView(
            controller: _tabController,
            children: [
              _buildOverviewTab(),
              _buildCampaignsTab(),
              _buildTrendsTab(),
            ],
          ),
    );
  }

  // ── Overview Tab ────────────────────────────────────────────────────────

  Widget _buildOverviewTab() {
    if (_overallSummary.isEmpty) {
      return const Center(child: Text('No dispatch data available.'));
    }

    int totalSent = _overallSummary.fold(0, (sum, item) => sum + item.totalSent);
    int totalDelivered = _overallSummary.fold(0, (sum, item) => sum + item.delivered);
    int totalFailed = _overallSummary.fold(0, (sum, item) => sum + item.failed);

    return RefreshIndicator(
      onRefresh: _loadData,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Row(
            children: [
              Expanded(child: _StatCard(title: 'Total Sent', value: totalSent.toString(), color: Colors.blue)),
              const SizedBox(width: 12),
              Expanded(child: _StatCard(title: 'Delivered', value: totalDelivered.toString(), color: Colors.green)),
              const SizedBox(width: 12),
              Expanded(child: _StatCard(title: 'Failed', value: totalFailed.toString(), color: Colors.red)),
            ],
          ),
          const SizedBox(height: 24),
          const Text('Channel Delivery Success Rate', style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
          const SizedBox(height: 16),
          SizedBox(
            height: 300,
            child: Card(
              elevation: 2,
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
              child: Padding(
                padding: const EdgeInsets.all(16.0),
                child: BarChart(
                  BarChartData(
                    alignment: BarChartAlignment.spaceAround,
                    maxY: 100,
                    barTouchData: const BarTouchData(enabled: true),
                    titlesData: FlTitlesData(
                      show: true,
                      bottomTitles: AxisTitles(
                        sideTitles: SideTitles(
                          showTitles: true,
                          getTitlesWidget: (value, meta) {
                            if (value.toInt() >= 0 && value.toInt() < _overallSummary.length) {
                              return Padding(
                                padding: const EdgeInsets.only(top: 8.0),
                                child: Text(_overallSummary[value.toInt()].channel, style: const TextStyle(fontSize: 10, fontWeight: FontWeight.bold)),
                              );
                            }
                            return const Text('');
                          },
                        ),
                      ),
                      leftTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                      topTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                      rightTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                    ),
                    borderData: FlBorderData(show: false),
                    barGroups: _overallSummary.asMap().entries.map((entry) {
                      int index = entry.key;
                      var stat = entry.value;
                      return BarChartGroupData(
                        x: index,
                        barRods: [
                          BarChartRodData(
                            toY: stat.deliveryRatePct,
                            color: Colors.green.shade400,
                            width: 20,
                            borderRadius: BorderRadius.circular(4),
                          ),
                        ],
                        showingTooltipIndicators: [0],
                      );
                    }).toList(),
                  ),
                ),
              ),
            ),
          ),
          const SizedBox(height: 24),
          const Text('Detailed Channel Stats', style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
          const SizedBox(height: 12),
          ..._overallSummary.map((stat) => Card(
            margin: const EdgeInsets.only(bottom: 12),
            child: ListTile(
              leading: CircleAvatar(
                backgroundColor: Colors.deepPurple.shade50,
                child: Icon(_getIconForChannel(stat.channel), color: Colors.deepPurple),
              ),
              title: Text(stat.channel.toUpperCase(), style: const TextStyle(fontWeight: FontWeight.bold)),
              subtitle: Text('Sent: ${stat.totalSent} | Delivered: ${stat.delivered} | Failed: ${stat.failed}'),
              trailing: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  Text('${stat.deliveryRatePct.toStringAsFixed(1)}%', style: const TextStyle(fontWeight: FontWeight.bold, color: Colors.green)),
                  Text('Avg: ${stat.avgDeliveryMs.toInt()}ms', style: const TextStyle(fontSize: 10)),
                ],
              ),
            ),
          )),
        ],
      ),
    );
  }

  // ── Campaigns Tab ───────────────────────────────────────────────────────

  Widget _buildCampaignsTab() {
    if (_campaigns.isEmpty) {
      return const Center(child: Text('No campaigns found.'));
    }

    return ListView.builder(
      padding: const EdgeInsets.all(16),
      itemCount: _campaigns.length,
      itemBuilder: (context, index) {
        final campaign = _campaigns[index];
        return Card(
          elevation: 2,
          margin: const EdgeInsets.only(bottom: 16),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
          child: ExpansionTile(
            title: Text(campaign.name, style: const TextStyle(fontWeight: FontWeight.bold)),
            subtitle: Text('Status: ${campaign.status} | Total Targets: ${campaign.estimatedReach}'),
            children: [
              FutureBuilder<CampaignAnalytics>(
                future: _apiService.getCampaignAnalytics(campaign.id),
                builder: (context, snapshot) {
                  if (snapshot.connectionState == ConnectionState.waiting) {
                    return const Padding(padding: EdgeInsets.all(16.0), child: CircularProgressIndicator());
                  }
                  if (snapshot.hasError) {
                    return const Padding(padding: EdgeInsets.all(16.0), child: Text('Failed to load breakdown.'));
                  }
                  final analytics = snapshot.data!;
                  if (analytics.channelBreakdown.isEmpty) {
                    return const Padding(padding: EdgeInsets.all(16.0), child: Text('No logs yet.'));
                  }
                  return Padding(
                    padding: const EdgeInsets.all(16.0),
                    child: Column(
                      children: analytics.channelBreakdown.map((ch) {
                        return Padding(
                          padding: const EdgeInsets.symmetric(vertical: 4.0),
                          child: Row(
                            mainAxisAlignment: MainAxisAlignment.spaceBetween,
                            children: [
                              Text(ch.channel, style: const TextStyle(fontWeight: FontWeight.w600)),
                              Text('${ch.delivered} delivered / ${ch.totalSent} sent (${ch.deliveryRatePct}%)'),
                            ],
                          ),
                        );
                      }).toList(),
                    ),
                  );
                },
              )
            ],
          ),
        );
      },
    );
  }

  // ── Trends Tab ──────────────────────────────────────────────────────────

  Widget _buildTrendsTab() {
    if (_trends.isEmpty) {
      return const Center(child: Text('No trend data available for the past 7 days.'));
    }

    // Process trends by date
    final Map<String, int> dailyDelivered = {};
    for (var point in _trends) {
      dailyDelivered[point.dateStr] = (dailyDelivered[point.dateStr] ?? 0) + point.delivered;
    }

    final sortedDates = dailyDelivered.keys.toList()..sort();
    final spots = <FlSpot>[];
    
    double maxY = 0;
    for (int i = 0; i < sortedDates.length; i++) {
      final val = dailyDelivered[sortedDates[i]]!.toDouble();
      spots.add(FlSpot(i.toDouble(), val));
      if (val > maxY) maxY = val;
    }

    return Padding(
      padding: const EdgeInsets.all(16.0),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Text('7-Day Delivery Volume Trend', style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
          const SizedBox(height: 24),
          Expanded(
            child: Card(
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
              child: Padding(
                padding: const EdgeInsets.only(right: 24.0, left: 16.0, top: 24, bottom: 16),
                child: LineChart(
                  LineChartData(
                    gridData: const FlGridData(show: true, drawVerticalLine: false),
                    titlesData: FlTitlesData(
                      show: true,
                      bottomTitles: AxisTitles(
                        sideTitles: SideTitles(
                          showTitles: true,
                          getTitlesWidget: (value, meta) {
                            if (value.toInt() >= 0 && value.toInt() < sortedDates.length) {
                              // Only show day/month
                              final dateStr = sortedDates[value.toInt()];
                              final parts = dateStr.split('-');
                              if (parts.length == 3) {
                                return Padding(
                                  padding: const EdgeInsets.only(top: 8.0),
                                  child: Text('${parts[2]}/${parts[1]}', style: const TextStyle(fontSize: 10)),
                                );
                              }
                            }
                            return const Text('');
                          },
                        ),
                      ),
                      topTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                      rightTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                    ),
                    borderData: FlBorderData(show: false),
                    minX: 0,
                    maxX: (sortedDates.length - 1).toDouble(),
                    minY: 0,
                    maxY: maxY * 1.2,
                    lineBarsData: [
                      LineChartBarData(
                        spots: spots,
                        isCurved: true,
                        color: Colors.deepPurple,
                        barWidth: 4,
                        isStrokeCapRound: true,
                        dotData: const FlDotData(show: true),
                        belowBarData: BarAreaData(
                          show: true,
                          color: Colors.deepPurple.withValues(alpha: 0.15),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }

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

class _StatCard extends StatelessWidget {
  final String title;
  final String value;
  final Color color;

  const _StatCard({required this.title, required this.value, required this.color});

  @override
  Widget build(BuildContext context) {
    return Card(
      elevation: 2,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 20, horizontal: 12),
        child: Column(
          children: [
            Text(title, style: TextStyle(fontSize: 13, color: Colors.grey.shade600, fontWeight: FontWeight.w600)),
            const SizedBox(height: 8),
            Text(value, style: TextStyle(fontSize: 24, fontWeight: FontWeight.bold, color: color)),
          ],
        ),
      ),
    );
  }
}
