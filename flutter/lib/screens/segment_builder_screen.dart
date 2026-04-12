import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';

import '../models/campaign_model.dart';
import '../services/api_service.dart';
import '../theme/app_theme.dart';
import 'campaign_wizard_screen.dart'
    show
        kDpdBuckets,
        kGeographies,
        kRiskGrades,
        kProductTypes,
        kLoanStatuses,
        kCustomerTypes;

/// Standalone segment estimation screen that lets operators preview the eligible
/// customer pool before creating a campaign.
///
/// Provides the same filters as the campaign wizard Step 1 plus a live
/// "Estimate Reach" button that calls GET /v1/segments/estimate.
class SegmentBuilderScreen extends StatefulWidget {
  const SegmentBuilderScreen({super.key});

  @override
  State<SegmentBuilderScreen> createState() => _SegmentBuilderScreenState();
}

class _SegmentBuilderScreenState extends State<SegmentBuilderScreen> {
  String _selectedProductType = 'All';
  String _selectedLoanStatus = 'All';
  String? _selectedDpdBucket;
  String? _selectedGeography;
  String? _selectedRiskGrade;
  String? _selectedCustomerType;
  final _branchController = TextEditingController();
  final _loanAmountMinController = TextEditingController();
  final _loanAmountMaxController = TextEditingController();

  SegmentEstimate? _estimate;
  bool _loading = false;
  String? _error;

  @override
  void dispose() {
    _branchController.dispose();
    _loanAmountMinController.dispose();
    _loanAmountMaxController.dispose();
    super.dispose();
  }

  SegmentFilters _buildFilters() => SegmentFilters(
        productType: _selectedProductType == 'All' ? null : _selectedProductType,
        loanStatus: _selectedLoanStatus == 'All' ? null : _selectedLoanStatus,
        dpdBucket: _selectedDpdBucket,
        geography: (_selectedGeography == null || _selectedGeography == 'All')
            ? null
            : _selectedGeography,
        branch: _branchController.text.trim().isEmpty
            ? null
            : _branchController.text.trim(),
        riskGrade: (_selectedRiskGrade == null || _selectedRiskGrade == 'All')
            ? null
            : _selectedRiskGrade,
        loanAmountMin: _loanAmountMinController.text.trim().isEmpty
            ? null
            : _loanAmountMinController.text.trim(),
        loanAmountMax: _loanAmountMaxController.text.trim().isEmpty
            ? null
            : _loanAmountMaxController.text.trim(),
        customerType: (_selectedCustomerType == null || _selectedCustomerType == 'All')
            ? null
            : _selectedCustomerType,
      );

  Future<void> _estimate_() async {
    setState(() { _loading = true; _error = null; _estimate = null; });
    try {
      final api = context.read<ApiService>();
      final result = await api.estimateSegment(_buildFilters());
      setState(() => _estimate = result);
    } catch (e) {
      setState(() => _error = e.toString());
    } finally {
      setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Segment Builder'),
        actions: [
          TextButton.icon(
            onPressed: _loading ? null : _estimate_,
            icon: _loading
                ? const SizedBox(
                    width: 16, height: 16,
                    child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white))
                : const Icon(Icons.calculate_outlined, color: Colors.white),
            label: const Text('Estimate', style: TextStyle(color: Colors.white)),
          ),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          // Result Card
          if (_estimate != null) _EstimateResultCard(estimate: _estimate!),
          if (_error != null)
            Container(
              margin: const EdgeInsets.only(bottom: 16),
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: Colors.red.shade50,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: Colors.red.shade200),
              ),
              child: Row(children: [
                Icon(Icons.error_outline, color: Colors.red.shade700),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(_error!,
                      style: TextStyle(color: Colors.red.shade800, fontSize: 13)),
                ),
              ]),
            ),

          // Filters
          const Text('Segment Filters',
              style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
          const SizedBox(height: 16),
          _FilterDropdown(
            label: 'Product Type',
            value: _selectedProductType,
            items: kProductTypes,
            onChanged: (v) => setState(() => _selectedProductType = v ?? 'All'),
          ),
          _FilterDropdown(
            label: 'Loan Status',
            value: _selectedLoanStatus,
            items: kLoanStatuses,
            onChanged: (v) => setState(() => _selectedLoanStatus = v ?? 'All'),
          ),
          _FilterDropdown(
            label: 'DPD Bucket',
            value: _selectedDpdBucket,
            items: kDpdBuckets,
            nullable: true,
            onChanged: (v) => setState(() => _selectedDpdBucket = v),
          ),
          _FilterDropdown(
            label: 'Geography',
            value: _selectedGeography ?? 'All',
            items: kGeographies,
            onChanged: (v) => setState(() => _selectedGeography = v),
          ),
          _FilterDropdown(
            label: 'Risk Grade',
            value: _selectedRiskGrade ?? 'All',
            items: kRiskGrades,
            onChanged: (v) => setState(() => _selectedRiskGrade = v),
          ),
          _FilterDropdown(
            label: 'Customer Type',
            value: _selectedCustomerType ?? 'All',
            items: kCustomerTypes,
            onChanged: (v) => setState(() => _selectedCustomerType = v),
          ),
          const SizedBox(height: 8),
          const _FieldLabel('Branch Code (optional)'),
          TextFormField(
            controller: _branchController,
            decoration: const InputDecoration(hintText: 'e.g. BLR_001'),
          ),
          const SizedBox(height: 14),
          const _FieldLabel('Loan Amount Range (optional)'),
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
          const SizedBox(height: 32),
          ElevatedButton.icon(
            onPressed: _loading ? null : _estimate_,
            icon: _loading
                ? const SizedBox(
                    width: 18, height: 18,
                    child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white))
                : const Icon(Icons.calculate_outlined),
            label: Text(_loading ? 'Estimating...' : 'Estimate Reach'),
            style: ElevatedButton.styleFrom(
              minimumSize: const Size.fromHeight(48),
              backgroundColor: AppTheme.primaryColor,
              foregroundColor: Colors.white,
            ),
          ),
        ],
      ),
    );
  }
}

// ── Estimate result card ──────────────────────────────────────────────────────

class _EstimateResultCard extends StatelessWidget {
  final SegmentEstimate estimate;
  const _EstimateResultCard({required this.estimate});

  @override
  Widget build(BuildContext context) {
    final passed = estimate.preCheckPassed;
    final color = passed ? Colors.green.shade700 : Colors.red.shade700;
    final bgColor = passed ? Colors.green.shade50 : Colors.red.shade50;
    final borderColor = passed ? Colors.green.shade300 : Colors.red.shade300;

    return Container(
      margin: const EdgeInsets.only(bottom: 20),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: bgColor,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: borderColor),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(children: [
            Icon(passed ? Icons.verified_outlined : Icons.cancel_outlined,
                color: color, size: 28),
            const SizedBox(width: 12),
            Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(
                _formatCount(estimate.estimatedCount),
                style: TextStyle(
                    fontSize: 28, fontWeight: FontWeight.w800, color: color),
              ),
              Text('estimated eligible customers',
                  style: TextStyle(color: color, fontSize: 12)),
            ]),
          ]),
          if (estimate.warning != null) ...[
            const SizedBox(height: 10),
            Text(estimate.warning!,
                style: TextStyle(color: color, fontSize: 12)),
          ],
          const SizedBox(height: 10),
          Text('Adapter: ${estimate.activeAdapter}',
              style: TextStyle(color: Colors.grey.shade600, fontSize: 11)),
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

// ── Helpers ───────────────────────────────────────────────────────────────────

class _FilterDropdown extends StatelessWidget {
  final String label;
  final String? value;
  final List<String> items;
  final bool nullable;
  final ValueChanged<String?> onChanged;

  const _FilterDropdown({
    required this.label,
    required this.value,
    required this.items,
    required this.onChanged,
    this.nullable = false,
  });

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _FieldLabel(label),
          DropdownButtonFormField<String>(
            initialValue: value,
            decoration: InputDecoration(hintText: 'Select $label'),
            items: [
              if (nullable)
                const DropdownMenuItem<String>(value: null, child: Text('All')),
              ...items.map((t) => DropdownMenuItem(value: t, child: Text(t))),
            ],
            onChanged: onChanged,
          ),
        ],
      ),
    );
  }
}

class _FieldLabel extends StatelessWidget {
  final String text;
  const _FieldLabel(this.text);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 6),
      child: Text(text,
          style: Theme.of(context).textTheme.labelLarge?.copyWith(
              color: Colors.grey.shade700)),
    );
  }
}
