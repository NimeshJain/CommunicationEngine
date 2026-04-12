import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';

import '../models/campaign_model.dart';
import '../services/api_service.dart';
import '../theme/app_theme.dart';

// ── Constants ────────────────────────────────────────────────────────────────

const List<String> kTouchpoints = [
  'EMI_REMINDER_7D', 'EMI_REMINDER_3D', 'EMI_REMINDER_1D',
  'EMI_DUE_TODAY', 'PAYMENT_RECEIVED', 'PAYMENT_FAILED',
  'OVERDUE_1_7DPD', 'OVERDUE_8_30DPD', 'OVERDUE_31_90DPD',
  'NPA_CLASSIFICATION', 'SETTLEMENT_OTS',
  'PART_PREPAYMENT', 'INTEREST_CERT', 'INSURANCE_RENEWAL',
  'RATE_CHANGE', 'FORECLOSURE_REQ', 'NOC_ISSUED',
];

const List<String> kChannels = ['SMS', 'WhatsApp', 'Email', 'Push', 'IVR'];

const List<String> kProductTypes = [
  'All', 'HOME_LOAN', 'PERSONAL_LOAN', 'AUTO_LOAN', 'BUSINESS_LOAN', 'GOLD_LOAN'
];

const List<String> kLoanStatuses = ['All', 'ACTIVE', 'CLOSED', 'NPA'];

const List<String> kDpdBuckets = ['0', '1-30', '31-60', '61-90', '90+'];

const List<String> kGeographies = ['All', 'NORTH', 'SOUTH', 'EAST', 'WEST'];

const List<String> kRiskGrades = ['All', 'A', 'B', 'C', 'D'];

const List<String> kCustomerTypes = ['All', 'INDIVIDUAL', 'SME', 'CORPORATE'];

const List<String> kPriorities = ['HIGH', 'MEDIUM', 'LOW'];

const List<String> kLanguages = ['English', 'Hindi', 'Tamil', 'Marathi', 'Bengali'];

const Map<String, String> kLanguageCodes = {
  'English': 'en', 'Hindi': 'hi', 'Tamil': 'ta', 'Marathi': 'mr', 'Bengali': 'bn',
};

// ── Widget ────────────────────────────────────────────────────────────────────

class CampaignWizardScreen extends StatefulWidget {
  const CampaignWizardScreen({super.key});

  @override
  State<CampaignWizardScreen> createState() => _CampaignWizardScreenState();
}

class _CampaignWizardScreenState extends State<CampaignWizardScreen> {
  int _currentStep = 0;
  bool _isLoading = false;

  // Pre-flight estimate state
  int? _estimatedReach;
  bool _preCheckPassed = false;
  bool _estimating = false;
  String? _preCheckWarning;

  // ── Step 1: Segment ──────────────────────────────────────────────────────
  String? _selectedTouchpoint;
  final Set<String> _selectedChannels = {};
  String _selectedProductType = 'All';
  String _selectedLoanStatus = 'All';
  String? _selectedDpdBucket;
  String? _selectedGeography;
  String? _selectedRiskGrade;
  String? _selectedCustomerType;
  final _branchController = TextEditingController();
  final _loanAmountMinController = TextEditingController();
  final _loanAmountMaxController = TextEditingController();

  // ── Step 2: Execution ────────────────────────────────────────────────────
  bool _isImmediate = true;
  DateTime? _scheduledTime;
  String _selectedPriority = 'MEDIUM';
  double _throttlePerHour = 50000;
  int _retryAttempts = 2;
  bool _dryRun = false;

  // ── Step 3: Content / Meta ───────────────────────────────────────────────
  String _selectedLanguage = 'English';
  String _senderId = 'NBFCIN';
  String _campaignName = '';

  final _campaignNameController = TextEditingController();
  final _senderIdController = TextEditingController(text: 'NBFCIN');
  final _step1FormKey = GlobalKey<FormState>();
  final _step3FormKey = GlobalKey<FormState>();

  @override
  void dispose() {
    _campaignNameController.dispose();
    _senderIdController.dispose();
    _branchController.dispose();
    _loanAmountMinController.dispose();
    _loanAmountMaxController.dispose();
    super.dispose();
  }

  SegmentFilters _buildFilters() => SegmentFilters(
        productType: _selectedProductType == 'All' ? null : _selectedProductType,
        loanStatus: _selectedLoanStatus == 'All' ? null : _selectedLoanStatus,
        dpdBucket: _selectedDpdBucket,
        geography: (_selectedGeography == null || _selectedGeography == 'All') ? null : _selectedGeography,
        branch: _branchController.text.trim().isEmpty ? null : _branchController.text.trim(),
        riskGrade: (_selectedRiskGrade == null || _selectedRiskGrade == 'All') ? null : _selectedRiskGrade,
        loanAmountMin: _loanAmountMinController.text.trim().isEmpty ? null : _loanAmountMinController.text.trim(),
        loanAmountMax: _loanAmountMaxController.text.trim().isEmpty ? null : _loanAmountMaxController.text.trim(),
        customerType: (_selectedCustomerType == null || _selectedCustomerType == 'All') ? null : _selectedCustomerType,
      );

  // ── Pre-flight check ─────────────────────────────────────────────────────

  Future<void> _runPreCheck() async {
    setState(() { _estimating = true; _preCheckWarning = null; });
    try {
      final api = context.read<ApiService>();
      final estimate = await api.estimateSegment(_buildFilters());
      setState(() {
        _estimatedReach = estimate.estimatedCount;
        _preCheckPassed = estimate.preCheckPassed;
        _preCheckWarning = estimate.warning;
      });
    } catch (e) {
      setState(() {
        _estimatedReach = null;
        _preCheckPassed = false;
        _preCheckWarning = 'Could not reach server: $e';
      });
    } finally {
      setState(() => _estimating = false);
    }
  }

  // ── Validation ───────────────────────────────────────────────────────────

  bool _validateStep1() {
    if (_selectedTouchpoint == null) { _showError('Please select a touchpoint.'); return false; }
    if (_selectedChannels.isEmpty) { _showError('Please select at least one channel.'); return false; }
    return true;
  }

  bool _validateStep3() => _step3FormKey.currentState?.validate() ?? false;

  void _showError(String message) {
    ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message), backgroundColor: Colors.red));
  }

  void _onStepContinue() {
    if (_currentStep == 0) {
      if (!_validateStep1()) return;
      setState(() => _currentStep = 1);
    } else if (_currentStep == 1) {
      setState(() => _currentStep = 2);
    } else if (_currentStep == 2) {
      if (!_validateStep3()) return;
      _launchCampaign();
    }
  }

  void _onStepCancel() {
    if (_currentStep > 0) {
      setState(() => _currentStep -= 1);
    } else {
      Navigator.pop(context);
    }
  }

  // ── Launch ───────────────────────────────────────────────────────────────

  Future<void> _launchCampaign() async {
    _step3FormKey.currentState?.save();
    setState(() => _isLoading = true);
    try {
      final api = context.read<ApiService>();
      final request = CampaignRequest(
        touchpoint: _selectedTouchpoint!,
        channels: _selectedChannels.map((c) => c.toLowerCase()).toList(),
        segmentFilters: _buildFilters(),
        execution: ExecutionConfig(
          sendTime: _isImmediate ? null : _scheduledTime?.toUtc().toIso8601String(),
          priority: _selectedPriority,
          throttlePerHour: _throttlePerHour.toInt(),
          retryAttempts: _retryAttempts,
          retryIntervalMinutes: 30,
          expiryHours: 24,
        ),
        content: ContentConfig(
          language: kLanguageCodes[_selectedLanguage] ?? 'en',
          personalizationEnabled: true,
          senderId: _senderId,
        ),
        meta: CampaignMeta(
          campaignName: _campaignName,
          dryRun: _dryRun,
          initiatedBy: 'mobile_app',
        ),
      );

      final response = await api.createCampaign(request);
      if (!mounted) return;

      ScaffoldMessenger.of(context).showSnackBar(SnackBar(
        content: Text(_dryRun
            ? 'Dry run OK! Campaign ID: ${response.campaignId}'
            : 'Campaign launched! ID: ${response.campaignId}'),
        backgroundColor: Colors.green,
        duration: const Duration(seconds: 4),
      ));
      Navigator.pop(context);
    } on ApiException catch (e) {
      if (!mounted) return;
      _showError(e.message);
    } catch (e) {
      if (!mounted) return;
      _showError('An unexpected error occurred: $e');
    } finally {
      if (mounted) setState(() => _isLoading = false);
    }
  }

  // ── Build ────────────────────────────────────────────────────────────────

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('New Campaign')),
      body: Stack(
        children: [
          Stepper(
            currentStep: _currentStep,
            onStepContinue: _onStepContinue,
            onStepCancel: _onStepCancel,
            onStepTapped: (step) {
              if (step < _currentStep) setState(() => _currentStep = step);
            },
            controlsBuilder: (context, details) {
              return Padding(
                padding: const EdgeInsets.only(top: 16),
                child: Row(
                  children: [
                    ElevatedButton(
                      onPressed: _isLoading ? null : details.onStepContinue,
                      child: Text(_currentStep == 2
                          ? (_dryRun ? 'Run Dry Run' : 'Launch Campaign')
                          : 'Continue'),
                    ),
                    const SizedBox(width: 12),
                    TextButton(
                      onPressed: _isLoading ? null : details.onStepCancel,
                      child: Text(_currentStep == 0 ? 'Cancel' : 'Back'),
                    ),
                  ],
                ),
              );
            },
            steps: [
              Step(
                title: const Text('Segment Builder'),
                subtitle: const Text('Define your audience'),
                isActive: _currentStep >= 0,
                state: _currentStep > 0 ? StepState.complete : StepState.indexed,
                content: _buildStep1(),
              ),
              Step(
                title: const Text('Execution Config'),
                subtitle: const Text('Set delivery preferences'),
                isActive: _currentStep >= 1,
                state: _currentStep > 1 ? StepState.complete : StepState.indexed,
                content: _buildStep2(),
              ),
              Step(
                title: const Text('Review & Launch'),
                subtitle: const Text('Confirm and send'),
                isActive: _currentStep >= 2,
                state: StepState.indexed,
                content: _buildStep3(),
              ),
            ],
          ),
          if (_isLoading)
            Container(
              color: Colors.black26,
              child: const Center(
                child: Card(
                  child: Padding(
                    padding: EdgeInsets.all(24),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        CircularProgressIndicator(),
                        SizedBox(height: 16),
                        Text('Launching campaign...'),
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

  // ── Step 1 ───────────────────────────────────────────────────────────────

  Widget _buildStep1() {
    return Form(
      key: _step1FormKey,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const _SectionLabel('Touchpoint'),
          DropdownButtonFormField<String>(
            initialValue: _selectedTouchpoint,
            decoration: const InputDecoration(hintText: 'Select touchpoint'),
            items: kTouchpoints
                .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                .toList(),
            onChanged: (val) => setState(() => _selectedTouchpoint = val),
          ),
          const SizedBox(height: 20),
          const _SectionLabel('Channels'),
          Wrap(
            spacing: 8, runSpacing: 8,
            children: kChannels.map((channel) {
              final selected = _selectedChannels.contains(channel);
              return FilterChip(
                label: Text(channel),
                selected: selected,
                onSelected: (val) {
                  setState(() {
                    if (val) {
                      _selectedChannels.add(channel);
                    } else {
                      _selectedChannels.remove(channel);
                    }
                  });
                },
                selectedColor: AppTheme.primaryColor.withValues(alpha: 0.2),
                checkmarkColor: AppTheme.primaryColor,
                labelStyle: TextStyle(
                  color: selected ? AppTheme.primaryColor : null,
                  fontWeight: selected ? FontWeight.w600 : FontWeight.normal,
                ),
              );
            }).toList(),
          ),
          const SizedBox(height: 20),
          const _SectionLabel('Product Type'),
          DropdownButtonFormField<String>(
            initialValue: _selectedProductType,
            decoration: const InputDecoration(hintText: 'Select product type'),
            items: kProductTypes
                .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                .toList(),
            onChanged: (val) => setState(() => _selectedProductType = val ?? 'All'),
          ),
          const SizedBox(height: 14),
          const _SectionLabel('Loan Status'),
          DropdownButtonFormField<String>(
            initialValue: _selectedLoanStatus,
            decoration: const InputDecoration(hintText: 'Select loan status'),
            items: kLoanStatuses
                .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                .toList(),
            onChanged: (val) => setState(() => _selectedLoanStatus = val ?? 'All'),
          ),
          const SizedBox(height: 14),
          const _SectionLabel('DPD Bucket'),
          DropdownButtonFormField<String>(
            initialValue: _selectedDpdBucket,
            decoration: const InputDecoration(hintText: 'Select DPD bucket (optional)'),
            items: [
              const DropdownMenuItem<String>(value: null, child: Text('All buckets')),
              ...kDpdBuckets.map((t) => DropdownMenuItem(value: t, child: Text(t))),
            ],
            onChanged: (val) => setState(() => _selectedDpdBucket = val),
          ),
          const SizedBox(height: 14),
          const _SectionLabel('Geography'),
          DropdownButtonFormField<String>(
            initialValue: _selectedGeography ?? 'All',
            decoration: const InputDecoration(hintText: 'Select geography (optional)'),
            items: kGeographies
                .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                .toList(),
            onChanged: (val) => setState(() => _selectedGeography = val),
          ),
          const SizedBox(height: 14),
          const _SectionLabel('Risk Grade'),
          DropdownButtonFormField<String>(
            initialValue: _selectedRiskGrade ?? 'All',
            decoration: const InputDecoration(hintText: 'Select risk grade (optional)'),
            items: kRiskGrades
                .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                .toList(),
            onChanged: (val) => setState(() => _selectedRiskGrade = val),
          ),
          const SizedBox(height: 14),
          const _SectionLabel('Customer Type'),
          DropdownButtonFormField<String>(
            initialValue: _selectedCustomerType ?? 'All',
            decoration: const InputDecoration(hintText: 'Select customer type (optional)'),
            items: kCustomerTypes
                .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                .toList(),
            onChanged: (val) => setState(() => _selectedCustomerType = val),
          ),
          const SizedBox(height: 14),
          const _SectionLabel('Branch Code (optional)'),
          TextFormField(
            controller: _branchController,
            decoration: const InputDecoration(hintText: 'e.g. BLR_001'),
          ),
          const SizedBox(height: 14),
          const _SectionLabel('Loan Amount Range (optional)'),
          Row(
            children: [
              Expanded(
                child: TextFormField(
                  controller: _loanAmountMinController,
                  decoration: const InputDecoration(hintText: 'Min ₹'),
                  keyboardType: TextInputType.number,
                  inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                ),
              ),
              const Padding(
                padding: EdgeInsets.symmetric(horizontal: 10),
                child: Text('–', style: TextStyle(fontSize: 18)),
              ),
              Expanded(
                child: TextFormField(
                  controller: _loanAmountMaxController,
                  decoration: const InputDecoration(hintText: 'Max ₹'),
                  keyboardType: TextInputType.number,
                  inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                ),
              ),
            ],
          ),
          const SizedBox(height: 20),
          // Pre-flight estimate
          _PreCheckCard(
            estimatedReach: _estimatedReach,
            preCheckPassed: _preCheckPassed,
            warning: _preCheckWarning,
            estimating: _estimating,
            onEstimate: _runPreCheck,
          ),
        ],
      ),
    );
  }

  // ── Step 2 ───────────────────────────────────────────────────────────────

  Widget _buildStep2() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const _SectionLabel('Send Timing'),
        Row(
          children: [
            Expanded(
              child: _ToggleCard(
                title: 'Immediate', icon: Icons.send,
                selected: _isImmediate,
                onTap: () => setState(() => _isImmediate = true),
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: _ToggleCard(
                title: 'Scheduled', icon: Icons.schedule,
                selected: !_isImmediate,
                onTap: () async {
                  final date = await showDatePicker(
                    context: context,
                    initialDate: DateTime.now().add(const Duration(hours: 1)),
                    firstDate: DateTime.now(),
                    lastDate: DateTime.now().add(const Duration(days: 30)),
                  );
                  if (date != null && mounted) {
                    final time = await showTimePicker(
                        context: context, initialTime: TimeOfDay.now());
                    if (time != null) {
                      setState(() {
                        _isImmediate = false;
                        _scheduledTime = DateTime(
                            date.year, date.month, date.day, time.hour, time.minute);
                      });
                    }
                  }
                },
              ),
            ),
          ],
        ),
        if (!_isImmediate && _scheduledTime != null) ...[
          const SizedBox(height: 8),
          Text('Scheduled: ${_scheduledTime!.toString().substring(0, 16)}',
              style: TextStyle(color: Colors.grey.shade600, fontSize: 13)),
        ],
        const SizedBox(height: 20),
        const _SectionLabel('Priority'),
        DropdownButtonFormField<String>(
          initialValue: _selectedPriority,
          decoration: const InputDecoration(hintText: 'Select priority'),
          items: kPriorities
              .map((p) => DropdownMenuItem(value: p, child: Text(p)))
              .toList(),
          onChanged: (val) => setState(() => _selectedPriority = val ?? 'MEDIUM'),
        ),
        const SizedBox(height: 20),
        _SectionLabel('Throttle per hour: ${(_throttlePerHour / 1000).toStringAsFixed(0)}K'),
        Slider(
          value: _throttlePerHour, min: 10000, max: 100000, divisions: 9,
          label: '${(_throttlePerHour / 1000).toStringAsFixed(0)}K/hr',
          activeColor: AppTheme.primaryColor,
          onChanged: (val) => setState(() => _throttlePerHour = val),
        ),
        const SizedBox(height: 20),
        _SectionLabel('Retry Attempts: $_retryAttempts'),
        Slider(
          value: _retryAttempts.toDouble(), min: 0, max: 5, divisions: 5,
          label: '$_retryAttempts',
          activeColor: AppTheme.primaryColor,
          onChanged: (val) => setState(() => _retryAttempts = val.toInt()),
        ),
        const SizedBox(height: 12),
        SwitchListTile(
          title: const Text('Dry Run Mode'),
          subtitle: const Text('Test without sending actual messages'),
          value: _dryRun,
          // ignore: deprecated_member_use
          activeColor: AppTheme.primaryColor,
          onChanged: (val) => setState(() => _dryRun = val),
          contentPadding: EdgeInsets.zero,
        ),
      ],
    );
  }

  // ── Step 3 ───────────────────────────────────────────────────────────────

  Widget _buildStep3() {
    final filters = _buildFilters();
    return Form(
      key: _step3FormKey,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Card(
            color: Colors.blue.shade50, margin: EdgeInsets.zero,
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Campaign Summary',
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(
                          color: AppTheme.primaryColor, fontWeight: FontWeight.w700)),
                  const Divider(height: 20),
                  _SummaryRow('Touchpoint', _selectedTouchpoint ?? 'Not selected'),
                  _SummaryRow('Channels', _selectedChannels.join(', ')),
                  _SummaryRow('Segment', filters.summary),
                  if (_estimatedReach != null)
                    _SummaryRow('Est. Reach', _formatCount(_estimatedReach!),
                        highlight: true),
                  const Divider(height: 20),
                  _SummaryRow('Send Time',
                      _isImmediate ? 'Immediate' : _scheduledTime?.toString().substring(0, 16) ?? 'Not set'),
                  _SummaryRow('Priority', _selectedPriority),
                  _SummaryRow('Throttle', '${(_throttlePerHour / 1000).toStringAsFixed(0)}K/hr'),
                  _SummaryRow('Retry Attempts', '$_retryAttempts'),
                  _SummaryRow('Dry Run', _dryRun ? 'Yes' : 'No'),
                ],
              ),
            ),
          ),
          if (_preCheckWarning != null) ...[
            const SizedBox(height: 12),
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: Colors.orange.shade50,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: Colors.orange.shade300),
              ),
              child: Row(children: [
                Icon(Icons.warning_amber_outlined, color: Colors.orange.shade700),
                const SizedBox(width: 10),
                Expanded(child: Text(_preCheckWarning!,
                    style: TextStyle(color: Colors.orange.shade800, fontSize: 13))),
              ]),
            ),
          ],
          const SizedBox(height: 20),
          const _SectionLabel('Campaign Name'),
          TextFormField(
            controller: _campaignNameController,
            decoration: const InputDecoration(hintText: 'e.g. Q4 EMI Reminder - Oct 2025'),
            validator: (val) => (val == null || val.trim().isEmpty) ? 'Campaign name is required' : null,
            onSaved: (val) => _campaignName = val?.trim() ?? '',
          ),
          const SizedBox(height: 16),
          const _SectionLabel('Language'),
          DropdownButtonFormField<String>(
            initialValue: _selectedLanguage,
            decoration: const InputDecoration(hintText: 'Select language'),
            items: kLanguages.map((l) => DropdownMenuItem(value: l, child: Text(l))).toList(),
            onChanged: (val) => setState(() => _selectedLanguage = val ?? 'English'),
          ),
          const SizedBox(height: 16),
          const _SectionLabel('Sender ID'),
          TextFormField(
            controller: _senderIdController,
            decoration: const InputDecoration(hintText: 'e.g. NBFCIN'),
            validator: (val) => (val == null || val.trim().isEmpty) ? 'Sender ID is required' : null,
            onSaved: (val) => _senderId = val?.trim() ?? 'NBFCIN',
          ),
          if (_dryRun) ...[
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: Colors.orange.shade50, borderRadius: BorderRadius.circular(8),
                border: Border.all(color: Colors.orange.shade300),
              ),
              child: Row(children: [
                Icon(Icons.science_outlined, color: Colors.orange.shade700),
                const SizedBox(width: 10),
                Expanded(child: Text('Dry run mode is active. No messages will be sent.',
                    style: TextStyle(color: Colors.orange.shade800, fontSize: 13))),
              ]),
            ),
          ],
        ],
      ),
    );
  }

  String _formatCount(int count) {
    if (count >= 1000000) return '${(count / 1000000).toStringAsFixed(1)}M';
    if (count >= 1000) return '${(count / 1000).toStringAsFixed(1)}K';
    return count.toString();
  }
}

// ── Pre-check card ────────────────────────────────────────────────────────────

class _PreCheckCard extends StatelessWidget {
  final int? estimatedReach;
  final bool preCheckPassed;
  final String? warning;
  final bool estimating;
  final VoidCallback onEstimate;

  const _PreCheckCard({
    required this.estimatedReach,
    required this.preCheckPassed,
    this.warning,
    required this.estimating,
    required this.onEstimate,
  });

  @override
  Widget build(BuildContext context) {
    final hasResult = estimatedReach != null;
    final color = !hasResult
        ? Colors.blue.shade700
        : (preCheckPassed ? Colors.green.shade700 : Colors.red.shade700);
    final bgColor = !hasResult
        ? Colors.blue.shade50
        : (preCheckPassed ? Colors.green.shade50 : Colors.red.shade50);
    final borderColor = !hasResult
        ? Colors.blue.shade200
        : (preCheckPassed ? Colors.green.shade200 : Colors.red.shade200);

    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: bgColor,
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: borderColor),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(
                hasResult
                    ? (preCheckPassed ? Icons.check_circle_outline : Icons.cancel_outlined)
                    : Icons.people_outline,
                color: color,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  hasResult
                      ? (preCheckPassed
                          ? 'Pre-check passed: ~$estimatedReach customers eligible'
                          : 'Pre-check failed: No customers match the filters')
                      : 'Run a pre-flight check before launching',
                  style: TextStyle(color: color, fontSize: 13, fontWeight: FontWeight.w600),
                ),
              ),
              if (estimating)
                const SizedBox(
                  width: 20, height: 20,
                  child: CircularProgressIndicator(strokeWidth: 2),
                )
              else
                TextButton(
                  onPressed: onEstimate,
                  child: const Text('Estimate Reach'),
                ),
            ],
          ),
          if (warning != null) ...[
            const SizedBox(height: 6),
            Text(warning!, style: TextStyle(color: color, fontSize: 12)),
          ],
        ],
      ),
    );
  }
}

// ── Shared sub-widgets ────────────────────────────────────────────────────────

class _SectionLabel extends StatelessWidget {
  final String text;
  const _SectionLabel(this.text);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Text(text,
          style: Theme.of(context)
              .textTheme
              .labelLarge
              ?.copyWith(color: Colors.grey.shade700)),
    );
  }
}

class _ToggleCard extends StatelessWidget {
  final String title;
  final IconData icon;
  final bool selected;
  final VoidCallback onTap;

  const _ToggleCard(
      {required this.title, required this.icon, required this.selected, required this.onTap});

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 200),
        padding: const EdgeInsets.symmetric(vertical: 14),
        decoration: BoxDecoration(
          color: selected ? AppTheme.primaryColor.withValues(alpha: 0.1) : Colors.grey.shade50,
          borderRadius: BorderRadius.circular(10),
          border: Border.all(
              color: selected ? AppTheme.primaryColor : Colors.grey.shade300,
              width: selected ? 2 : 1),
        ),
        child: Column(
          children: [
            Icon(icon, color: selected ? AppTheme.primaryColor : Colors.grey, size: 24),
            const SizedBox(height: 6),
            Text(title,
                style: TextStyle(
                  color: selected ? AppTheme.primaryColor : Colors.grey.shade600,
                  fontWeight: selected ? FontWeight.w600 : FontWeight.normal,
                  fontSize: 13,
                )),
          ],
        ),
      ),
    );
  }
}

class _SummaryRow extends StatelessWidget {
  final String label;
  final String value;
  final bool highlight;

  const _SummaryRow(this.label, this.value, {this.highlight = false});

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 3),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 120,
            child: Text(label,
                style: Theme.of(context)
                    .textTheme
                    .bodySmall
                    ?.copyWith(color: Colors.grey.shade600)),
          ),
          Expanded(
            child: Text(value,
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    fontWeight: FontWeight.w600,
                    color: highlight ? Colors.green.shade700 : null)),
          ),
        ],
      ),
    );
  }
}
