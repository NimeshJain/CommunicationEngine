// ignore_for_file: deprecated_member_use

import 'package:flutter/material.dart';

/// Email Gateway configuration screen.
/// Supports both Direct SMTP server configuration and HTTP API integration.
class EmailConfigScreen extends StatefulWidget {
  const EmailConfigScreen({super.key});

  @override
  State<EmailConfigScreen> createState() => _EmailConfigScreenState();
}

class _EmailConfigScreenState extends State<EmailConfigScreen> {
  final _formKey = GlobalKey<FormState>();

  String _provider = 'smtp'; // 'smtp' or 'api'

  // ── Mode 1: SMTP ─────────────────────────────────────────────────────────
  final _smtpHostCtrl = TextEditingController(text: 'smtp.gmail.com');
  final _smtpPortCtrl = TextEditingController(text: '587');
  final _smtpUserCtrl = TextEditingController();
  final _smtpPassCtrl = TextEditingController();
  final _smtpFromCtrl = TextEditingController(text: 'no-reply@nbfc.com');
  bool _smtpTls = true;
  bool _showSmtpPass = false;

  // ── Mode 2: API (e.g. SendGrid) ──────────────────────────────────────────
  final _apiUrlCtrl = TextEditingController(text: 'https://api.sendgrid.com/v3/mail/send');
  final _apiKeyCtrl = TextEditingController();
  final _apiFromCtrl = TextEditingController(text: 'no-reply@nbfc.com');
  bool _showApiKey = false;

  @override
  void dispose() {
    _smtpHostCtrl.dispose(); _smtpPortCtrl.dispose(); _smtpUserCtrl.dispose();
    _smtpPassCtrl.dispose(); _smtpFromCtrl.dispose();
    _apiUrlCtrl.dispose(); _apiKeyCtrl.dispose(); _apiFromCtrl.dispose();
    super.dispose();
  }

  void _showYamlDialog() {
    final buf = StringBuffer();
    buf.writeln('# -- Email Configuration --');
    buf.writeln('channels:');
    buf.writeln('  email:');
    buf.writeln('    provider: $_provider');

    if (_provider == 'smtp') {
      buf.writeln('    smtp:');
      buf.writeln('      host: ${_smtpHostCtrl.text.trim()}');
      buf.writeln('      port: ${_smtpPortCtrl.text.trim()}');
      buf.writeln('      username: ${_smtpUserCtrl.text.trim()}');
      buf.writeln('      password: <REDACTED>');
      buf.writeln('      properties:');
      buf.writeln('        mail.smtp.auth: true');
      buf.writeln('        mail.smtp.starttls.enable: $_smtpTls');
      buf.writeln('    defaults:');
      buf.writeln('      from: ${_smtpFromCtrl.text.trim()}');
    } else {
      buf.writeln('    api:');
      buf.writeln('      url: ${_apiUrlCtrl.text.trim()}');
      buf.writeln('      key: <REDACTED>');
      buf.writeln('    defaults:');
      buf.writeln('      from: ${_apiFromCtrl.text.trim()}');
    }

    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('application.yml — Email'),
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
        title: const Text('Email Configuration'),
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
            // ── Integration Type Toggle ──────────────────────────────────────
            Container(
              decoration: BoxDecoration(
                color: Colors.orange.shade50,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: Colors.orange.shade200),
              ),
              padding: const EdgeInsets.all(12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(children: [
                    Icon(Icons.forward_to_inbox, color: Colors.orange.shade800, size: 18),
                    const SizedBox(width: 8),
                    Text('Select Delivery Method',
                        style: TextStyle(fontWeight: FontWeight.w700, color: Colors.orange.shade900)),
                  ]),
                  const SizedBox(height: 12),
                  Row(children: [
                    Expanded(
                      child: RadioListTile<String>(
                        title: const Text('Direct SMTP', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600)),
                        subtitle: const Text('Standard Mail Server', style: TextStyle(fontSize: 11)),
                        value: 'smtp',
                        groupValue: _provider,
                        onChanged: (v) => setState(() => _provider = v!),
                        activeColor: Colors.orange.shade700,
                        contentPadding: EdgeInsets.zero,
                      ),
                    ),
                    Expanded(
                      child: RadioListTile<String>(
                        title: const Text('HTTP API', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600)),
                        subtitle: const Text('SendGrid, Mailgun...', style: TextStyle(fontSize: 11)),
                        value: 'api',
                        groupValue: _provider,
                        onChanged: (v) => setState(() => _provider = v!),
                        activeColor: Colors.orange.shade700,
                        contentPadding: EdgeInsets.zero,
                      ),
                    ),
                  ]),
                ],
              ),
            ),
            const SizedBox(height: 12),

            // ── Dynamic Provider Forms ───────────────────────────────────────
            if (_provider == 'smtp') _buildSmtpForm() else _buildApiForm(),

            const SizedBox(height: 32),
            ElevatedButton.icon(
              onPressed: _showYamlDialog,
              icon: const Icon(Icons.file_copy_outlined),
              label: const Text('Generate application.yml Snippet'),
              style: ElevatedButton.styleFrom(
                minimumSize: const Size.fromHeight(48),
                backgroundColor: Colors.orange.shade800,
                foregroundColor: Colors.white,
              ),
            ),
            const SizedBox(height: 30),
          ],
        ),
      ),
    );
  }

  Widget _buildSmtpForm() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const _Section('SMTP Connection'),
        Row(children: [
          Expanded(
            flex: 2,
            child: _Field(ctrl: _smtpHostCtrl, label: 'Host', hint: 'smtp.gmail.com', icon: Icons.storage),
          ),
          const SizedBox(width: 12),
          Expanded(
            flex: 1,
            child: _Field(ctrl: _smtpPortCtrl, label: 'Port', hint: '587', icon: Icons.numbers),
          ),
        ]),
        const SizedBox(height: 12),
        SwitchListTile(
          title: const Text('Enable STARTTLS / SSL', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600)),
          subtitle: const Text('Encrypts the communication', style: TextStyle(fontSize: 11)),
          value: _smtpTls,
          activeColor: Colors.orange.shade800,
          contentPadding: EdgeInsets.zero,
          onChanged: (v) => setState(() => _smtpTls = v),
        ),

        const _Section('Authentication & Sender'),
        _Field(ctrl: _smtpUserCtrl, label: 'Username', hint: 'user@nbfc.com', icon: Icons.person_outline),
        const SizedBox(height: 12),
        TextFormField(
          controller: _smtpPassCtrl,
          obscureText: !_showSmtpPass,
          style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
          decoration: InputDecoration(
            labelText: 'Password / App Password',
            prefixIcon: const Icon(Icons.vpn_key_outlined, size: 18),
            suffixIcon: IconButton(
              icon: Icon(_showSmtpPass ? Icons.visibility_off : Icons.visibility, size: 18),
              onPressed: () => setState(() => _showSmtpPass = !_showSmtpPass),
            ),
          ),
        ),
        const SizedBox(height: 12),
        _Field(ctrl: _smtpFromCtrl, label: 'Default \'From\' Address', hint: 'no-reply@nbfc.com', icon: Icons.alternate_email),
      ],
    );
  }

  Widget _buildApiForm() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const _Section('API Configuration'),
        _Field(ctrl: _apiUrlCtrl, label: 'Provider API URL',
            hint: 'https://api.sendgrid.com/v3/mail/send', icon: Icons.link),
        const SizedBox(height: 12),
        TextFormField(
          controller: _apiKeyCtrl,
          obscureText: !_showApiKey,
          style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
          decoration: InputDecoration(
            labelText: 'API Auth Key / Bearer Token',
            prefixIcon: const Icon(Icons.vpn_key_outlined, size: 18),
            suffixIcon: IconButton(
              icon: Icon(_showApiKey ? Icons.visibility_off : Icons.visibility, size: 18),
              onPressed: () => setState(() => _showApiKey = !_showApiKey),
            ),
          ),
        ),

        const _Section('Sender Identity'),
        _Field(ctrl: _apiFromCtrl, label: 'Default \'From\' Address', hint: 'no-reply@nbfc.com', icon: Icons.alternate_email),
      ],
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
