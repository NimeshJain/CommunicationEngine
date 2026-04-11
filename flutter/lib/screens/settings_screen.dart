import 'package:flutter/material.dart';

import 'admin_datasource_screen.dart';

/// Top-level Settings screen — the operator's control panel.
/// Each tile navigates to a dedicated configuration screen.
class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Settings')),
      body: ListView(
        children: [
          // ── Data Source ─────────────────────────────────────────────────
          _SectionHeader('Data Source & Adapters'),
          _SettingsTile(
            icon: Icons.storage_outlined,
            iconColor: const Color(0xFF1565C0),
            title: 'Customer Data Source',
            subtitle: 'Configure adapter type, JDBC/MongoDB URL, table name & column mappings',
            badge: 'REQUIRED',
            badgeColor: Colors.red,
            onTap: () => Navigator.push(
              context,
              MaterialPageRoute(builder: (_) => const AdminDataSourceScreen()),
            ),
          ),

          // ── Channel Config ───────────────────────────────────────────────
          _SectionHeader('Communication Channels'),
          _SettingsTile(
            icon: Icons.phone_in_talk_outlined,
            iconColor: const Color(0xFF2E7D32),
            title: 'IVR Configuration',
            subtitle: 'Dialler URL, caller ID, retry intervals, IVR script templates',
            onTap: () => Navigator.pushNamed(context, '/admin/ivr'),
          ),
          _SettingsTile(
            icon: Icons.sms_outlined,
            iconColor: const Color(0xFF6A1B9A),
            title: 'SMS Gateway',
            subtitle: 'Provider URL, API key, sender ID, DLT template IDs',
            badge: 'Coming Soon',
            badgeColor: Colors.grey,
            onTap: null,
          ),
          _SettingsTile(
            icon: Icons.message_outlined,
            iconColor: const Color(0xFF00695C),
            title: 'WhatsApp Business',
            subtitle: 'WABA ID, API token, approved template catalogue',
            badge: 'Coming Soon',
            badgeColor: Colors.grey,
            onTap: null,
          ),
          _SettingsTile(
            icon: Icons.email_outlined,
            iconColor: const Color(0xFFE65100),
            title: 'Email / SMTP',
            subtitle: 'SMTP host, port, TLS settings, from address',
            badge: 'Coming Soon',
            badgeColor: Colors.grey,
            onTap: null,
          ),

          // ── About ────────────────────────────────────────────────────────
          _SectionHeader('About'),
          _SettingsTile(
            icon: Icons.info_outline,
            iconColor: Colors.grey,
            title: 'Engine Version',
            subtitle: 'NBFC Campaign Orchestrator v1.0.0',
            onTap: null,
          ),
          const SizedBox(height: 32),
        ],
      ),
    );
  }
}

// ── Sub-widgets ───────────────────────────────────────────────────────────────

class _SectionHeader extends StatelessWidget {
  final String title;
  const _SectionHeader(this.title);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 6),
      child: Text(
        title.toUpperCase(),
        style: TextStyle(
          fontSize: 11,
          fontWeight: FontWeight.w700,
          letterSpacing: 0.8,
          color: Colors.grey.shade500,
        ),
      ),
    );
  }
}

class _SettingsTile extends StatelessWidget {
  final IconData icon;
  final Color iconColor;
  final String title;
  final String subtitle;
  final String? badge;
  final Color? badgeColor;
  final VoidCallback? onTap;

  const _SettingsTile({
    required this.icon,
    required this.iconColor,
    required this.title,
    required this.subtitle,
    this.badge,
    this.badgeColor,
    this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
      enabled: onTap != null,
      leading: Container(
        width: 44,
        height: 44,
        decoration: BoxDecoration(
          color: iconColor.withOpacity(0.1),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Icon(icon, color: iconColor, size: 22),
      ),
      title: Row(
        children: [
          Expanded(
            child: Text(title,
                style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
          ),
          if (badge != null)
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
              decoration: BoxDecoration(
                color: (badgeColor ?? Colors.blue).withOpacity(0.12),
                borderRadius: BorderRadius.circular(4),
              ),
              child: Text(
                badge!,
                style: TextStyle(
                  fontSize: 10,
                  fontWeight: FontWeight.w700,
                  color: badgeColor ?? Colors.blue,
                  letterSpacing: 0.3,
                ),
              ),
            ),
        ],
      ),
      subtitle: Padding(
        padding: const EdgeInsets.only(top: 2),
        child: Text(subtitle,
            style: TextStyle(fontSize: 12, color: Colors.grey.shade600)),
      ),
      trailing: onTap != null
          ? Icon(Icons.chevron_right, color: Colors.grey.shade400)
          : null,
      onTap: onTap,
    );
  }
}
