import 'package:flutter/material.dart';

import 'src/api/agriparcelle_api.dart';
import 'src/repositories/offline_repository.dart';
import 'src/services/local_reminder_service.dart';
import 'src/screens/home_screen.dart';
import 'src/storage/local_database.dart';
import 'src/sync/sync_service.dart';
import 'src/widgets/sync_status_banner.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final database = await LocalDatabase.open();
  final gateway = AgriParcelleApi();
  final repository = OfflineRepository(
    database: database,
    gateway: gateway,
  );
  final syncService = SyncService(
    gateway: gateway,
    database: database,
    repository: repository,
  );
  final reminderService = LocalReminderService(repository: repository);
  runApp(AgriParcelleApp(
    repository: repository,
    syncService: syncService,
    reminderService: reminderService,
  ));
}

class AgriParcelleApp extends StatelessWidget {
  const AgriParcelleApp({
    super.key,
    required this.repository,
    required this.syncService,
    required this.reminderService,
  });

  final OfflineRepository repository;
  final SyncService syncService;
  final LocalReminderService reminderService;

  @override
  Widget build(BuildContext context) {
    final colorScheme = ColorScheme.fromSeed(
      seedColor: const Color(0xFF1C5C32),
      brightness: Brightness.light,
    );

    return MaterialApp(
      title: 'AgriParcelle',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorScheme: colorScheme,
        useMaterial3: true,
        scaffoldBackgroundColor: const Color(0xFFF6F4EE),
        appBarTheme: AppBarTheme(
          backgroundColor: colorScheme.primary,
          foregroundColor: colorScheme.onPrimary,
          elevation: 0,
        ),
      ),
      builder: (context, child) => Column(
        children: [
          SafeArea(
            bottom: false,
            child: SyncStatusBanner(syncService: syncService),
          ),
          Expanded(
            child: MediaQuery.removePadding(
              context: context,
              removeTop: true,
              child: child ?? const SizedBox.shrink(),
            ),
          ),
        ],
      ),
      home: HomeScreen(
        repository: repository,
        syncService: syncService,
        reminderService: reminderService,
      ),
    );
  }
}
