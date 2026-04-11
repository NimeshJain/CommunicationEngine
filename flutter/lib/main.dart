import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import 'theme/app_theme.dart';
import 'services/api_service.dart';
import 'screens/home_shell.dart';
import 'screens/campaign_wizard_screen.dart';
import 'screens/campaign_monitor_screen.dart';
import 'screens/segment_builder_screen.dart';
import 'screens/admin_datasource_screen.dart';
import 'screens/settings_screen.dart';
import 'screens/ivr_config_screen.dart';
import 'screens/sms_config_screen.dart';
import 'screens/whatsapp_config_screen.dart';
import 'screens/email_config_screen.dart';

void main() {
  runApp(const NBFCCampaignApp());
}

class NBFCCampaignApp extends StatelessWidget {
  const NBFCCampaignApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MultiProvider(
      providers: [
        ChangeNotifierProvider<ApiService>(
          create: (_) => ApiService(),
        ),
      ],
      child: MaterialApp(
        title: 'NBFC Comm Engine',
        debugShowCheckedModeBanner: false,
        theme: AppTheme.lightTheme,
        initialRoute: '/',
        routes: {
          '/':                   (context) => const HomeShell(),
          '/campaign/new':       (context) => const CampaignWizardScreen(),
          '/campaign/monitor':   (context) => const CampaignMonitorScreen(),
          '/segment/builder':    (context) => const SegmentBuilderScreen(),
          '/admin/datasource':   (context) => const AdminDataSourceScreen(),
          '/admin/ivr':          (context) => const IvrConfigScreen(),
          '/admin/sms':          (context) => const SmsConfigScreen(),
          '/admin/whatsapp':     (context) => const WhatsAppConfigScreen(),
          '/admin/email':        (context) => const EmailConfigScreen(),
          '/settings':           (context) => const SettingsScreen(),
        },
      ),
    );
  }
}
