import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../models/campaign_model.dart';
import '../services/api_service.dart';

/// Read-only adapter status banner shown at the top of the dashboard.
class DataSourceStatusBanner extends StatefulWidget {
  const DataSourceStatusBanner({super.key});

  @override
  State<DataSourceStatusBanner> createState() => _DataSourceStatusBannerState();
}

class _DataSourceStatusBannerState extends State<DataSourceStatusBanner> {
  DataSourceStatus? _status;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final api = context.read<ApiService>();
      final s = await api.getDataSourceStatus();
      if (mounted) setState(() { _status = s; _loading = false; });
    } catch (_) {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) {
      return const LinearProgressIndicator();
    }
    if (_status == null) return const SizedBox.shrink();

    final connected = _status!.connected;
    final color = connected ? Colors.green.shade700 : Colors.red.shade700;
    final bgColor = connected ? Colors.green.shade50 : Colors.red.shade50;

    return InkWell(
      onTap: () => Navigator.pushNamed(context, '/admin/datasource'),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
        color: bgColor,
        child: Row(
          children: [
            Icon(connected ? Icons.cloud_done_outlined : Icons.cloud_off_outlined,
                color: color, size: 20),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Data Source: ${_status!.adapterType.toUpperCase()} — '
                    '${connected ? "Connected" : "Disconnected"}',
                    style: TextStyle(
                        color: color,
                        fontWeight: FontWeight.w600,
                        fontSize: 12),
                  ),
                  if (connected)
                    Text(
                      '~${_formatCount(_status!.estimatedTotalRecords)} total records',
                      style: TextStyle(color: color, fontSize: 11),
                    ),
                  if (!connected && _status!.connectionError != null)
                    Text(
                      _status!.connectionError!,
                      style: TextStyle(color: color, fontSize: 10),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                ],
              ),
            ),
            Icon(Icons.chevron_right, color: color, size: 18),
          ],
        ),
      ),
    );
  }

  String _formatCount(int count) {
    if (count >= 1000000) return '${(count / 1000000).toStringAsFixed(1)}M';
    if (count >= 1000) return '${(count / 1000).toStringAsFixed(1)}K';
    return count.toString();
  }
}
