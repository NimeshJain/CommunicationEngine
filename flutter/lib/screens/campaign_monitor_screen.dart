import 'package:flutter/material.dart';
import '../models/campaign_model.dart';

class CampaignMonitorScreen extends StatefulWidget {
  const CampaignMonitorScreen({super.key});

  @override
  State<CampaignMonitorScreen> createState() => _CampaignMonitorScreenState();
}

class _CampaignMonitorScreenState extends State<CampaignMonitorScreen> {
  @override
  Widget build(BuildContext context) {
    final campaign =
        ModalRoute.of(context)?.settings.arguments as Campaign?;

    return Scaffold(
      appBar: AppBar(
        title: const Text('Campaign Monitor'),
      ),
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                Icons.bar_chart_outlined,
                size: 80,
                color: Colors.grey.shade400,
              ),
              const SizedBox(height: 20),
              const Text(
                'Campaign analytics coming soon',
                style: TextStyle(
                  fontSize: 18,
                  fontWeight: FontWeight.w600,
                ),
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 12),
              if (campaign != null)
                Text(
                  'Campaign: ${campaign.name}',
                  style: TextStyle(
                    fontSize: 14,
                    color: Colors.grey.shade600,
                  ),
                  textAlign: TextAlign.center,
                ),
              const SizedBox(height: 8),
              Text(
                'Real-time delivery stats, channel breakdown, and conversion\n'
                'metrics will be available here.',
                style: TextStyle(
                  fontSize: 13,
                  color: Colors.grey.shade500,
                ),
                textAlign: TextAlign.center,
              ),
            ],
          ),
        ),
      ),
    );
  }
}
