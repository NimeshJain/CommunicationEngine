import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// IVR (Interactive Voice Response) / Outbound dialler configuration screen.
///
/// Lets the operator configure:
/// - Dialler service URL (the telephony API endpoint)
/// - Caller ID / DID (the number displayed to the customer)
/// - Max concurrent calls / concurrency limit
/// - Retry policy (max attempts, interval between attempts)
/// - Call window (earliest and latest time to place calls)
/// - Answer timeout and call duration limit
/// - IVR script / campaign code mapping
///
/// Like the data source screen, this generates a `application.yml` snippet
/// since the mobile app is read-only from a server config perspective.
class IvrConfigScreen extends StatefulWidget {
  const IvrConfigScreen({super.key});

  @override
  State<IvrConfigScreen> createState() => _IvrConfigScreenState();
}

class _IvrConfigScreenState extends State<IvrConfigScreen> {
  final _formKey = GlobalKey<FormState>();

  // ── Connection ────────────────────────────────────────────────────────────
  final _diallerUrlCtrl = TextEditingController(
      text: 'https://dialler.internal/api/v2/calls');
  final _apiKeyCtrl = TextEditingController();
  final _callerIdCtrl = TextEditingController(text: '1800XXXXXX');
  bool _showApiKey = false;

  // ── Call scheduling window ────────────────────────────────────────────────
  TimeOfDay _callWindowStart = const TimeOfDay(hour: 9, minute: 0);
  TimeOfDay _callWindowEnd = const TimeOfDay(hour: 20, minute: 0);

  // ── Capacity & retry ─────────────────────────────────────────────────────
  final _maxConcurrentCtrl = TextEditingController(text: '500');
  final _maxCallsPerHourCtrl = TextEditingController(text: '10000');
  int _retryAttempts = 2;
  int _retryIntervalMinutes = 30;
  int _answerTimeoutSeconds = 30;
  int _maxCallDurationSeconds = 120;

  // ── Script mapping ────────────────────────────────────────────────────────
  // Maps touchpoint code → IVR script/campaign code
  final Map<String, TextEditingController> _scriptMap = {
    'EMI_REMINDER_7D': TextEditingController(text: 'SCRIPT_EMI_REMIND_7D'),
    'EMI_REMINDER_3D': TextEditingController(text: 'SCRIPT_EMI_REMIND_3D'),
    'EMI_REMINDER_1D': TextEditingController(text: 'SCRIPT_EMI_REMIND_1D'),
    'EMI_DUE_TODAY':   TextEditingController(text: 'SCRIPT_EMI_DUE_TODAY'),
    'PAYMENT_FAILED':  TextEditingController(text: 'SCRIPT_PAYMENT_FAILED'),
    'OVERDUE_1_7DPD':  TextEditingController(text: 'SCRIPT_OVERDUE_1_7'),
    'OVERDUE_8_30DPD': TextEditingController(text: 'SCRIPT_OVERDUE_8_30'),
    'NPA_CLASSIFICATION': TextEditingController(text: 'SCRIPT_NPA_CLASSIFY'),
  };

  @override
  void dispose() {
    _diallerUrlCtrl.dispose();
    _apiKeyCtrl.dispose();
    _callerIdCtrl.dispose();
    _maxConcurrentCtrl.dispose();
    _maxCallsPerHourCtrl.dispose();
    for (final c in _scriptMap.values) {
      c.dispose();
    }
    super.dispose();
  }

  void _showYamlDialog() {
    final start = '${_callWindowStart.hour.toString().padLeft(2, '0')}:${_callWindowStart.minute.toString().padLeft(2, '0')}';
    final end = '${_callWindowEnd.hour.toString().padLeft(2, '0')}:${_callWindowEnd.minute.toString().padLeft(2, '0')}';

    final buf = StringBuffer()
      ..writeln('# -- IVR / Dialler Configuration --')
      ..writeln('ivr:')
      ..writeln('  dialler-url: ${_diallerUrlCtrl.text.trim()}')
      ..writeln('  api-key: <REDACTED>')
      ..writeln('  caller-id: ${_callerIdCtrl.text.trim()}')
      ..writeln('  max-concurrent-calls: ${_maxConcurrentCtrl.text.trim()}')
      ..writeln('  max-calls-per-hour: ${_maxCallsPerHourCtrl.text.trim()}')
      ..writeln('  call-window:')
      ..writeln('    start: "$start"')
      ..writeln('    end: "$end"')
      ..writeln('  retry:')
      ..writeln('    max-attempts: $_retryAttempts')
      ..writeln('    interval-minutes: $_retryIntervalMinutes')
      ..writeln('  answer-timeout-seconds: $_answerTimeoutSeconds')
      ..writeln('  max-call-duration-seconds: $_maxCallDurationSeconds')
      ..writeln('  script-mappings:');
    for (final e in _scriptMap.entries) {
      buf.writeln('    ${e.key}: ${e.value.text.trim()}');
    }

    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('application.yml — IVR Section'),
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

  Future<void> _pickTime(bool isStart) async {
    final initial = isStart ? _callWindowStart : _callWindowEnd;
    final picked = await showTimePicker(context: context, initialTime: initial);
    if (picked != null && mounted) {
      setState(() {
        if (isStart) {
          _callWindowStart = picked;
        } else {
          _callWindowEnd = picked;
        }
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('IVR Configuration'),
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
                color: Colors.green.shade50,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: Colors.green.shade200),
              ),
              child: Row(children: [
                Icon(Icons.phone_in_talk_outlined, color: Colors.green.shade700),
                const SizedBox(width: 10),
                Expanded(child: Text(
                  'Configure your outbound IVR dialler. These settings are applied '
                  'when channel = IVR is selected in a campaign. The IVR engine only '
                  'contacts customers whose ivrConsent = true and who are not DND.',
                  style: TextStyle(fontSize: 12, color: Colors.green.shade800),
                )),
              ]),
            ),

            // ── Dialler Connection ─────────────────────────────────────────
            const _Section('Dialler Service'),
            _Field(ctrl: _diallerUrlCtrl, label: 'Dialler API URL',
                hint: 'https://dialler.internal/api/v2/calls', icon: Icons.link),
            const SizedBox(height: 12),
            TextFormField(
              controller: _apiKeyCtrl,
              obscureText: !_showApiKey,
              style: const TextStyle(fontFamily: 'monospace', fontSize: 13),
              decoration: InputDecoration(
                labelText: 'API Key / Bearer Token',
                hintText: 'Bearer eyJ...',
                prefixIcon: const Icon(Icons.vpn_key_outlined, size: 18),
                suffixIcon: IconButton(
                  icon: Icon(_showApiKey ? Icons.visibility_off : Icons.visibility, size: 18),
                  onPressed: () => setState(() => _showApiKey = !_showApiKey),
                ),
              ),
            ),
            const SizedBox(height: 12),
            _Field(ctrl: _callerIdCtrl, label: 'Caller ID / DID Number',
                hint: '1800XXXXXX', icon: Icons.phone_outlined),

            // ── Call Window ────────────────────────────────────────────────
            const _Section('Call Window'),
            Row(children: [
              Expanded(
                child: _TimePicker(
                  label: 'Earliest Call Time',
                  time: _callWindowStart,
                  onTap: () => _pickTime(true),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: _TimePicker(
                  label: 'Latest Call Time',
                  time: _callWindowEnd,
                  onTap: () => _pickTime(false),
                ),
              ),
            ]),
            const SizedBox(height: 6),
            Text(
              'Calls will only be placed between these hours in the customer\'s local time zone.',
              style: TextStyle(fontSize: 11, color: Colors.grey.shade500),
            ),

            // ── Capacity ──────────────────────────────────────────────────
            const _Section('Capacity'),
            Row(children: [
              Expanded(
                child: TextFormField(
                  controller: _maxConcurrentCtrl,
                  keyboardType: TextInputType.number,
                  inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                  decoration: const InputDecoration(
                    labelText: 'Max Concurrent Calls',
                    prefixIcon: Icon(Icons.people_outline, size: 18),
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: TextFormField(
                  controller: _maxCallsPerHourCtrl,
                  keyboardType: TextInputType.number,
                  inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                  decoration: const InputDecoration(
                    labelText: 'Max Calls / Hour',
                    prefixIcon: Icon(Icons.speed, size: 18),
                  ),
                ),
              ),
            ]),

            // ── Retry Policy ──────────────────────────────────────────────
            const _Section('Retry Policy'),
            _SliderRow(
              label: 'Max Retry Attempts: $_retryAttempts',
              value: _retryAttempts.toDouble(),
              min: 0, max: 5, divisions: 5,
              onChanged: (v) => setState(() => _retryAttempts = v.toInt()),
            ),
            _SliderRow(
              label: 'Retry Interval: $_retryIntervalMinutes min',
              value: _retryIntervalMinutes.toDouble(),
              min: 15, max: 120, divisions: 7,
              onChanged: (v) => setState(() => _retryIntervalMinutes = v.toInt()),
            ),

            // ── Timeouts ──────────────────────────────────────────────────
            const _Section('Call Timeouts'),
            _SliderRow(
              label: 'Answer Timeout: ${_answerTimeoutSeconds}s',
              value: _answerTimeoutSeconds.toDouble(),
              min: 10, max: 60, divisions: 10,
              onChanged: (v) => setState(() => _answerTimeoutSeconds = v.toInt()),
            ),
            _SliderRow(
              label: 'Max Call Duration: ${_maxCallDurationSeconds}s',
              value: _maxCallDurationSeconds.toDouble(),
              min: 30, max: 300, divisions: 9,
              onChanged: (v) => setState(() => _maxCallDurationSeconds = v.toInt()),
            ),

            // ── Script Mappings ───────────────────────────────────────────
            const _Section('IVR Script Mappings'),
            Container(
              padding: const EdgeInsets.all(10),
              decoration: BoxDecoration(
                color: Colors.amber.shade50,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: Colors.amber.shade200),
              ),
              child: Text(
                'Map each campaign touchpoint code to the IVR script/campaign code '
                'in your dialler platform. These are sent as the "script_id" parameter '
                'in each call request.',
                style: TextStyle(fontSize: 11, color: Colors.amber.shade900),
              ),
            ),
            const SizedBox(height: 12),
            ..._scriptMap.entries.map((e) => Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: Row(children: [
                Expanded(
                  flex: 5,
                  child: Text(e.key,
                      style: const TextStyle(fontFamily: 'monospace', fontSize: 12,
                          fontWeight: FontWeight.w600)),
                ),
                const Padding(
                  padding: EdgeInsets.symmetric(horizontal: 8),
                  child: Icon(Icons.arrow_forward, size: 14, color: Colors.grey),
                ),
                Expanded(
                  flex: 6,
                  child: TextFormField(
                    controller: e.value,
                    style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
                    decoration: InputDecoration(
                      isDense: true,
                      contentPadding: const EdgeInsets.symmetric(
                          horizontal: 10, vertical: 8),
                      border: OutlineInputBorder(borderRadius: BorderRadius.circular(6)),
                    ),
                  ),
                ),
              ]),
            )),

            const SizedBox(height: 28),
            ElevatedButton.icon(
              onPressed: _showYamlDialog,
              icon: const Icon(Icons.file_copy_outlined),
              label: const Text('Generate application.yml Snippet'),
              style: ElevatedButton.styleFrom(
                minimumSize: const Size.fromHeight(48),
                backgroundColor: Colors.green.shade700,
                foregroundColor: Colors.white,
              ),
            ),
            const SizedBox(height: 10),
            Text(
              'Copy the YAML snippet into application.yml on the orchestrator server '
              'and restart to apply IVR settings.',
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 11, color: Colors.grey.shade500),
            ),
            const SizedBox(height: 30),
          ],
        ),
      ),
    );
  }
}

// ── Sub-widgets ───────────────────────────────────────────────────────────────

class _Section extends StatelessWidget {
  final String title;
  const _Section(this.title);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(top: 20, bottom: 10),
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

class _SliderRow extends StatelessWidget {
  final String label;
  final double value, min, max;
  final int divisions;
  final ValueChanged<double> onChanged;

  const _SliderRow({required this.label, required this.value,
      required this.min, required this.max, required this.divisions,
      required this.onChanged});

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(label,
            style: TextStyle(fontSize: 12, color: Colors.grey.shade700)),
        Slider(
          value: value, min: min, max: max, divisions: divisions,
          activeColor: Colors.green.shade700,
          onChanged: onChanged,
        ),
      ],
    );
  }
}

class _TimePicker extends StatelessWidget {
  final String label;
  final TimeOfDay time;
  final VoidCallback onTap;

  const _TimePicker({required this.label, required this.time, required this.onTap});

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(8),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 12),
        decoration: BoxDecoration(
          border: Border.all(color: Colors.grey.shade300),
          borderRadius: BorderRadius.circular(8),
        ),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(label,
              style: TextStyle(fontSize: 10, color: Colors.grey.shade500)),
          const SizedBox(height: 4),
          Row(children: [
            Icon(Icons.access_time, size: 16, color: Colors.green.shade700),
            const SizedBox(width: 6),
            Text(time.format(context),
                style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w700)),
          ]),
        ]),
      ),
    );
  }
}
