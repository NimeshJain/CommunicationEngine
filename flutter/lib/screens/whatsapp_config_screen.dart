import 'package:flutter/material.dart';

import '../services/api_service.dart';

/// WhatsApp Gateway configuration screen.
/// Supports both Direct Meta Integration and Sinch Proxy.
class WhatsAppConfigScreen extends StatefulWidget {
  const WhatsAppConfigScreen({super.key});

  @override
  State<WhatsAppConfigScreen> createState() => _WhatsAppConfigScreenState();
}

class _WhatsAppConfigScreenState extends State<WhatsAppConfigScreen> {
  final _formKey = GlobalKey<FormState>();
  final _apiService = ApiService();
  bool _isLoading = false;

  String _provider = 'meta'; // 'meta' or 'sinch'

  // ── Mode 1: Meta (Direct) ────────────────────────────────────────────────
  final _metaWabaIdCtrl = TextEditingController();
  final _metaPhoneIdCtrl = TextEditingController();
  final _metaTokenCtrl = TextEditingController();
  final _metaApiVersionCtrl = TextEditingController(text: 'v18.0');
  final _metaWebhookUrlCtrl = TextEditingController();
  bool _showMetaToken = false;

  // ── Mode 2: Sinch ────────────────────────────────────────────────────────
  final _sinchTokenUrlCtrl = TextEditingController(text: 'https://auth.sinch.com/oauth2/token');
  final _sinchSendUrlCtrl = TextEditingController(text: 'https://us.conversation.api.sinch.com/v1/projects/{project_id}/messages:send');
  final _sinchWebhookUrlCtrl = TextEditingController();
  final _sinchAppIdCtrl = TextEditingController();
  final _sinchSecretCtrl = TextEditingController();
  bool _showSinchSecret = false;

  @override
  void initState() {
    super.initState();
    _loadConfig();
  }

  Future<void> _loadConfig() async {
    setState(() => _isLoading = true);
    try {
      final data = await _apiService.getChannelConfig('whatsapp');
      if (data.isNotEmpty) {
        setState(() {
          _provider = data['provider'] as String? ?? 'meta';
          final config = data['config'] as Map<String, dynamic>? ?? {};
          if (_provider == 'meta') {
            final metaOpts = config['meta'] as Map<String, dynamic>? ?? {};
            _metaWabaIdCtrl.text = metaOpts['waba-id']?.toString() ?? '';
            _metaPhoneIdCtrl.text = metaOpts['phone-number-id']?.toString() ?? '';
            _metaTokenCtrl.text = metaOpts['access-token']?.toString() ?? '';
            _metaApiVersionCtrl.text = metaOpts['api-version']?.toString() ?? 'v18.0';
            _metaWebhookUrlCtrl.text = config['webhook-url']?.toString() ?? '';
          } else {
            final sinchOpts = config['sinch'] as Map<String, dynamic>? ?? {};
            final apiOpts = sinchOpts['api'] as Map<String, dynamic>? ?? {};
            final authOpts = sinchOpts['auth'] as Map<String, dynamic>? ?? {};
            _sinchTokenUrlCtrl.text = apiOpts['token-url']?.toString() ?? '';
            _sinchSendUrlCtrl.text = apiOpts['send-url']?.toString() ?? '';
            _sinchAppIdCtrl.text = authOpts['app-id']?.toString() ?? '';
            _sinchSecretCtrl.text = authOpts['secret']?.toString() ?? '';
            _sinchWebhookUrlCtrl.text = config['webhook-url']?.toString() ?? '';
          }
        });
      }
    } catch (e) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Failed to load config: $e')));
    } finally {
      setState(() => _isLoading = false);
    }
  }

  Map<String, dynamic> _buildConfigMap() {
    if (_provider == 'meta') {
      return {
        'meta': {
          'waba-id': _metaWabaIdCtrl.text.trim(),
          'phone-number-id': _metaPhoneIdCtrl.text.trim(),
          'access-token': _metaTokenCtrl.text.trim(),
          'api-version': _metaApiVersionCtrl.text.trim(),
        },
        'webhook-url': _metaWebhookUrlCtrl.text.trim(),
      };
    } else {
      return {
        'sinch': {
          'api': {
            'token-url': _sinchTokenUrlCtrl.text.trim(),
            'send-url': _sinchSendUrlCtrl.text.trim(),
          },
          'auth': {
            'app-id': _sinchAppIdCtrl.text.trim(),
            'secret': _sinchSecretCtrl.text.trim(),
          }
        },
        'webhook-url': _sinchWebhookUrlCtrl.text.trim(),
      };
    }
  }

  Future<void> _saveConfig() async {
    if (!_formKey.currentState!.validate()) return;
    setState(() => _isLoading = true);
    try {
      await _apiService.saveChannelConfig('whatsapp', _provider, _buildConfigMap());
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Configuration saved to database!'), backgroundColor: Colors.green),
      );
    } catch (e) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Save failed: $e')));
    } finally {
      setState(() => _isLoading = false);
    }
  }

  Future<void> _testConnection() async {
    if (!_formKey.currentState!.validate()) return;
    setState(() => _isLoading = true);
    try {
      final res = await _apiService.testChannelConfig('whatsapp', _provider, _buildConfigMap());
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(res['message'] ?? 'Test Successful'), backgroundColor: Colors.green),
      );
    } catch (e) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Test failed: $e')));
    } finally {
      setState(() => _isLoading = false);
    }
  }

  @override
  void dispose() {
    _metaWabaIdCtrl.dispose(); _metaPhoneIdCtrl.dispose(); _metaTokenCtrl.dispose();
    _metaApiVersionCtrl.dispose(); _metaWebhookUrlCtrl.dispose();
    _sinchTokenUrlCtrl.dispose(); _sinchSendUrlCtrl.dispose(); _sinchWebhookUrlCtrl.dispose();
    _sinchAppIdCtrl.dispose(); _sinchSecretCtrl.dispose();
    super.dispose();
  }

  void _showYamlDialog() {
    final buf = StringBuffer();
    buf.writeln('# -- WhatsApp Configuration --');
    buf.writeln('channels:');
    buf.writeln('  whatsapp:');
    buf.writeln('    provider: $_provider');

    if (_provider == 'meta') {
      buf.writeln('    meta:');
      buf.writeln('      waba-id: ${_metaWabaIdCtrl.text.trim()}');
      buf.writeln('      phone-number-id: ${_metaPhoneIdCtrl.text.trim()}');
      buf.writeln('      access-token: <REDACTED>');
      buf.writeln('      api-version: ${_metaApiVersionCtrl.text.trim()}');
      buf.writeln('      webhook-verify-token: <RANDOM_STRING>');
      buf.writeln('    webhook-url: ${_metaWebhookUrlCtrl.text.trim()}');
    } else {
      buf.writeln('    sinch:');
      buf.writeln('      api:');
      buf.writeln('        token-url: ${_sinchTokenUrlCtrl.text.trim()}');
      buf.writeln('        send-url: ${_sinchSendUrlCtrl.text.trim()}');
      buf.writeln('      auth:');
      buf.writeln('        app-id: ${_sinchAppIdCtrl.text.trim()}');
      buf.writeln('        secret: <REDACTED>');
      buf.writeln('    webhook-url: ${_sinchWebhookUrlCtrl.text.trim()}');
    }

    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('application.yml — WhatsApp'),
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
        title: const Text('WhatsApp Configuration'),
        actions: [
          IconButton(
            icon: const Icon(Icons.refresh),
            tooltip: 'Reload configuration',
            onPressed: _loadConfig,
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
                color: Colors.teal.shade50,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: Colors.teal.shade200),
              ),
              padding: const EdgeInsets.all(12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(children: [
                    Icon(Icons.hub_outlined, color: Colors.teal.shade800, size: 18),
                    const SizedBox(width: 8),
                    Text('Select Integration Provider',
                        style: TextStyle(fontWeight: FontWeight.w700, color: Colors.teal.shade900)),
                  ]),
                  const SizedBox(height: 12),
                  Row(children: [
                    Expanded(
                      child: RadioListTile<String>(
                        title: const Text('Direct Meta API', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600)),
                        subtitle: const Text('Use Official WABA directly', style: TextStyle(fontSize: 11)),
                        value: 'meta',
                        groupValue: _provider,
                        onChanged: (v) => setState(() => _provider = v!),
                        activeColor: Colors.teal.shade700,
                        contentPadding: EdgeInsets.zero,
                      ),
                    ),
                    Expanded(
                      child: RadioListTile<String>(
                        title: const Text('Sinch Conversational', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600)),
                        subtitle: const Text('Use Sinch as proxy', style: TextStyle(fontSize: 11)),
                        value: 'sinch',
                        groupValue: _provider,
                        onChanged: (v) => setState(() => _provider = v!),
                        activeColor: Colors.teal.shade700,
                        contentPadding: EdgeInsets.zero,
                      ),
                    ),
                  ]),
                ],
              ),
            ),
            const SizedBox(height: 12),

            // ── Dynamic Provider Forms ───────────────────────────────────────
            if (_provider == 'meta') _buildMetaForm() else _buildSinchForm(),

            const SizedBox(height: 32),
            if (_isLoading)
              const Center(child: CircularProgressIndicator())
            else
              Row(
                children: [
                  Expanded(
                    child: OutlinedButton.icon(
                      onPressed: _testConnection,
                      icon: const Icon(Icons.cell_tower),
                      label: const Text('Test Connection'),
                      style: OutlinedButton.styleFrom(
                        padding: const EdgeInsets.symmetric(vertical: 16),
                        foregroundColor: Colors.teal.shade700,
                        side: BorderSide(color: Colors.teal.shade700),
                      ),
                    ),
                  ),
                  const SizedBox(width: 16),
                  Expanded(
                    child: ElevatedButton.icon(
                      onPressed: _saveConfig,
                      icon: const Icon(Icons.save),
                      label: const Text('Save Configuration'),
                      style: ElevatedButton.styleFrom(
                        padding: const EdgeInsets.symmetric(vertical: 16),
                        backgroundColor: Colors.teal.shade700,
                        foregroundColor: Colors.white,
                      ),
                    ),
                  ),
                ],
              ),
            const SizedBox(height: 30),
          ],
        ),
      ),
    );
  }

  Widget _buildMetaForm() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        _Section('Meta Application Properties'),
        _Field(ctrl: _metaWabaIdCtrl, label: 'WhatsApp Business Account ID',
            hint: 'E.g., 100234567890123', icon: Icons.business),
        const SizedBox(height: 12),
        _Field(ctrl: _metaPhoneIdCtrl, label: 'Phone Number ID',
            hint: 'E.g., 109876543210987', icon: Icons.phone_android),
        const SizedBox(height: 12),
        _Field(ctrl: _metaApiVersionCtrl, label: 'Meta API Version',
            hint: 'v18.0', icon: Icons.merge_type),
        const SizedBox(height: 12),
        TextFormField(
          controller: _metaTokenCtrl,
          obscureText: !_showMetaToken,
          style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
          decoration: InputDecoration(
            labelText: 'Permanent System User Token',
            hintText: 'EAAG...',
            prefixIcon: const Icon(Icons.vpn_key_outlined, size: 18),
            suffixIcon: IconButton(
              icon: Icon(_showMetaToken ? Icons.visibility_off : Icons.visibility, size: 18),
              onPressed: () => setState(() => _showMetaToken = !_showMetaToken),
            ),
          ),
        ),

        _Section('Webhooks'),
        _Field(ctrl: _metaWebhookUrlCtrl, label: 'Your Inbound Webhook URL',
            hint: 'https://campaigns.nbfc.com/callbacks/meta/whatsapp', icon: Icons.sync_alt),
        const SizedBox(height: 6),
        Text('Configure this exact URL inside the Meta App settings dashboard.',
            style: TextStyle(fontSize: 11, color: Colors.grey.shade500)),
      ],
    );
  }

  Widget _buildSinchForm() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        _Section('Sinch API Config'),
        _Field(ctrl: _sinchTokenUrlCtrl, label: 'Token Generation URL',
            hint: 'https://auth.sinch.com/oauth2/token', icon: Icons.security_outlined),
        const SizedBox(height: 12),
        _Field(ctrl: _sinchSendUrlCtrl, label: 'Conversational API Base URL',
            hint: '...', icon: Icons.send_outlined),
        const SizedBox(height: 12),
        _Field(ctrl: _sinchAppIdCtrl, label: 'App ID',
            hint: 'Identifier from Sinch console', icon: Icons.app_blocking_outlined),
        const SizedBox(height: 12),
        TextFormField(
          controller: _sinchSecretCtrl,
          obscureText: !_showSinchSecret,
          style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
          decoration: InputDecoration(
            labelText: 'App Secret',
            prefixIcon: const Icon(Icons.vpn_key_outlined, size: 18),
            suffixIcon: IconButton(
              icon: Icon(_showSinchSecret ? Icons.visibility_off : Icons.visibility, size: 18),
              onPressed: () => setState(() => _showSinchSecret = !_showSinchSecret),
            ),
          ),
        ),

        _Section('Reverse Feeds'),
        _Field(ctrl: _sinchWebhookUrlCtrl, label: 'Reverse Feeds / Delivery URL',
            hint: 'https://campaigns.nbfc.com/callbacks/sinch/whatsapp', icon: Icons.call_received),
        const SizedBox(height: 6),
        Text('Delivery receipts and inbound messages will arrive here.',
            style: TextStyle(fontSize: 11, color: Colors.grey.shade500)),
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
