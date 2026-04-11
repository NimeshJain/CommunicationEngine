import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../models/campaign_model.dart';
import '../services/api_service.dart';
import '../theme/app_theme.dart';

const List<String> kTouchpoints = [
  'welcome_onboarding',
  'emi_reminder_3days',
  'emi_reminder_1day',
  'emi_due_today',
  'emi_overdue_1day',
  'emi_overdue_7days',
  'emi_overdue_30days',
  'emi_overdue_60days',
  'emi_overdue_90days',
  'loan_approval',
  'loan_disbursement',
  'loan_closure',
  'noc_issued',
  'statement_ready',
  'insurance_renewal',
  'kyc_expiry',
  'feedback_request',
];

const List<String> kChannels = ['SMS', 'WhatsApp', 'Email', 'Push'];

const List<String> kProductTypes = [
  'All',
  'Personal Loan',
  'Home Loan',
  'Auto Loan',
];

const List<String> kLoanStatuses = [
  'All',
  'Active',
  'Closed',
];

const List<String> kDpdBuckets = [
  '0 DPD',
  '1-7 DPD',
  '8-30 DPD',
  '31-90 DPD',
  'NPA',
];

const List<String> kPriorities = ['High', 'Medium', 'Low'];

const List<String> kLanguages = [
  'English',
  'Hindi',
  'Tamil',
  'Marathi',
  'Bengali',
];

const Map<String, String> kLanguageCodes = {
  'English': 'en',
  'Hindi': 'hi',
  'Tamil': 'ta',
  'Marathi': 'mr',
  'Bengali': 'bn',
};

class CampaignWizardScreen extends StatefulWidget {
  const CampaignWizardScreen({super.key});

  @override
  State<CampaignWizardScreen> createState() => _CampaignWizardScreenState();
}

class _CampaignWizardScreenState extends State<CampaignWizardScreen> {
  int _currentStep = 0;
  bool _isLoading = false;

  // Step 1 — Segment Builder
  String? _selectedTouchpoint;
  final Set<String> _selectedChannels = {};
  String _selectedProductType = 'All';
  String _selectedLoanStatus = 'All';
  String? _selectedDpdBucket;

  // Step 2 — Execution Config
  bool _isImmediate = true;
  DateTime? _scheduledTime;
  String _selectedPriority = 'Medium';
  double _throttlePerHour = 50000;
  int _retryAttempts = 2;
  bool _dryRun = false;

  // Step 3 — Review & Launch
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
    super.dispose();
  }

  bool _validateStep1() {
    if (_selectedTouchpoint == null) {
      _showError('Please select a touchpoint.');
      return false;
    }
    if (_selectedChannels.isEmpty) {
      _showError('Please select at least one channel.');
      return false;
    }
    return true;
  }

  bool _validateStep3() {
    return _step3FormKey.currentState?.validate() ?? false;
  }

  void _showError(String message) {
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        backgroundColor: Colors.red,
      ),
    );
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

  Future<void> _launchCampaign() async {
    _step3FormKey.currentState?.save();

    setState(() => _isLoading = true);

    try {
      final api = context.read<ApiService>();

      final segmentFilters = SegmentFilters(
        productType:
            _selectedProductType == 'All' ? null : _selectedProductType,
        loanStatus: _selectedLoanStatus == 'All' ? null : _selectedLoanStatus,
        dpdBucket: _selectedDpdBucket,
      );

      final execution = ExecutionConfig(
        sendTime: _isImmediate
            ? null
            : _scheduledTime?.toUtc().toIso8601String(),
        priority: _selectedPriority.toLowerCase(),
        throttlePerHour: _throttlePerHour.toInt(),
        retryAttempts: _retryAttempts,
        retryIntervalMinutes: 30,
        expiryHours: 24,
      );

      final content = ContentConfig(
        language: kLanguageCodes[_selectedLanguage] ?? 'en',
        personalizationEnabled: true,
        senderId: _senderId,
      );

      final meta = CampaignMeta(
        campaignName: _campaignName,
        dryRun: _dryRun,
        initiatedBy: 'mobile_app',
      );

      final request = CampaignRequest(
        touchpoint: _selectedTouchpoint!,
        channels: _selectedChannels.toList(),
        segmentFilters: segmentFilters,
        execution: execution,
        content: content,
        meta: meta,
      );

      final response = await api.createCampaign(request);

      if (!mounted) return;

      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            _dryRun
                ? 'Dry run successful! Campaign ID: ${response.campaignId}'
                : 'Campaign launched! ID: ${response.campaignId}',
          ),
          backgroundColor: Colors.green,
          duration: const Duration(seconds: 4),
        ),
      );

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

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('New Campaign'),
      ),
      body: Stack(
        children: [
          Stepper(
            currentStep: _currentStep,
            onStepContinue: _onStepContinue,
            onStepCancel: _onStepCancel,
            onStepTapped: (step) {
              if (step < _currentStep) {
                setState(() => _currentStep = step);
              }
            },
            controlsBuilder: (context, details) {
              return Padding(
                padding: const EdgeInsets.only(top: 16),
                child: Row(
                  children: [
                    ElevatedButton(
                      onPressed: _isLoading ? null : details.onStepContinue,
                      child: Text(
                        _currentStep == 2
                            ? (_dryRun ? 'Run Dry Run' : 'Launch Campaign')
                            : 'Continue',
                      ),
                    ),
                    const SizedBox(width: 12),
                    TextButton(
                      onPressed: _isLoading ? null : details.onStepCancel,
                      child: Text(
                        _currentStep == 0 ? 'Cancel' : 'Back',
                      ),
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
                state: _currentStep > 0
                    ? StepState.complete
                    : StepState.indexed,
                content: _buildStep1(),
              ),
              Step(
                title: const Text('Execution Config'),
                subtitle: const Text('Set delivery preferences'),
                isActive: _currentStep >= 1,
                state: _currentStep > 1
                    ? StepState.complete
                    : StepState.indexed,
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

  Widget _buildStep1() {
    return Form(
      key: _step1FormKey,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _SectionLabel('Touchpoint'),
          DropdownButtonFormField<String>(
            value: _selectedTouchpoint,
            decoration: const InputDecoration(
              hintText: 'Select touchpoint',
            ),
            items: kTouchpoints
                .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                .toList(),
            onChanged: (val) => setState(() => _selectedTouchpoint = val),
          ),
          const SizedBox(height: 20),
          _SectionLabel('Channels'),
          Wrap(
            spacing: 8,
            runSpacing: 8,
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
                selectedColor: AppTheme.primaryColor.withOpacity(0.2),
                checkmarkColor: AppTheme.primaryColor,
                labelStyle: TextStyle(
                  color: selected ? AppTheme.primaryColor : null,
                  fontWeight:
                      selected ? FontWeight.w600 : FontWeight.normal,
                ),
              );
            }).toList(),
          ),
          const SizedBox(height: 20),
          _SectionLabel('Product Type'),
          DropdownButtonFormField<String>(
            value: _selectedProductType,
            decoration: const InputDecoration(
              hintText: 'Select product type',
            ),
            items: kProductTypes
                .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                .toList(),
            onChanged: (val) =>
                setState(() => _selectedProductType = val ?? 'All'),
          ),
          const SizedBox(height: 16),
          _SectionLabel('Loan Status'),
          DropdownButtonFormField<String>(
            value: _selectedLoanStatus,
            decoration: const InputDecoration(
              hintText: 'Select loan status',
            ),
            items: kLoanStatuses
                .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                .toList(),
            onChanged: (val) =>
                setState(() => _selectedLoanStatus = val ?? 'All'),
          ),
          const SizedBox(height: 16),
          _SectionLabel('DPD Bucket'),
          DropdownButtonFormField<String>(
            value: _selectedDpdBucket,
            decoration: const InputDecoration(
              hintText: 'Select DPD bucket (optional)',
            ),
            items: [
              const DropdownMenuItem<String>(
                  value: null, child: Text('All buckets')),
              ...kDpdBuckets.map(
                  (t) => DropdownMenuItem(value: t, child: Text(t))),
            ],
            onChanged: (val) => setState(() => _selectedDpdBucket = val),
          ),
          const SizedBox(height: 16),
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: Colors.blue.shade50,
              borderRadius: BorderRadius.circular(8),
              border: Border.all(color: Colors.blue.shade200),
            ),
            child: Row(
              children: [
                Icon(Icons.people_outline, color: Colors.blue.shade700),
                const SizedBox(width: 10),
                Expanded(
                  child: Text(
                    'Estimated reach will be calculated on launch',
                    style: TextStyle(
                      color: Colors.blue.shade700,
                      fontSize: 13,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildStep2() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        _SectionLabel('Send Timing'),
        Row(
          children: [
            Expanded(
              child: _ToggleCard(
                title: 'Immediate',
                icon: Icons.send,
                selected: _isImmediate,
                onTap: () => setState(() => _isImmediate = true),
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: _ToggleCard(
                title: 'Scheduled',
                icon: Icons.schedule,
                selected: !_isImmediate,
                onTap: () async {
                  final date = await showDatePicker(
                    context: context,
                    initialDate:
                        DateTime.now().add(const Duration(hours: 1)),
                    firstDate: DateTime.now(),
                    lastDate:
                        DateTime.now().add(const Duration(days: 30)),
                  );
                  if (date != null && mounted) {
                    final time = await showTimePicker(
                      context: context,
                      initialTime: TimeOfDay.now(),
                    );
                    if (time != null) {
                      setState(() {
                        _isImmediate = false;
                        _scheduledTime = DateTime(
                          date.year,
                          date.month,
                          date.day,
                          time.hour,
                          time.minute,
                        );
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
          Text(
            'Scheduled: ${_scheduledTime!.toString().substring(0, 16)}',
            style: TextStyle(
              color: Colors.grey.shade600,
              fontSize: 13,
            ),
          ),
        ],
        const SizedBox(height: 20),
        _SectionLabel('Priority'),
        DropdownButtonFormField<String>(
          value: _selectedPriority,
          decoration: const InputDecoration(hintText: 'Select priority'),
          items: kPriorities
              .map((p) => DropdownMenuItem(value: p, child: Text(p)))
              .toList(),
          onChanged: (val) =>
              setState(() => _selectedPriority = val ?? 'Medium'),
        ),
        const SizedBox(height: 20),
        _SectionLabel(
            'Throttle per hour: ${(_throttlePerHour / 1000).toStringAsFixed(0)}K'),
        Slider(
          value: _throttlePerHour,
          min: 10000,
          max: 100000,
          divisions: 9,
          label: '${(_throttlePerHour / 1000).toStringAsFixed(0)}K/hr',
          activeColor: AppTheme.primaryColor,
          onChanged: (val) => setState(() => _throttlePerHour = val),
        ),
        const SizedBox(height: 20),
        _SectionLabel('Retry Attempts: $_retryAttempts'),
        Slider(
          value: _retryAttempts.toDouble(),
          min: 0,
          max: 5,
          divisions: 5,
          label: '$_retryAttempts',
          activeColor: AppTheme.primaryColor,
          onChanged: (val) =>
              setState(() => _retryAttempts = val.toInt()),
        ),
        const SizedBox(height: 12),
        SwitchListTile(
          title: const Text('Dry Run Mode'),
          subtitle: const Text('Test without sending actual messages'),
          value: _dryRun,
          activeColor: AppTheme.primaryColor,
          onChanged: (val) => setState(() => _dryRun = val),
          contentPadding: EdgeInsets.zero,
        ),
      ],
    );
  }

  Widget _buildStep3() {
    return Form(
      key: _step3FormKey,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // Summary Card
          Card(
            color: Colors.blue.shade50,
            margin: EdgeInsets.zero,
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Campaign Summary',
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(
                          color: AppTheme.primaryColor,
                          fontWeight: FontWeight.w700,
                        ),
                  ),
                  const Divider(height: 20),
                  _SummaryRow(
                      'Touchpoint',
                      _selectedTouchpoint ?? 'Not selected'),
                  _SummaryRow(
                      'Channels', _selectedChannels.join(', ')),
                  _SummaryRow('Product Type', _selectedProductType),
                  _SummaryRow('Loan Status', _selectedLoanStatus),
                  _SummaryRow(
                      'DPD Bucket', _selectedDpdBucket ?? 'All'),
                  const Divider(height: 20),
                  _SummaryRow('Send Time',
                      _isImmediate ? 'Immediate' : _scheduledTime?.toString().substring(0, 16) ?? 'Not set'),
                  _SummaryRow('Priority', _selectedPriority),
                  _SummaryRow('Throttle',
                      '${(_throttlePerHour / 1000).toStringAsFixed(0)}K/hr'),
                  _SummaryRow(
                      'Retry Attempts', '$_retryAttempts'),
                  _SummaryRow(
                      'Dry Run', _dryRun ? 'Yes' : 'No'),
                ],
              ),
            ),
          ),
          const SizedBox(height: 20),
          _SectionLabel('Campaign Name'),
          TextFormField(
            controller: _campaignNameController,
            decoration: const InputDecoration(
              hintText: 'e.g. Q4 EMI Reminder - Oct 2025',
            ),
            validator: (val) {
              if (val == null || val.trim().isEmpty) {
                return 'Campaign name is required';
              }
              return null;
            },
            onSaved: (val) => _campaignName = val?.trim() ?? '',
          ),
          const SizedBox(height: 16),
          _SectionLabel('Language'),
          DropdownButtonFormField<String>(
            value: _selectedLanguage,
            decoration: const InputDecoration(hintText: 'Select language'),
            items: kLanguages
                .map((l) => DropdownMenuItem(value: l, child: Text(l)))
                .toList(),
            onChanged: (val) =>
                setState(() => _selectedLanguage = val ?? 'English'),
          ),
          const SizedBox(height: 16),
          _SectionLabel('Sender ID'),
          TextFormField(
            controller: _senderIdController,
            decoration: const InputDecoration(
              hintText: 'e.g. NBFCIN',
            ),
            validator: (val) {
              if (val == null || val.trim().isEmpty) {
                return 'Sender ID is required';
              }
              return null;
            },
            onSaved: (val) => _senderId = val?.trim() ?? 'NBFCIN',
          ),
          const SizedBox(height: 8),
          if (_dryRun)
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: Colors.orange.shade50,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: Colors.orange.shade300),
              ),
              child: Row(
                children: [
                  Icon(Icons.science_outlined,
                      color: Colors.orange.shade700),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      'Dry run mode is active. No messages will be sent.',
                      style: TextStyle(
                        color: Colors.orange.shade800,
                        fontSize: 13,
                      ),
                    ),
                  ),
                ],
              ),
            ),
        ],
      ),
    );
  }
}

class _SectionLabel extends StatelessWidget {
  final String text;
  const _SectionLabel(this.text);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Text(
        text,
        style: Theme.of(context).textTheme.labelLarge?.copyWith(
              color: Colors.grey.shade700,
            ),
      ),
    );
  }
}

class _ToggleCard extends StatelessWidget {
  final String title;
  final IconData icon;
  final bool selected;
  final VoidCallback onTap;

  const _ToggleCard({
    required this.title,
    required this.icon,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 200),
        padding: const EdgeInsets.symmetric(vertical: 14),
        decoration: BoxDecoration(
          color: selected
              ? AppTheme.primaryColor.withOpacity(0.1)
              : Colors.grey.shade50,
          borderRadius: BorderRadius.circular(10),
          border: Border.all(
            color: selected ? AppTheme.primaryColor : Colors.grey.shade300,
            width: selected ? 2 : 1,
          ),
        ),
        child: Column(
          children: [
            Icon(
              icon,
              color: selected ? AppTheme.primaryColor : Colors.grey,
              size: 24,
            ),
            const SizedBox(height: 6),
            Text(
              title,
              style: TextStyle(
                color: selected ? AppTheme.primaryColor : Colors.grey.shade600,
                fontWeight:
                    selected ? FontWeight.w600 : FontWeight.normal,
                fontSize: 13,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _SummaryRow extends StatelessWidget {
  final String label;
  final String value;

  const _SummaryRow(this.label, this.value);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 3),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 120,
            child: Text(
              label,
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: Colors.grey.shade600,
                  ),
            ),
          ),
          Expanded(
            child: Text(
              value,
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    fontWeight: FontWeight.w600,
                  ),
            ),
          ),
        ],
      ),
    );
  }
}
