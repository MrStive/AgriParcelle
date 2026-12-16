import 'package:agriparcelle_mobile/src/api/agriparcelle_api.dart';
import 'package:agriparcelle_mobile/src/models/crop.dart';
import 'package:agriparcelle_mobile/src/models/farm.dart';
import 'package:agriparcelle_mobile/src/models/health_status.dart';
import 'package:agriparcelle_mobile/src/models/parcel.dart';
import 'package:agriparcelle_mobile/src/models/sync_queue_item.dart';
import 'package:agriparcelle_mobile/src/repositories/offline_repository.dart';
import 'package:agriparcelle_mobile/src/storage/local_database.dart';
import 'package:agriparcelle_mobile/src/sync/sync_service.dart';
import 'package:agriparcelle_mobile/src/widgets/sync_status_banner.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _NoopGateway implements AgriParcelleGateway {
  @override
  Future<HealthStatus> health() async => const HealthStatus(
        status: 'UP',
        service: 'agriparcelle-backend',
        version: '0.1.0',
      );

  @override
  Future<List<Farm>> farms() async => const <Farm>[];

  @override
  Future<List<Crop>> crops() async => const <Crop>[];

  @override
  Future<List<Parcel>> parcels(String farmId) async => const <Parcel>[];

  @override
  Future<List<Map<String, dynamic>>> cropCycles(String parcelId) async =>
      const <Map<String, dynamic>>[];

  @override
  Future<Map<String, dynamic>> cycleYield(String cycleId) async =>
      const <String, dynamic>{};

  @override
  Future<SyncResponse> send(SyncQueueItem item) async =>
      const SyncResponse(200, '{}');
}

void main() {
  testWidgets(
    'displays offline/online status, pending item count, and conflict badge',
    (tester) async {
      final db = await LocalDatabase.inMemoryForTest();
      final repository =
          OfflineRepository(database: db, gateway: _NoopGateway());
      final syncService = SyncService(
        gateway: _NoopGateway(),
        database: db,
        repository: repository,
      );

      syncService.status.value = const SyncStatus(
        isOnline: false,
        pendingCount: 2,
        conflictCount: 0,
      );

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SyncStatusBanner(syncService: syncService),
          ),
        ),
      );

      expect(find.text('Hors-ligne'), findsOneWidget);
      expect(find.text('2 éléments en attente'), findsOneWidget);

      syncService.status.value = const SyncStatus(
        isOnline: true,
        pendingCount: 0,
        conflictCount: 1,
      );
      await tester.pump();

      expect(find.text('En ligne'), findsOneWidget);
      expect(find.text('0 éléments en attente · 1 conflit(s)'), findsOneWidget);

      await syncService.dispose();
      await repository.close();
      await db.close();
    },
  );
}
