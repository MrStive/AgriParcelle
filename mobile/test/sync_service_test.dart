import 'dart:async';
import 'dart:convert';

import 'package:agriparcelle_mobile/src/api/agriparcelle_api.dart';
import 'package:agriparcelle_mobile/src/models/crop.dart';
import 'package:agriparcelle_mobile/src/models/farm.dart';
import 'package:agriparcelle_mobile/src/models/health_status.dart';
import 'package:agriparcelle_mobile/src/models/parcel.dart';
import 'package:agriparcelle_mobile/src/models/sync_queue_item.dart';
import 'package:agriparcelle_mobile/src/repositories/offline_repository.dart';
import 'package:agriparcelle_mobile/src/storage/local_database.dart';
import 'package:agriparcelle_mobile/src/sync/sync_service.dart';
import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:flutter_test/flutter_test.dart';

class _FakeConnectivity implements Connectivity {
  _FakeConnectivity(this._current);

  final StreamController<List<ConnectivityResult>> _controller =
      StreamController<List<ConnectivityResult>>.broadcast();
  List<ConnectivityResult> _current;

  @override
  Future<List<ConnectivityResult>> checkConnectivity() async => _current;

  @override
  Stream<List<ConnectivityResult>> get onConnectivityChanged =>
      _controller.stream;

  void emit(List<ConnectivityResult> next) {
    _current = next;
    _controller.add(next);
  }

  Future<void> dispose() => _controller.close();
}

class _FakeGateway implements AgriParcelleGateway {
  _FakeGateway({this.parcelStatusCode = 201});

  final int parcelStatusCode;
  final List<SyncQueueItem> sentItems = <SyncQueueItem>[];

  @override
  Future<HealthStatus> health() async => const HealthStatus(
        status: 'UP',
        service: 'agriparcelle-backend',
        version: '0.1.0-test',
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
  Future<SyncResponse> send(SyncQueueItem item) async {
    sentItems.add(item);
    if (item.entityType == 'PARCEL') {
      if (parcelStatusCode == 409) {
        return SyncResponse(
          409,
          jsonEncode(<String, dynamic>{
            'code': 'AGRIPARCELLE-409-001',
            'conflictingParcelId': 'existing-parcel-1',
          }),
        );
      }
      return SyncResponse(
        parcelStatusCode,
        jsonEncode(<String, dynamic>{'newId': 'remote-parcel-1'}),
      );
    }
    if (item.entityType == 'CYCLE') {
      return SyncResponse(
        201,
        jsonEncode(<String, dynamic>{'id': 'remote-cycle-1'}),
      );
    }
    return const SyncResponse(200, '{}');
  }
}

void main() {
  final uuidV4Pattern = RegExp(
    r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$',
  );

  const testFarm = Farm(id: 'farm-1', name: 'Ferme Test');
  const testBoundary = [
    GeoPoint(3.860, 11.490),
    GeoPoint(3.860, 11.495),
    GeoPoint(3.865, 11.495),
    GeoPoint(3.865, 11.490),
  ];

  test(
    'queues offline parcel with UUID v4 key and drains dependent cycle on reconnect',
    () async {
      final db = await LocalDatabase.inMemoryForTest();
      final connectivity = _FakeConnectivity([ConnectivityResult.none]);
      final gateway = _FakeGateway();
      final repository = OfflineRepository(database: db, gateway: gateway);
      final syncService = SyncService(
        gateway: gateway,
        database: db,
        repository: repository,
        connectivity: connectivity,
      );

      await db.saveFarm(testFarm);
      await syncService.start();

      expect(syncService.status.value.isOnline, isFalse);
      expect(syncService.status.value.pendingCount, 0);

      final parcel = await repository.createParcel(
        farmId: testFarm.id,
        name: 'Parcelle Hors-Ligne',
        cropType: 'MAIZE',
        boundary: testBoundary,
      );
      await repository.createCropCycle(
        parcel: parcel,
        crop: const Crop(
          id: 'crop-maize',
          name: 'Maïs',
          averageCycleDays: 120,
          theoreticalYieldKgPerHa: 4500,
        ),
        season: 'GRANDE_SAISON_2026',
        startDate: DateTime(2026, 3, 15),
        variety: 'CMS 8704',
        sownAreaHa: parcel.areaHectares,
        yieldTargetKgPerHa: 4500,
      );

      final queuedBeforeSync = await db.allQueueItems();
      expect(queuedBeforeSync, hasLength(2));
      expect(
        queuedBeforeSync.map((item) => item.state),
        everyElement(SyncState.pendingSync),
      );
      for (final item in queuedBeforeSync) {
        expect(uuidV4Pattern.hasMatch(item.idempotencyKey), isTrue);
      }

      connectivity.emit([ConnectivityResult.wifi]);
      await Future<void>.delayed(const Duration(milliseconds: 50));

      expect(gateway.sentItems, hasLength(2));
      expect(gateway.sentItems[0].entityType, 'PARCEL');
      expect(gateway.sentItems[0].path, '/api/v1/farms/farm-1/parcels');
      expect(gateway.sentItems[1].entityType, 'CYCLE');
      expect(gateway.sentItems[1].path, '/api/v1/parcels/remote-parcel-1/cycles');

      final queuedAfterSync = await db.allQueueItems();
      expect(
        queuedAfterSync.map((item) => item.state),
        everyElement(SyncState.synced),
      );
      expect(syncService.status.value.isOnline, isTrue);
      expect(syncService.status.value.pendingCount, 0);
      expect(syncService.status.value.conflictCount, 0);

      await syncService.dispose();
      await repository.close();
      await connectivity.dispose();
      await db.close();
    },
  );

  test('marks parcel and sync_queue item as CONFLICT on HTTP 409', () async {
    final db = await LocalDatabase.inMemoryForTest();
    final connectivity = _FakeConnectivity([ConnectivityResult.none]);
    final gateway = _FakeGateway(parcelStatusCode: 409);
    final repository = OfflineRepository(database: db, gateway: gateway);
    final syncService = SyncService(
      gateway: gateway,
      database: db,
      repository: repository,
      connectivity: connectivity,
    );

    await db.saveFarm(testFarm);
    await syncService.start();

    await repository.createParcel(
      farmId: testFarm.id,
      name: 'Parcelle Chevauchante',
      cropType: 'COCOA',
      boundary: testBoundary,
    );

    connectivity.emit([ConnectivityResult.mobile]);
    await Future<void>.delayed(const Duration(milliseconds: 50));

    final items = await db.allQueueItems();
    expect(items, hasLength(1));
    expect(items.first.state, SyncState.conflict);

    final parcels = await db.getParcels(testFarm.id);
    expect(parcels, hasLength(1));
    expect(parcels.first.syncStatus, 'CONFLICT');
    expect(syncService.status.value.conflictCount, 1);
    expect(syncService.status.value.pendingCount, 0);

    await syncService.dispose();
    await repository.close();
    await connectivity.dispose();
    await db.close();
  });
}
