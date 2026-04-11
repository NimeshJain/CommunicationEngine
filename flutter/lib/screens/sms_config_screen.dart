import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

/// SMS Gateway configuration screen.
/// Targets the Sinch SMS Integration.
class SmsConfigScreen extends StatefulWidget {
  const SmsConfigScreen({super.key});

  @override
  State<SmsConfigScreen> createState() => _SmsConfigScreenState();
}

class _SmsConfigScreenState extends State<SmsConfigScreen> {
  final _formKey = GlobalKey<FormState>();

  // ── Connection ────────────────────────────────────────────────────────────
  // Defaulting to Sinch production APIs
  final _tokenUrlCtrl = TextEditingController(
      text: 'https://auth.sinch.com/oauth2/token');
  final _sendUrlCtrl = TextEditingController(
      text: 'https://us.sms.api.sinch.com/xms/v1');
  final _webhookUrlCtrl = TextEditingController();

  // ── Credentials ──────────────────────────────────────────────────────────
  final _clientIdCtrl = TextEditingController();
  final _clientSecretCtrl = TextEditingController();
  final _servicePlanIdCtrl = TextEditingController();
  bool _showSecret = false;

  // ── Sender IDs ────────────────────────────────────────────────────────────
  final _defaultSenderIdCtrl = TextEditingController(text: 'NBFCTX');

  @override
  void dispose() {
    _tokenUrlCtrl.dispose();
    _sendUrlCtrl.dispose();
    _webhookUrlCtrl.dispose();
    _clientIdCtrl.dispose();
    _clientSecretCtrl.dispose();
    _servicePlanIdCtrl.dispose();
    _defaultSenderIdCtrl.dispose();
    super.dispose();
  }

  void _showYamlDialog() {
    final buf = StringBuffer()
      ..writeln('# -- SMS Gateway Configuration --')
      ..writeln('channels:')
      ..writeln('  sms:')
      ..writeln('    provider: sinch')
      ..writeln('    api:')
      ..writeln('      token-url: ${_tokenUrlCtrl.text.trim()}')
      ..writeln('      send-url: ${_sendUrlCtrl.text.trim()}')
      ..writeln('      reverse-feeds-webhook: ${_webhookUrlCtrl.text.trim()}')
      ..writeln('    auth:')
      ..writeln('      client-id: ${_clientIdCtrl.text.trim()}')
      ..writeln('      client-secret: <REDACTED>')
      ..writeln('      service-plan-id: ${_servicePlanIdCtrl.text.trim()}')
      ..writeln('    defaults:')
      ..writeln('      sender-id: ${_defaultSenderIdCtrl.text.trim()}');

    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('application.yml — SMS Section'),
        content: SingleChildScrollView(
          child: SelectableText(
            buf.toString(),
            style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Close')),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('SMS Gateway Configuration'),
        actions: [
          IconButton(
            icon: const Icon(Icons.code),
            tooltip: 'Generate YAML snippet',
            onPressed: _showYamlDialog,
          ),
        ],
      ),
      body: Form(
        key: _formKey,
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            // ── Info banner ────────────────────────────────────────────────
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: Colors.purple.shade50,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: Colors.purple.shade200),
              ),
              child: Row(children: [
                Icon(Icons.sms_outlined, color: Colors.purple.shade700),
                const SizedBox(width: 10),
                Expanded(child: Text(
                  'Configure your Sinch SMS Gateway. These settings are applied '
                  'when channel = SMS is targeted in a campaign.',
                  style: TextStyle(fontSize: 12, color: Colors.purple.shade900),
                )),
              ]),
            ),

            // ── URLs ───────────────────────────────────────────────────────
            _Section('API Endpoints (Sinch)'),
            _Field(ctrl: _tokenUrlCtrl, label: 'Token Generation URL',
                hint: 'https://auth.sinch.com/oauth2/token', icon: Icons.security_outlined),
            const SizedBox(height: 12),
            _Field(ctrl: _sendUrlCtrl, label: 'SMS Send URL (Base)',
                hint: 'https://us.sms.api.sinch.com/xms/v1', icon: Icons.send_outlined),
            const SizedBox(height: 12),
            _Field(ctrl: _webhookUrlCtrl, label: 'Reverse Feeds / Webhook URL (Your Server)',
                hint: 'https://campaigns.nbfc.com/callbacks/sinch/sms', icon: Icons.call_received),

            // ── Credentials ────────────────────────────────────────────────
            _Section('Authentication Details'),
            _Field(ctrl: _servicePlanIdCtrl, label: 'Service Plan ID',
                hint: 'Required for Sinch SMS API URL pathing', icon: Icons.badge_outlined),
            const SizedBox(height: 12),
            _Field(ctrl: _clientIdCtrl, label: 'Client / App ID',
                hint: 'Application ID from Sinch console', icon: Icons.account_circle_outlined),
            const SizedBox(height: 12),
            TextFormField(
              controller: _clientSecretCtrl,
              obscureText: !_showSecret,
              style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
              decoration: InputDecoration(
                labelText: 'Client Secret',
                hintText: 'Secret key',
                prefixIcon: const Icon(Icons.vpn_key_outlined, size: 18),
                suffixIcon: IconButton(
                  icon: Icon(_showSecret ? Icons.visibility_off : Icons.visibility, size: 18),
                  onPressed: () => setState(() => _showSecret = !_showSecret),
                ),
              ),
            ),

            // ── Sender ID ──────────────────────────────────────────────────
            _Section('Sender Configuration'),
            _Field(ctrl: _defaultSenderIdCtrl, label: 'Default DLT/Sender ID',
                hint: 'e.g. NBFCTX', icon: Icons.perm_identity),
            const SizedBox(height: 6),
            Text(
              'Used as the default originating address unless overridden by the campaign template.',
              style: TextStyle(fontSize: 11, color: Colors.grey.shade500),
            ),

            const SizedBox(height: 32),
            ElevatedButton.icon(
              onPressed: _showYamlDialog,
              icon: const Icon(Icons.file_copy_outlined),
              label: const Text('Generate application.yml Snippet'),
              style: ElevatedButton.styleFrom(
                minimumSize: const Size.fromHeight(48),
                backgroundColor: Colors.purple.shade600,
                foregroundColor: Colors.white,
              ),
            ),
            const SizedBox(height: 30),
          ],
        ),
      ),
    );
  }
}

// ── Shared Sub-widgets ────────────────────────────────────────────────────────

class _Section extends StatelessWidget {
  final String title;
  const _Section(this.title);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(top: 24, bottom: 12),
      child: Row(children: [
        Expanded(child: Divider(color: Colors.grey.shade200)),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 10),
          child: Text(title.toUpperCase(),
              style: TextStyle(fontSize: 10, fontWeight: FontWeight.w700,
                  letterSpacing: 0.8, color: Colors.grey.shade500)),
        ),
        Expanded(child: Divider(color: Colors.grey.shade200)),
      ]),
    );
  }
}

class _Field extends StatelessWidget {
  final TextEditingController ctrl;
  final String label, hint;
  final IconData icon;

  const _Field({required this.ctrl, required this.label,
      required this.hint, required this.icon});

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: ctrl,
      style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
      decoration: InputDecoration(
        labelText: label,
        hintText: hint,
        prefixIcon: Icon(icon, size: 18),
      ),
    );
  }
}
