// ignore_for_file: deprecated_member_use

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../models/campaign_model.dart';
import '../services/api_service.dart';
import '../theme/app_theme.dart';

/// Admin screen for viewing and configuring the active customer data-source adapter.
///
/// **Tabs:**
/// 1. Status — live connection check, record count, last-checked time
/// 2. Adapter Setup — choose adapter type, enter connection details
/// 3. Column Mapping — map logical field names to physical columns
///
/// Changes made here generate an `application.yml` snippet the operator can
/// copy-paste to the server, plus a "Test Connection" button that hits the
/// backend's live connectivity endpoint.
class AdminDataSourceScreen extends StatefulWidget {
  const AdminDataSourceScreen({super.key});

  @override
  State<AdminDataSourceScreen> createState() => _AdminDataSourceScreenState();
}

class _AdminDataSourceScreenState extends State<AdminDataSourceScreen>
    with SingleTickerProviderStateMixin {
  late TabController _tabs;
  DataSourceStatus? _status;
  bool _loading = true;
  String? _error;

  // ── Adapter Setup state ──────────────────────────────────────────────────
  String _adapterType = 'mock';
  final _jdbcUrlCtrl = TextEditingController();
  final _usernameCtrl = TextEditingController();
  final _passwordCtrl = TextEditingController();
  final _tableNameCtrl = TextEditingController(text: 'loan_accounts');
  final _mongoUriCtrl = TextEditingController();
  final _mongoDatabaseCtrl = TextEditingController(text: 'lms');
  final _mongoCollectionCtrl = TextEditingController(text: 'customers');
  final _pageSizeCtrl = TextEditingController(text: '10000');
  bool _showPassword = false;

  // ── Column mapping state ─────────────────────────────────────────────────
  late Map<String, TextEditingController> _mappingCtrl;

  static const _logicalFields = [
    'customerId', 'mobile', 'email', 'activeLoanId', 'emiAmount',
    'nextDueDate', 'outstandingAmount', 'currentDpd',
    'smsConsent', 'whatsappConsent', 'emailConsent', 'pushConsent', 'ivrConsent',
    'isDnd', 'riskGrade', 'branchCode', 'productType', 'loanStatus', 'geography',
  ];

  static const _defaultMappings = <String, String>{
    'customerId': 'customer_id', 'mobile': 'mobile', 'email': 'email',
    'activeLoanId': 'active_loan_id', 'emiAmount': 'emi_amount',
    'nextDueDate': 'next_due_date', 'outstandingAmount': 'outstanding_amount',
    'currentDpd': 'current_dpd', 'smsConsent': 'sms_consent',
    'whatsappConsent': 'wa_consent', 'emailConsent': 'email_consent',
    'pushConsent': 'push_consent', 'ivrConsent': 'ivr_consent',
    'isDnd': 'is_dnd', 'riskGrade': 'risk_grade', 'branchCode': 'branch_code',
    'productType': 'product_type', 'loanStatus': 'loan_status', 'geography': 'geography',
  };

  @override
  void initState() {
    super.initState();
    _tabs = TabController(length: 3, vsync: this);
    _mappingCtrl = {
      for (final f in _logicalFields)
        f: TextEditingController(text: _defaultMappings[f] ?? f)
    };
    _load();
  }

  @override
  void dispose() {
    _tabs.dispose();
    _jdbcUrlCtrl.dispose(); _usernameCtrl.dispose(); _passwordCtrl.dispose();
    _tableNameCtrl.dispose(); _mongoUriCtrl.dispose(); _mongoDatabaseCtrl.dispose();
    _mongoCollectionCtrl.dispose(); _pageSizeCtrl.dispose();
    for (final c in _mappingCtrl.values) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> _load() async {
    setState(() { _loading = true; _error = null; });
    try {
      final api = context.read<ApiService>();
      final s = await api.getDataSourceStatus();
      if (!mounted) return;
      setState(() {
        _status = s;
        _loading = false;
        // Pre-fill form from status
        _adapterType = s.adapterType;
        final cfg = s.config;
        if (cfg != null) {
          if (cfg['jdbc_url_masked'] != null) {/* masked — don't fill */}
          if (cfg['table_name'] != null) _tableNameCtrl.text = cfg['table_name'];
          if (cfg['database'] != null) _mongoDatabaseCtrl.text = cfg['database'];
          if (cfg['collection'] != null) _mongoCollectionCtrl.text = cfg['collection'];
          if (cfg['page_size'] != null) _pageSizeCtrl.text = cfg['page_size'].toString();
          final mappings = cfg['column_mappings'];
          if (mappings is Map) {
            mappings.forEach((k, v) {
              if (_mappingCtrl.containsKey(k)) {
                _mappingCtrl[k]!.text = v?.toString() ?? '';
              }
            });
          }
        }
      });
    } catch (e) {
      if (mounted) setState(() { _error = e.toString(); _loading = false; });
    }
  }

  // ── YAML snippet generator ───────────────────────────────────────────────

  String _buildYamlSnippet() {
    final buf = StringBuffer();
    buf.writeln('customer-segment:');
    buf.writeln('  adapter: $_adapterType');
    buf.writeln('  page-size: ${_pageSizeCtrl.text.trim().isEmpty ? 10000 : _pageSizeCtrl.text.trim()}');
    buf.writeln('  source:');

    if (_adapterType != 'mongodb' && _adapterType != 'mock' && _adapterType != 'cassandra') {
      buf.writeln('    jdbc-url: ${_jdbcUrlCtrl.text.trim().isEmpty ? '<PASTE_JDBC_URL>' : _jdbcUrlCtrl.text.trim()}');
      buf.writeln('    username: ${_usernameCtrl.text.trim().isEmpty ? '<USERNAME>' : _usernameCtrl.text.trim()}');
      buf.writeln('    password: <REDACTED>');
      buf.writeln('    driver-class-name: ${_driverClassName()}');
      buf.writeln('    table-name: ${_tableNameCtrl.text.trim()}');
    }
    if (_adapterType == 'mongodb') {
      buf.writeln('    mongo-uri: ${_mongoUriCtrl.text.trim().isEmpty ? '<MONGODB_URI>' : _mongoUriCtrl.text.trim()}');
      buf.writeln('    mongo-database: ${_mongoDatabaseCtrl.text.trim()}');
      buf.writeln('    mongo-collection: ${_mongoCollectionCtrl.text.trim()}');
    }
    buf.writeln('    column-mappings:');
    for (final field in _logicalFields) {
      final col = _mappingCtrl[field]!.text.trim();
      buf.writeln('      $field: $col');
    }
    return buf.toString();
  }

  String _driverClassName() {
    switch (_adapterType) {
      case 'mysql': return 'com.mysql.cj.jdbc.Driver';
      case 'oracle': return 'oracle.jdbc.OracleDriver';
      default: return 'org.postgresql.Driver';
    }
  }

  String _jdbcUrlPlaceholder() {
    switch (_adapterType) {
      case 'mysql': return 'jdbc:mysql://host:3306/lms_db';
      case 'oracle': return 'jdbc:oracle:thin:@//host:1521/ORCL';
      default: return 'jdbc:postgresql://host:5432/lms_db';
    }
  }

  void _showYamlDialog() {
    final yaml = _buildYamlSnippet();
    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('application.yml Snippet'),
        content: SingleChildScrollView(
          child: SelectableText(
            yaml,
            style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx),
            child: const Text('Close'),
          ),
        ],
      ),
    );
  }

  void _resetMappings() {
    setState(() {
      for (final f in _logicalFields) {
        _mappingCtrl[f]!.text = _defaultMappings[f] ?? f;
      }
    });
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Column mappings reset to defaults')),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Data Source Configuration'),
        actions: [
          IconButton(
            icon: const Icon(Icons.refresh),
            tooltip: 'Test connection',
            onPressed: _load,
          ),
          IconButton(
            icon: const Icon(Icons.code),
            tooltip: 'Generate YAML snippet',
            onPressed: _showYamlDialog,
          ),
        ],
        bottom: TabBar(
          controller: _tabs,
          tabs: const [
            Tab(icon: Icon(Icons.monitor_heart_outlined), text: 'Status'),
            Tab(icon: Icon(Icons.settings_input_component_outlined), text: 'Setup'),
            Tab(icon: Icon(Icons.table_chart_outlined), text: 'Mappings'),
          ],
        ),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : TabBarView(
              controller: _tabs,
              children: [
                _StatusTab(status: _status, error: _error, onRetry: _load),
                _SetupTab(
                  adapterType: _adapterType,
                  onAdapterChanged: (v) => setState(() => _adapterType = v),
                  jdbcUrlCtrl: _jdbcUrlCtrl,
                  usernameCtrl: _usernameCtrl,
                  passwordCtrl: _passwordCtrl,
                  showPassword: _showPassword,
                  onTogglePassword: () => setState(() => _showPassword = !_showPassword),
                  tableNameCtrl: _tableNameCtrl,
                  mongoUriCtrl: _mongoUriCtrl,
                  mongoDatabaseCtrl: _mongoDatabaseCtrl,
                  mongoCollectionCtrl: _mongoCollectionCtrl,
                  pageSizeCtrl: _pageSizeCtrl,
                  jdbcPlaceholder: _jdbcUrlPlaceholder(),
                  onGenerateYaml: _showYamlDialog,
                ),
                _MappingsTab(
                  logicalFields: _logicalFields,
                  controllers: _mappingCtrl,
                  onReset: _resetMappings,
                  onGenerateYaml: _showYamlDialog,
                ),
              ],
            ),
    );
  }
}

// ── Tab 1: Status ─────────────────────────────────────────────────────────────

class _StatusTab extends StatelessWidget {
  final DataSourceStatus? status;
  final String? error;
  final VoidCallback onRetry;
  const _StatusTab({this.status, this.error, required this.onRetry});

  @override
  Widget build(BuildContext context) {
    if (error != null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            const Icon(Icons.cloud_off_outlined, size: 64, color: Colors.red),
            const SizedBox(height: 16),
            const Text('Cannot reach server',
                style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600)),
            const SizedBox(height: 8),
            Text(error!, textAlign: TextAlign.center,
                style: TextStyle(fontSize: 12, color: Colors.grey.shade600)),
            const SizedBox(height: 20),
            ElevatedButton.icon(
              onPressed: onRetry,
              icon: const Icon(Icons.refresh),
              label: const Text('Retry'),
            ),
          ]),
        ),
      );
    }
    if (status == null) return const SizedBox.shrink();

    final s = status!;
    final ok = s.connected;
    final color = ok ? Colors.green : Colors.red;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        // Hero status card
        Card(
          elevation: 0,
          color: ok ? Colors.green.shade50 : Colors.red.shade50,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(12),
            side: BorderSide(color: color.shade200),
          ),
          child: Padding(
            padding: const EdgeInsets.all(20),
            child: Row(children: [
              Container(
                width: 60, height: 60,
                decoration: BoxDecoration(
                  color: color.shade100, shape: BoxShape.circle,
                ),
                child: Icon(ok ? Icons.cloud_done : Icons.cloud_off,
                    color: color.shade700, size: 30),
              ),
              const SizedBox(width: 16),
              Expanded(child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(s.adapterType.toUpperCase(),
                      style: TextStyle(fontSize: 20, fontWeight: FontWeight.w800,
                          color: color.shade800)),
                  Text(ok ? '● Connected' : '● Disconnected',
                      style: TextStyle(color: color.shade700, fontSize: 13)),
                  if (ok)
                    Text('~${_fmt(s.estimatedTotalRecords)} eligible records',
                        style: TextStyle(
                            color: Colors.green.shade700,
                            fontWeight: FontWeight.w600,
                            fontSize: 12)),
                ],
              )),
            ]),
          ),
        ),

        if (s.connectionError != null) ...[
          const SizedBox(height: 12),
          _InfoBox(text: s.connectionError!, color: Colors.red),
        ],

        const SizedBox(height: 16),
        _InfoRow('Last checked', _fmtDate(s.lastChecked)),
        _InfoRow('Adapter', s.adapterType),
        if (s.config != null) ...[
          _InfoRow('Page size', s.config!['page_size']?.toString() ?? '—'),
          if (s.config!['table_name'] != null)
            _InfoRow('Table', s.config!['table_name'].toString()),
          if (s.config!['database'] != null)
            _InfoRow('Database', s.config!['database'].toString()),
          if (s.config!['collection'] != null)
            _InfoRow('Collection', s.config!['collection'].toString()),
          if (s.config!['jdbc_url_masked'] != null)
            _InfoRow('JDBC URL', s.config!['jdbc_url_masked'].toString()),
        ],

        const SizedBox(height: 20),
        OutlinedButton.icon(
          onPressed: onRetry,
          icon: const Icon(Icons.cable_outlined),
          label: const Text('Test Connection'),
        ),
      ],
    );
  }

  String _fmt(int n) {
    if (n >= 1000000) return '${(n / 1000000).toStringAsFixed(1)}M';
    if (n >= 1000) return '${(n / 1000).toStringAsFixed(1)}K';
    return n.toString();
  }

  String _fmtDate(String? iso) {
    if (iso == null) return '—';
    try {
      final dt = DateTime.parse(iso).toLocal();
      return '${dt.hour.toString().padLeft(2, '0')}:${dt.minute.toString().padLeft(2, '0')} '
          '${dt.day}/${dt.month}/${dt.year}';
    } catch (_) { return iso; }
  }
}

// ── Tab 2: Adapter Setup ──────────────────────────────────────────────────────

class _SetupTab extends StatelessWidget {
  final String adapterType;
  final ValueChanged<String> onAdapterChanged;
  final TextEditingController jdbcUrlCtrl, usernameCtrl, passwordCtrl,
      tableNameCtrl, mongoUriCtrl, mongoDatabaseCtrl, mongoCollectionCtrl,
      pageSizeCtrl;
  final bool showPassword;
  final VoidCallback onTogglePassword;
  final String jdbcPlaceholder;
  final VoidCallback onGenerateYaml;

  const _SetupTab({
    required this.adapterType,
    required this.onAdapterChanged,
    required this.jdbcUrlCtrl,
    required this.usernameCtrl,
    required this.passwordCtrl,
    required this.showPassword,
    required this.onTogglePassword,
    required this.tableNameCtrl,
    required this.mongoUriCtrl,
    required this.mongoDatabaseCtrl,
    required this.mongoCollectionCtrl,
    required this.pageSizeCtrl,
    required this.jdbcPlaceholder,
    required this.onGenerateYaml,
  });

  static const _adapters = [
    ('mock', Icons.memory, 'Mock (in-memory)', 'For local development only'),
    ('postgresql', Icons.storage, 'PostgreSQL', 'Production SQL source'),
    ('mysql', Icons.storage, 'MySQL', 'Production SQL source'),
    ('oracle', Icons.storage, 'Oracle', 'Production SQL source'),
    ('mongodb', Icons.account_tree_outlined, 'MongoDB', 'Document source'),
    ('cassandra', Icons.grain, 'Cassandra', 'Wide-column source'),
  ];

  @override
  Widget build(BuildContext context) {
    final isJdbc = adapterType == 'postgresql' || adapterType == 'mysql' || adapterType == 'oracle';
    final isMongo = adapterType == 'mongodb';
    final isMock = adapterType == 'mock';

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [

        // ── Adapter type selection ──────────────────────────────────────
        const _Label('Active Adapter'),
        const SizedBox(height: 8),
        ..._adapters.map((rec) {
          final (value, icon, label, desc) = rec;
          final selected = adapterType == value;
          return AnimatedContainer(
            duration: const Duration(milliseconds: 150),
            margin: const EdgeInsets.only(bottom: 8),
            decoration: BoxDecoration(
              color: selected ? AppTheme.primaryColor.withValues(alpha: 0.06) : Colors.transparent,
              borderRadius: BorderRadius.circular(10),
              border: Border.all(
                color: selected ? AppTheme.primaryColor : Colors.grey.shade200,
                width: selected ? 2 : 1,
              ),
            ),
            child: RadioListTile<String>(
              value: value,
              groupValue: adapterType,
              onChanged: (v) { if (v != null) onAdapterChanged(v); },
              title: Row(children: [
                Icon(icon, size: 18, color: selected ? AppTheme.primaryColor : Colors.grey),
                const SizedBox(width: 8),
                Text(label, style: TextStyle(
                    fontWeight: FontWeight.w600,
                    color: selected ? AppTheme.primaryColor : null)),
              ]),
              subtitle: Text(desc, style: const TextStyle(fontSize: 11)),
              activeColor: AppTheme.primaryColor,
              contentPadding: const EdgeInsets.symmetric(horizontal: 8),
            ),
          );
        }),

        if (!isMock) ...[
          const SizedBox(height: 20),

          // ── JDBC fields ──────────────────────────────────────────────
          if (isJdbc) ...[
            const _Label('Connection Details'),
            const SizedBox(height: 10),
            _Field(
              ctrl: jdbcUrlCtrl,
              label: 'JDBC URL',
              hint: jdbcPlaceholder,
              icon: Icons.link,
            ),
            const SizedBox(height: 12),
            _Field(ctrl: usernameCtrl, label: 'Username', hint: 'lms_user', icon: Icons.person_outline),
            const SizedBox(height: 12),
            _PasswordField(ctrl: passwordCtrl, showPassword: showPassword, onToggle: onTogglePassword),
            const SizedBox(height: 12),
            _Field(ctrl: tableNameCtrl, label: 'Table Name', hint: 'loan_accounts', icon: Icons.table_rows_outlined),
          ],

          // ── MongoDB fields ────────────────────────────────────────────
          if (isMongo) ...[
            const _Label('MongoDB Connection'),
            const SizedBox(height: 10),
            _Field(ctrl: mongoUriCtrl, label: 'MongoDB URI', hint: 'mongodb://host:27017', icon: Icons.link),
            const SizedBox(height: 12),
            _Field(ctrl: mongoDatabaseCtrl, label: 'Database', hint: 'lms', icon: Icons.schema_outlined),
            const SizedBox(height: 12),
            _Field(ctrl: mongoCollectionCtrl, label: 'Collection', hint: 'customers', icon: Icons.folder_outlined),
          ],

          const SizedBox(height: 12),
          _Field(ctrl: pageSizeCtrl, label: 'Page Size (records per batch)', hint: '10000',
              icon: Icons.batch_prediction_outlined, keyboardType: TextInputType.number),
        ],

        if (isMock) ...[
          const SizedBox(height: 20),
          Container(
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: Colors.blue.shade50,
              borderRadius: BorderRadius.circular(10),
              border: Border.all(color: Colors.blue.shade200),
            ),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Row(children: [
                Icon(Icons.info_outline, color: Colors.blue.shade700, size: 18),
                const SizedBox(width: 8),
                Text('Mock Adapter Active',
                    style: TextStyle(fontWeight: FontWeight.w700, color: Colors.blue.shade800)),
              ]),
              const SizedBox(height: 6),
              Text(
                'The mock adapter uses 50 in-memory customer records for local development. '
                'No connection details are needed.\n\n'
                'Switch to postgresql, mysql, oracle, or mongodb for production use.',
                style: TextStyle(color: Colors.blue.shade700, fontSize: 12),
              ),
            ]),
          ),
        ],

        const SizedBox(height: 28),
        ElevatedButton.icon(
          onPressed: onGenerateYaml,
          icon: const Icon(Icons.file_copy_outlined),
          label: const Text('Generate application.yml Snippet'),
          style: ElevatedButton.styleFrom(
            minimumSize: const Size.fromHeight(48),
            backgroundColor: AppTheme.primaryColor,
            foregroundColor: Colors.white,
          ),
        ),
        const SizedBox(height: 10),
        Text(
          'Copy the generated YAML snippet into your application.yml on the server '
          'and restart the orchestrator service to apply changes.',
          textAlign: TextAlign.center,
          style: TextStyle(fontSize: 11, color: Colors.grey.shade500),
        ),
      ],
    );
  }
}

// ── Tab 3: Column Mappings ────────────────────────────────────────────────────

class _MappingsTab extends StatelessWidget {
  final List<String> logicalFields;
  final Map<String, TextEditingController> controllers;
  final VoidCallback onReset;
  final VoidCallback onGenerateYaml;

  const _MappingsTab({
    required this.logicalFields,
    required this.controllers,
    required this.onReset,
    required this.onGenerateYaml,
  });

  static const _groupLabels = <String, String>{
    'customerId': 'Identity',
    'emiAmount': 'Loan Details',
    'smsConsent': 'Consent Flags',
    'isDnd': 'DND',
    'riskGrade': 'Segment Attributes',
  };

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Container(
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
            color: Colors.amber.shade50,
            borderRadius: BorderRadius.circular(8),
            border: Border.all(color: Colors.amber.shade200),
          ),
          child: Row(children: [
            Icon(Icons.swap_horiz, color: Colors.amber.shade800, size: 18),
            const SizedBox(width: 8),
            Expanded(child: Text(
              'Map each logical field name to the actual column/field name in your source database.',
              style: TextStyle(fontSize: 12, color: Colors.amber.shade900),
            )),
          ]),
        ),
        const SizedBox(height: 16),

        ...logicalFields.map((field) {
          final groupLabel = _groupLabels[field];
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (groupLabel != null) ...[
                const SizedBox(height: 12),
                Text(groupLabel.toUpperCase(),
                    style: TextStyle(fontSize: 10, fontWeight: FontWeight.w700,
                        letterSpacing: 0.8, color: Colors.grey.shade500)),
                const SizedBox(height: 8),
              ],
              Row(
                children: [
                  Expanded(
                    flex: 4,
                    child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                      Text(field, style: const TextStyle(
                          fontSize: 12, fontWeight: FontWeight.w600, fontFamily: 'monospace')),
                      Text('logical', style: TextStyle(fontSize: 10, color: Colors.grey.shade400)),
                    ]),
                  ),
                  const Padding(
                    padding: EdgeInsets.symmetric(horizontal: 8),
                    child: Icon(Icons.arrow_forward, size: 14, color: Colors.grey),
                  ),
                  Expanded(
                    flex: 5,
                    child: TextFormField(
                      controller: controllers[field],
                      style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
                      decoration: InputDecoration(
                        isDense: true,
                        contentPadding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(6),
                          borderSide: BorderSide(color: Colors.grey.shade300),
                        ),
                        enabledBorder: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(6),
                          borderSide: BorderSide(color: Colors.grey.shade300),
                        ),
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
            ],
          );
        }),

        const SizedBox(height: 16),
        Row(children: [
          Expanded(
            child: OutlinedButton.icon(
              onPressed: onReset,
              icon: const Icon(Icons.restart_alt),
              label: const Text('Reset to Defaults'),
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: ElevatedButton.icon(
              onPressed: onGenerateYaml,
              icon: const Icon(Icons.file_copy_outlined),
              label: const Text('Generate YAML'),
              style: ElevatedButton.styleFrom(
                backgroundColor: AppTheme.primaryColor,
                foregroundColor: Colors.white,
              ),
            ),
          ),
        ]),
        const SizedBox(height: 30),
      ],
    );
  }
}

// ── Shared sub-widgets ────────────────────────────────────────────────────────

class _Label extends StatelessWidget {
  final String text;
  const _Label(this.text);
  @override
  Widget build(BuildContext context) => Text(text,
      style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700,
          color: Colors.grey.shade700));
}

class _Field extends StatelessWidget {
  final TextEditingController ctrl;
  final String label, hint;
  final IconData icon;
  final TextInputType keyboardType;

  const _Field({
    required this.ctrl, required this.label, required this.hint,
    required this.icon, this.keyboardType = TextInputType.text,
  });

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: ctrl,
      keyboardType: keyboardType,
      style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
      decoration: InputDecoration(
        labelText: label,
        hintText: hint,
        prefixIcon: Icon(icon, size: 18),
      ),
    );
  }
}

class _PasswordField extends StatelessWidget {
  final TextEditingController ctrl;
  final bool showPassword;
  final VoidCallback onToggle;
  const _PasswordField({required this.ctrl, required this.showPassword, required this.onToggle});

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: ctrl,
      obscureText: !showPassword,
      style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
      decoration: InputDecoration(
        labelText: 'Password',
        prefixIcon: const Icon(Icons.lock_outline, size: 18),
        suffixIcon: IconButton(
          icon: Icon(showPassword ? Icons.visibility_off : Icons.visibility, size: 18),
          onPressed: onToggle,
        ),
      ),
    );
  }
}

class _InfoRow extends StatelessWidget {
  final String label, value;
  const _InfoRow(this.label, this.value);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Row(children: [
        SizedBox(width: 120, child: Text(label,
            style: TextStyle(fontSize: 12, color: Colors.grey.shade600))),
        Expanded(child: Text(value,
            style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600,
                fontFamily: 'monospace'))),
      ]),
    );
  }
}

class _InfoBox extends StatelessWidget {
  final String text;
  final MaterialColor color;
  const _InfoBox({required this.text, required this.color});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: color.shade50,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: color.shade200),
      ),
      child: Text(text,
          style: TextStyle(color: color.shade700, fontSize: 12, fontFamily: 'monospace')),
    );
  }
}
