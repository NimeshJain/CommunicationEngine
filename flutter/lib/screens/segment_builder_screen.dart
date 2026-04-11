import 'package:flutter/material.dart';

class SegmentBuilderScreen extends StatefulWidget {
  const SegmentBuilderScreen({super.key});

  @override
  State<SegmentBuilderScreen> createState() => _SegmentBuilderScreenState();
}

class _SegmentBuilderScreenState extends State<SegmentBuilderScreen> {
  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Segment Builder'),
      ),
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                Icons.people_outline,
                size: 80,
                color: Colors.grey.shade400,
              ),
              const SizedBox(height: 20),
              const Text(
                'Advanced segment builder coming soon',
                style: TextStyle(
                  fontSize: 18,
                  fontWeight: FontWeight.w600,
                ),
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 12),
              Text(
                'Build complex customer segments using filters like geography,\n'
                'risk grade, loan amount ranges, and custom attributes.',
                style: TextStyle(
                  fontSize: 13,
                  color: Colors.grey.shade500,
                ),
                textAlign: TextAlign.center,
              ),
            ],
          ),
        ),
      ),
    );
  }
}
