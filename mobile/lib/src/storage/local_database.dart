import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:drift/drift.dart';
import 'package:drift/native.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';

import '../models/farm.dart';
import '../models/crop.dart';
import '../models/crop_cycle.dart';
import '../models/harvest.dart';
import '../models/parcel.dart';
import '../models/planned_reminder.dart';
import '../models/sync_queue_item.dart';

class LocalDatabase extends GeneratedDatabase {
  LocalDatabase(QueryExecutor executor) : super(executor);

  static const _keyName = 'agriparcelle.sqlite.encryption-key';
  static const _secureStorage = FlutterSecureStorage();

  @override
  int get schemaVersion => 2;

  @override
  Iterable<TableInfo<Table, Object?>> get allTables => const [];

  @override
  Iterable<DatabaseSchemaEntity> get allSchemaEntities => const [];

  static Future<LocalDatabase> open() async {
    final directory = await getApplicationSupportDirectory();
    final key = await _loadOrCreateKey();
    final database = LocalDatabase(
      NativeDatabase.createInBackground(
        File(p.join(directory.path, 'agriparcelle.sqlite')),
        setup: (db) {
          db.execute('PRAGMA key = "x\'$key\'"');
          final cipherVersion = db.select('PRAGMA cipher_version');
          if (cipherVersion.isEmpty) {
            throw StateError('SQLCipher is required to open the local database.');
          }
          db.execute('PRAGMA foreign_keys = ON');
        },
      ),
    );
    await database.customSelect('SELECT 1').get();
    return database;
  }

  static Future<LocalDatabase> inMemoryForTest({
    bool requireCipher = false,
    String? encryptionKey,
  }) async {
    final key =
        encryptionKey ?? (requireCipher ? await _loadOrCreateKey() : null);
    final database = LocalDatabase(
      NativeDatabase.memory(
        setup: (db) {
          if (key != null) {
            db.execute('PRAGMA key = "x\'$key\'"');
          }
          if (requireCipher && db.select('PRAGMA cipher_version').isEmpty) {
            throw StateError('SQLCipher is required to open the local database.');
          }
          db.execute('PRAGMA foreign_keys = ON');
        },
      ),
    );
    await database.customSelect('SELECT 1').get();
    return database;
  }

  static Future<String> _loadOrCreateKey() async {
    final storedKey = await _secureStorage.read(key: _keyName);
    if (storedKey != null) return storedKey;

    final random = Random.secure();
    final key = List.generate(
      32,
      (_) => random.nextInt(256).toRadixString(16).padLeft(2, '0'),
    ).join();
    await _secureStorage.write(key: _keyName, value: key);
    return key;
  }

  @override
  MigrationStrategy get migration => MigrationStrategy(
        onCreate: (migrator) async {
          for (final statement in _schema) {
            await customStatement(statement);
          }
        },
        onUpgrade: (migrator, from, to) async {
          if (from < 2) {
            for (final statement in _upgradeFrom1) {
              await customStatement(statement);
            }
          }
        },
        beforeOpen: (details) async {
          await customStatement('PRAGMA foreign_keys = ON');
        },
      );

  static const _schema = [
    '''
    CREATE TABLE farms (
      id TEXT PRIMARY KEY NOT NULL,
      name TEXT NOT NULL,
      description TEXT,
      region TEXT,
      city TEXT,
      area_hectares REAL,
      owner_id TEXT
    )
    ''',
    '''
    CREATE TABLE crops (
      id TEXT PRIMARY KEY NOT NULL,
      name TEXT NOT NULL,
      code TEXT,
      variety TEXT,
      average_cycle_days INTEGER,
      theoretical_yield_kg_per_ha REAL,
      payload_json TEXT NOT NULL
    )
    ''',
    '''
    CREATE TABLE parcels (
      id TEXT PRIMARY KEY NOT NULL,
      remote_id TEXT,
      farm_id TEXT NOT NULL REFERENCES farms(id) ON DELETE CASCADE,
      name TEXT NOT NULL,
      crop_type TEXT,
      parcel_status TEXT NOT NULL DEFAULT 'ACTIVE',
      soil_type TEXT,
      area_hectares REAL NOT NULL,
      perimeter_m REAL,
      boundary_json TEXT NOT NULL,
      sync_status TEXT NOT NULL DEFAULT 'SYNCED'
    )
    ''',
    '''
    CREATE TABLE crop_cycles (
      id TEXT PRIMARY KEY NOT NULL,
      remote_id TEXT,
      parcel_id TEXT NOT NULL REFERENCES parcels(id) ON DELETE CASCADE,
      crop_type TEXT NOT NULL,
      started_at TEXT,
      ended_at TEXT,
      sown_area_ha REAL NOT NULL DEFAULT 0,
      yield_target_kg_per_ha REAL,
      expected_yield_kg REAL,
      sync_status TEXT NOT NULL DEFAULT 'SYNCED',
      reminder_id INTEGER,
      payload_json TEXT NOT NULL
    )
    ''',
    '''
    CREATE TABLE cultural_stages (
      id TEXT PRIMARY KEY NOT NULL,
      remote_id TEXT,
      cycle_id TEXT NOT NULL REFERENCES crop_cycles(id) ON DELETE CASCADE,
      name TEXT NOT NULL,
      occurred_at TEXT,
      cost REAL NOT NULL DEFAULT 0,
      status TEXT NOT NULL DEFAULT 'PENDING',
      description TEXT,
      latitude REAL,
      longitude REAL,
      sync_status TEXT NOT NULL DEFAULT 'SYNCED',
      payload_json TEXT NOT NULL
    )
    ''',
    '''
    CREATE TABLE pending_photos (
      id TEXT PRIMARY KEY NOT NULL,
      stage_id TEXT NOT NULL,
      local_path TEXT NOT NULL,
      captured_at TEXT NOT NULL,
      latitude REAL,
      longitude REAL,
      sync_status TEXT NOT NULL DEFAULT 'PENDING_SYNC'
    )
    ''',
    '''
    CREATE TABLE sync_queue (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      entity_type TEXT NOT NULL,
      entity_id TEXT NOT NULL,
      http_method TEXT NOT NULL,
      resource_path TEXT NOT NULL,
      payload_json TEXT NOT NULL,
      photo_path TEXT,
      depends_on_idempotency_key TEXT,
      idempotency_key TEXT NOT NULL UNIQUE,
      status TEXT NOT NULL CHECK (status IN ('PENDING_SYNC', 'SYNCED', 'CONFLICT')),
      created_at TEXT NOT NULL,
      attempts INTEGER NOT NULL DEFAULT 0,
      last_error TEXT,
      synced_at TEXT
    )
    ''',
    '''
    CREATE TABLE harvests (
      id TEXT PRIMARY KEY NOT NULL,
      remote_id TEXT,
      cycle_id TEXT NOT NULL REFERENCES crop_cycles(id) ON DELETE CASCADE,
      harvest_date TEXT NOT NULL,
      gross_weight_kg REAL NOT NULL,
      sorting_loss_kg REAL NOT NULL DEFAULT 0,
      moisture_percent REAL,
      quality_grade TEXT,
      notes TEXT,
      sync_status TEXT NOT NULL DEFAULT 'PENDING_SYNC'
    )
    ''',
    '''
    CREATE TABLE local_reminders (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      cycle_id TEXT NOT NULL REFERENCES crop_cycles(id) ON DELETE CASCADE,
      stage_name TEXT NOT NULL,
      due_at TEXT NOT NULL,
      notification_id INTEGER NOT NULL UNIQUE,
      status TEXT NOT NULL DEFAULT 'PENDING',
      notified_at TEXT
    )
    ''',
    'CREATE UNIQUE INDEX reminder_cycle_stage_idx ON local_reminders(cycle_id, stage_name)',
    'CREATE INDEX sync_queue_status_idx ON sync_queue(status, created_at)',
    'CREATE INDEX parcels_farm_idx ON parcels(farm_id)',
    'CREATE UNIQUE INDEX parcels_remote_idx ON parcels(remote_id) WHERE remote_id IS NOT NULL',
    'CREATE UNIQUE INDEX IF NOT EXISTS cycles_remote_idx ON crop_cycles(remote_id) WHERE remote_id IS NOT NULL',
    'CREATE INDEX cycles_parcel_idx ON crop_cycles(parcel_id)',
    'CREATE INDEX stages_cycle_idx ON cultural_stages(cycle_id)',
    'CREATE INDEX harvests_cycle_idx ON harvests(cycle_id)',
    'CREATE INDEX reminders_due_idx ON local_reminders(status, due_at)',
  ];

  static const _upgradeFrom1 = [
    'ALTER TABLE crop_cycles ADD COLUMN sown_area_ha REAL NOT NULL DEFAULT 0',
    'ALTER TABLE crop_cycles ADD COLUMN yield_target_kg_per_ha REAL',
    'ALTER TABLE crop_cycles ADD COLUMN expected_yield_kg REAL',
    "ALTER TABLE crop_cycles ADD COLUMN sync_status TEXT NOT NULL DEFAULT 'SYNCED'",
    'ALTER TABLE crop_cycles ADD COLUMN reminder_id INTEGER',
    'ALTER TABLE cultural_stages ADD COLUMN cost REAL NOT NULL DEFAULT 0',
    "ALTER TABLE cultural_stages ADD COLUMN status TEXT NOT NULL DEFAULT 'PENDING'",
    'ALTER TABLE cultural_stages ADD COLUMN description TEXT',
    'ALTER TABLE cultural_stages ADD COLUMN latitude REAL',
    'ALTER TABLE cultural_stages ADD COLUMN longitude REAL',
    "ALTER TABLE cultural_stages ADD COLUMN sync_status TEXT NOT NULL DEFAULT 'SYNCED'",
    'ALTER TABLE sync_queue ADD COLUMN depends_on_idempotency_key TEXT',
    'CREATE TABLE crops (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, code TEXT, variety TEXT, average_cycle_days INTEGER, theoretical_yield_kg_per_ha REAL, payload_json TEXT NOT NULL)',
    'CREATE TABLE harvests (id TEXT PRIMARY KEY NOT NULL, remote_id TEXT, cycle_id TEXT NOT NULL REFERENCES crop_cycles(id) ON DELETE CASCADE, harvest_date TEXT NOT NULL, gross_weight_kg REAL NOT NULL, sorting_loss_kg REAL NOT NULL DEFAULT 0, moisture_percent REAL, quality_grade TEXT, notes TEXT, sync_status TEXT NOT NULL DEFAULT \'PENDING_SYNC\')',
    'CREATE TABLE local_reminders (id INTEGER PRIMARY KEY AUTOINCREMENT, cycle_id TEXT NOT NULL REFERENCES crop_cycles(id) ON DELETE CASCADE, stage_name TEXT NOT NULL, due_at TEXT NOT NULL, notification_id INTEGER NOT NULL UNIQUE, status TEXT NOT NULL DEFAULT \'PENDING\', notified_at TEXT)',
    'CREATE INDEX cycles_parcel_idx ON crop_cycles(parcel_id)',
    'CREATE INDEX stages_cycle_idx ON cultural_stages(cycle_id)',
    'CREATE INDEX harvests_cycle_idx ON harvests(cycle_id)',
    'CREATE INDEX reminders_due_idx ON local_reminders(status, due_at)',
    'CREATE UNIQUE INDEX IF NOT EXISTS parcels_remote_idx ON parcels(remote_id) WHERE remote_id IS NOT NULL',
    'CREATE UNIQUE INDEX IF NOT EXISTS cycles_remote_idx ON crop_cycles(remote_id) WHERE remote_id IS NOT NULL',
    'CREATE UNIQUE INDEX reminder_cycle_stage_idx ON local_reminders(cycle_id, stage_name)',
  ];

  Future<List<Farm>> getFarms() async {
    final rows = await customSelect('SELECT * FROM farms ORDER BY name').get();
    return rows
        .map(
          (row) => Farm(
            id: row.data['id'] as String,
            name: row.data['name'] as String,
            description: row.data['description'] as String?,
            region: row.data['region'] as String?,
            city: row.data['city'] as String?,
            areaHectares: (row.data['area_hectares'] as num?)?.toDouble(),
            ownerId: row.data['owner_id'] as String?,
          ),
        )
        .toList(growable: false);
  }

  Future<List<Parcel>> getParcels(String farmId) async {
    final rows = await customSelect(
      'SELECT * FROM parcels WHERE farm_id = ? ORDER BY name',
      variables: [Variable<String>(farmId)],
    ).get();
    return rows.map(_parcelFromRow).toList(growable: false);
  }

  Parcel _parcelFromRow(QueryRow row) {
    final boundary = (jsonDecode(row.data['boundary_json'] as String) as List)
        .cast<List<dynamic>>()
        .map(
          (point) => GeoPoint(
            (point[0] as num).toDouble(),
            (point[1] as num).toDouble(),
          ),
        )
        .toList(growable: false);
    return Parcel(
      id: row.data['id'] as String,
      remoteId: row.data['remote_id'] as String?,
      farmId: row.data['farm_id'] as String,
      name: row.data['name'] as String,
      cropType: row.data['crop_type'] as String?,
      areaHectares: (row.data['area_hectares'] as num).toDouble(),
      perimeterMeters: (row.data['perimeter_m'] as num?)?.toDouble(),
      soilType: row.data['soil_type'] as String?,
      parcelStatus: row.data['parcel_status'] as String,
      boundary: boundary,
      syncStatus: row.data['sync_status'] as String,
    );
  }

  Future<void> saveFarm(Farm farm) async {
    await customInsert(
        '''
        INSERT INTO farms(id, name, description, region, city, area_hectares, owner_id)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(id) DO UPDATE SET
          name = excluded.name,
          description = excluded.description,
          region = excluded.region,
          city = excluded.city,
          area_hectares = excluded.area_hectares,
          owner_id = excluded.owner_id
        ''',
        variables: [
          Variable<String>(farm.id),
          Variable<String>(farm.name),
          Variable<String>(farm.description),
          Variable<String>(farm.region),
          Variable<String>(farm.city),
          Variable<double>(farm.areaHectares),
          Variable<String>(farm.ownerId),
        ],
      );
  }

  Future<String> saveParcel(Parcel parcel) async {
    if (parcel.remoteId != null) {
      final existing = await customSelect(
        'SELECT id FROM parcels WHERE remote_id = ?',
        variables: [Variable<String>(parcel.remoteId)],
      ).get();
      if (existing.isNotEmpty) {
        final localId = existing.first.data['id'] as String;
        if (localId != parcel.id) {
          await customUpdate(
            '''
            UPDATE parcels SET
              remote_id = ?, farm_id = ?, name = ?, crop_type = ?,
              parcel_status = ?, soil_type = ?, area_hectares = ?,
              perimeter_m = ?, boundary_json = ?, sync_status = ?
            WHERE id = ?
            ''',
            variables: [
              Variable<String>(parcel.remoteId),
              Variable<String>(parcel.farmId),
              Variable<String>(parcel.name),
              Variable<String>(parcel.cropType),
              Variable<String>(parcel.parcelStatus),
              Variable<String>(parcel.soilType),
              Variable<double>(parcel.areaHectares),
              Variable<double>(parcel.perimeterMeters),
              Variable<String>(jsonEncode(
                parcel.boundary
                    .map((point) => [point.latitude, point.longitude])
                    .toList(),
              )),
              Variable<String>(parcel.syncStatus),
              Variable<String>(localId),
            ],
          );
          return localId;
        }
      }
    }

    await customInsert(
        '''
        INSERT INTO parcels(
          id, remote_id, farm_id, name, crop_type, parcel_status, soil_type,
          area_hectares, perimeter_m, boundary_json, sync_status
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(id) DO UPDATE SET
          remote_id = excluded.remote_id,
          name = excluded.name,
          crop_type = excluded.crop_type,
          parcel_status = excluded.parcel_status,
          soil_type = excluded.soil_type,
          area_hectares = excluded.area_hectares,
          perimeter_m = excluded.perimeter_m,
          boundary_json = excluded.boundary_json,
          sync_status = excluded.sync_status
        ''',
        variables: [
          Variable<String>(parcel.id),
          Variable<String>(parcel.remoteId),
          Variable<String>(parcel.farmId),
          Variable<String>(parcel.name),
          Variable<String>(parcel.cropType),
          Variable<String>(parcel.parcelStatus),
          Variable<String>(parcel.soilType),
          Variable<double>(parcel.areaHectares),
          Variable<double>(parcel.perimeterMeters),
          Variable<String>(jsonEncode(
            parcel.boundary.map((point) => [point.latitude, point.longitude]).toList(),
          )),
          Variable<String>(parcel.syncStatus),
        ],
      );
    return parcel.id;
  }

  Future<int> pendingCount() async {
    final row = await customSelect(
      "SELECT COUNT(*) AS count FROM sync_queue WHERE status = 'PENDING_SYNC'",
    ).getSingle();
    return row.data['count'] as int;
  }

  Future<List<Crop>> getCrops() async {
    final rows = await customSelect('SELECT * FROM crops ORDER BY name').get();
    return rows
        .map(
          (row) => Crop(
            id: row.data['id'] as String,
            name: row.data['name'] as String,
            code: row.data['code'] as String?,
            variety: row.data['variety'] as String?,
            averageCycleDays: (row.data['average_cycle_days'] as num?)?.toInt(),
            theoreticalYieldKgPerHa:
                (row.data['theoretical_yield_kg_per_ha'] as num?)?.toDouble(),
          ),
        )
        .toList(growable: false);
  }

  Future<void> saveCrops(List<Crop> crops) async {
    await transaction(() async {
      for (final crop in crops) {
        await customInsert(
          '''
          INSERT INTO crops(
            id, name, code, variety, average_cycle_days,
            theoretical_yield_kg_per_ha, payload_json
          ) VALUES (?, ?, ?, ?, ?, ?, ?)
          ON CONFLICT(id) DO UPDATE SET
            name = excluded.name, code = excluded.code,
            variety = excluded.variety,
            average_cycle_days = excluded.average_cycle_days,
            theoretical_yield_kg_per_ha = excluded.theoretical_yield_kg_per_ha,
            payload_json = excluded.payload_json
          ''',
          variables: [
            Variable<String>(crop.id),
            Variable<String>(crop.name),
            Variable<String>(crop.code),
            Variable<String>(crop.variety),
            Variable<int>(crop.averageCycleDays),
            Variable<double>(crop.theoreticalYieldKgPerHa),
            Variable<String>(jsonEncode({
              'id': crop.id,
              'name': crop.name,
              'code': crop.code,
              'variety': crop.variety,
              'averageCycleDays': crop.averageCycleDays,
              'theoreticalYieldKgPerHa': crop.theoreticalYieldKgPerHa,
            })),
          ],
        );
      }
    });
  }

  Future<List<CropCycle>> getCycles(String parcelId) async {
    final rows = await customSelect(
      'SELECT * FROM crop_cycles WHERE parcel_id = ? ORDER BY started_at DESC',
      variables: [Variable<String>(parcelId)],
    ).get();
    return rows.map((row) {
      final payload = jsonDecode(row.data['payload_json'] as String)
          as Map<String, dynamic>;
      return CropCycle(
        id: row.data['id'] as String,
        parcelId: parcelId,
        cropId: row.data['crop_type'] as String,
        cropName: payload['cropName'] as String? ??
            payload['label'] as String? ??
            'Culture',
        season: payload['season'] as String? ?? '',
        startDate: DateTime.parse(row.data['started_at'] as String),
        endDate: row.data['ended_at'] == null
            ? null
            : DateTime.tryParse(row.data['ended_at'] as String),
        variety: payload['variety'] as String?,
        sownAreaHa: (row.data['sown_area_ha'] as num).toDouble(),
        yieldTargetKgPerHa:
            (row.data['yield_target_kg_per_ha'] as num?)?.toDouble(),
        expectedYieldKg:
            (row.data['expected_yield_kg'] as num?)?.toDouble(),
        stages: (payload['stages'] as List?)
                ?.whereType<Map<String, dynamic>>()
                .toList(growable: false) ??
            const [],
        syncStatus: row.data['sync_status'] as String,
      );
    }).toList(growable: false);
  }

  Future<String> localCycleId(String remoteId) async {
    final rows = await customSelect(
      'SELECT id FROM crop_cycles WHERE remote_id = ?',
      variables: [Variable<String>(remoteId)],
    ).get();
    return rows.isEmpty ? remoteId : rows.first.data['id'] as String;
  }

  Future<List<Harvest>> getHarvests(String cycleId) async {
    final rows = await customSelect(
      'SELECT * FROM harvests WHERE cycle_id = ? ORDER BY harvest_date',
      variables: [Variable<String>(cycleId)],
    ).get();
    return rows
        .map(
          (row) => Harvest(
            id: row.data['id'] as String,
            cycleId: cycleId,
            harvestDate: DateTime.parse(row.data['harvest_date'] as String),
            grossWeightKg:
                (row.data['gross_weight_kg'] as num).toDouble(),
            sortingLossKg:
                (row.data['sorting_loss_kg'] as num).toDouble(),
            moisturePercent:
                (row.data['moisture_percent'] as num?)?.toDouble(),
            qualityGrade: row.data['quality_grade'] as String?,
            notes: row.data['notes'] as String?,
            syncStatus: row.data['sync_status'] as String,
          ),
        )
        .toList(growable: false);
  }

  Future<List<CulturalStage>> getCulturalStages(String cycleId) async {
    final rows = await customSelect(
      'SELECT * FROM cultural_stages WHERE cycle_id = ? ORDER BY occurred_at, id',
      variables: [Variable<String>(cycleId)],
    ).get();
    return rows.map((row) {
      final payload =
          jsonDecode(row.data['payload_json'] as String) as Map<String, dynamic>;
      return CulturalStage(
        id: row.data['id'] as String,
        cycleId: cycleId,
        name: row.data['name'] as String,
        occurredAt: DateTime.tryParse(
              row.data['occurred_at'] as String? ?? '',
            ) ??
            DateTime.now(),
        cost: (row.data['cost'] as num).toDouble(),
        inputs: (payload['inputs'] as List?)
                ?.whereType<Map<String, dynamic>>()
                .toList(growable: false) ??
            const [],
        status: row.data['status'] as String,
        description: row.data['description'] as String?,
        latitude: (row.data['latitude'] as num?)?.toDouble(),
        longitude: (row.data['longitude'] as num?)?.toDouble(),
        syncStatus: row.data['sync_status'] as String,
      );
    }).toList(growable: false);
  }

  Future<void> saveHarvests(
    String localCycleId,
    List<Map<String, dynamic>> harvests,
  ) async {
    await transaction(() async {
      for (final harvest in harvests) {
        final remoteId = harvest['id'].toString();
        await customInsert(
          '''
          INSERT INTO harvests(
            id, remote_id, cycle_id, harvest_date, gross_weight_kg,
            sorting_loss_kg, moisture_percent, quality_grade, notes, sync_status
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'SYNCED')
          ON CONFLICT(id) DO UPDATE SET
            remote_id = excluded.remote_id,
            cycle_id = excluded.cycle_id,
            harvest_date = excluded.harvest_date,
            gross_weight_kg = excluded.gross_weight_kg,
            sorting_loss_kg = excluded.sorting_loss_kg,
            quality_grade = excluded.quality_grade,
            notes = excluded.notes,
            sync_status = 'SYNCED'
          ''',
          variables: [
            Variable<String>(remoteId),
            Variable<String>(remoteId),
            Variable<String>(localCycleId),
            Variable<String>(harvest['harvestDate']?.toString()),
            Variable<double>((harvest['grossWeightKg'] as num).toDouble()),
            Variable<double>(
              (harvest['sortingLossKg'] as num?)?.toDouble() ?? 0,
            ),
            Variable<double>(
              (harvest['moisturePercent'] as num?)?.toDouble(),
            ),
            Variable<String>(harvest['qualityGrade']?.toString()),
            Variable<String>(harvest['notes']?.toString()),
          ],
        );
      }
    });
  }

  Future<double> getProductionCost(String cycleId) async {
    final row = await customSelect(
      '''
      SELECT
        COALESCE((SELECT SUM(cost) FROM cultural_stages
          WHERE cycle_id = ? AND sync_status != 'CONFLICT'), 0) +
        COALESCE((SELECT SUM(CAST(json_extract(value, '$.cost') AS REAL))
          FROM cultural_stages, json_each(cultural_stages.payload_json, '$.inputs')
          WHERE cultural_stages.cycle_id = ? AND cultural_stages.sync_status != 'CONFLICT'), 0)
        AS total
      ''',
      variables: [Variable<String>(cycleId), Variable<String>(cycleId)],
    ).getSingle();
    return (row.data['total'] as num?)?.toDouble() ?? 0;
  }

  Future<List<PlannedReminder>> getPendingReminders() async {
    final rows = await customSelect(
      '''
      SELECT r.id, r.cycle_id, r.stage_name, r.due_at, r.notification_id,
             r.notified_at, c.parcel_id, p.name AS parcel_name
      FROM local_reminders r
      JOIN crop_cycles c ON c.id = r.cycle_id
      JOIN parcels p ON p.id = c.parcel_id
      WHERE r.status = 'PENDING' AND c.sync_status != 'CONFLICT'
        AND NOT EXISTS (
          SELECT 1 FROM cultural_stages s
          WHERE s.cycle_id = c.id AND s.name = r.stage_name
            AND s.status = 'COMPLETED'
        )
      ORDER BY r.due_at
      ''',
    ).get();
    return rows
        .map(
          (row) => PlannedReminder(
            stageId: row.data['id'].toString(),
            cycleId: row.data['cycle_id'] as String,
            parcelId: row.data['parcel_id'] as String,
            parcelName: row.data['parcel_name'] as String,
            stageName: row.data['stage_name'] as String,
            dueAt: DateTime.parse(row.data['due_at'] as String),
            status: 'PENDING',
            notificationId: row.data['notification_id'] as int,
            notifiedAt: row.data['notified_at'] == null
                ? null
                : DateTime.parse(row.data['notified_at'] as String),
          ),
        )
        .toList(growable: false);
  }

  Future<void> markReminderDone(String cycleId, String stageName) async {
    await customUpdate(
        "UPDATE local_reminders SET status = 'DONE' WHERE cycle_id = ? AND stage_name = ?",
        variables: [Variable<String>(cycleId), Variable<String>(stageName)],
      );
  }

  Future<void> markReminderNotified(int notificationId) async {
    await customUpdate(
        'UPDATE local_reminders SET notified_at = ? WHERE notification_id = ?',
        variables: [
          Variable<String>(DateTime.now().toUtc().toIso8601String()),
          Variable<int>(notificationId),
        ],
      );
  }

  Future<int> conflictCount() async {
    final row = await customSelect(
      "SELECT COUNT(*) AS count FROM sync_queue WHERE status = 'CONFLICT'",
    ).getSingle();
    return row.data['count'] as int;
  }

  Future<List<SyncQueueItem>> pendingItems() async {
    final rows = await customSelect(
      '''
      SELECT q.*
      FROM sync_queue q
      LEFT JOIN sync_queue parent
        ON parent.idempotency_key = q.depends_on_idempotency_key
      WHERE q.status = 'PENDING_SYNC'
        AND (q.depends_on_idempotency_key IS NULL OR parent.status = 'SYNCED')
      ORDER BY q.created_at, q.id
      ''',
    ).get();
    final items = <SyncQueueItem>[];
    for (final row in rows) {
      final item = _syncItemFromRow(row);
      if (item.dependsOnIdempotencyKey != null) {
        final parentRows = await customSelect(
          'SELECT entity_type, entity_id FROM sync_queue WHERE idempotency_key = ?',
          variables: [Variable<String>(item.dependsOnIdempotencyKey)],
        ).get();
        if (parentRows.isEmpty) continue;
        final parentType = parentRows.first.data['entity_type'] as String;
        final parentId = parentRows.first.data['entity_id'] as String;
        final tableAndColumn = switch (parentType) {
          'PARCEL' => ('parcels', 'remote_id'),
          'CYCLE' => ('crop_cycles', 'remote_id'),
          'STAGE' => ('cultural_stages', 'remote_id'),
          _ => (null, null),
        };
        if (tableAndColumn.$1 == null) continue;
        final mapped = await customSelect(
          'SELECT ${tableAndColumn.$2} AS remote_id FROM ${tableAndColumn.$1} WHERE id = ?',
          variables: [Variable<String>(parentId)],
        ).get();
        if (mapped.isEmpty || mapped.first.data['remote_id'] == null) continue;
        final remoteId = mapped.first.data['remote_id'] as String;
        items.add(
          SyncQueueItem(
            id: item.id,
            entityType: item.entityType,
            entityId: item.entityId,
            method: item.method,
            path: item.path.replaceFirst(parentId, remoteId),
            payload: item.payload,
            photoPath: item.photoPath,
            idempotencyKey: item.idempotencyKey,
            state: item.state,
            dependsOnIdempotencyKey: item.dependsOnIdempotencyKey,
          ),
        );
      } else {
        items.add(item);
      }
    }
    return items;
  }

  Future<List<SyncQueueItem>> allQueueItems() async {
    final rows = await customSelect(
      'SELECT * FROM sync_queue ORDER BY id',
    ).get();
    return rows.map(_syncItemFromRow).toList(growable: false);
  }

  SyncQueueItem _syncItemFromRow(QueryRow row) => SyncQueueItem(
        id: row.data['id'] as int,
        entityType: row.data['entity_type'] as String,
        entityId: row.data['entity_id'] as String,
        method: row.data['http_method'] as String,
        path: row.data['resource_path'] as String,
        payload: row.data['payload_json'] as String,
        photoPath: row.data['photo_path'] as String?,
        idempotencyKey: row.data['idempotency_key'] as String,
        state: SyncState.values.firstWhere(
          (state) => state.value == row.data['status'],
        ),
        dependsOnIdempotencyKey:
            row.data['depends_on_idempotency_key'] as String?,
      );

  Future<void> enqueueParcel({
    required Parcel parcel,
    required String payload,
    required String idempotencyKey,
  }) async {
    await transaction(() async {
      await saveParcel(parcel);
      await customInsert(
        '''
        INSERT INTO sync_queue(
          entity_type, entity_id, http_method, resource_path, payload_json,
          idempotency_key, status, created_at
        ) VALUES ('PARCEL', ?, 'POST', ?, ?, ?, 'PENDING_SYNC', ?)
        ''',
        variables: [
          Variable<String>(parcel.id),
          Variable<String>('/api/v1/farms/${parcel.farmId}/parcels'),
          Variable<String>(payload),
          Variable<String>(idempotencyKey),
          Variable<String>(DateTime.now().toUtc().toIso8601String()),
        ],
      );
    });
  }

  Future<void> enqueueCropCycle({
    required CropCycle cycle,
    required String payload,
    required String idempotencyKey,
    required List<Map<String, dynamic>> plannedStages,
  }) async {
    await transaction(() async {
      final parcelRows = await customSelect(
        'SELECT remote_id FROM parcels WHERE id = ?',
        variables: [Variable<String>(cycle.parcelId)],
      ).get();
      if (parcelRows.isEmpty) {
        throw StateError('The selected parcel is not stored locally.');
      }
      final remoteParcelId = parcelRows.first.data['remote_id'] as String?;
      String? parentKey;
      var parcelRouteId = remoteParcelId ?? cycle.parcelId;
      if (remoteParcelId == null) {
        final queueRows = await customSelect(
          '''
          SELECT idempotency_key FROM sync_queue
          WHERE entity_type = 'PARCEL' AND entity_id = ?
            AND status = 'PENDING_SYNC'
          ORDER BY id DESC LIMIT 1
          ''',
          variables: [Variable<String>(cycle.parcelId)],
        ).get();
        if (queueRows.isEmpty) {
          throw StateError('The parcel must be synced before its crop cycle.');
        }
        parentKey = queueRows.first.data['idempotency_key'] as String;
      }

      await customInsert(
        '''
        INSERT INTO crop_cycles(
          id, parcel_id, crop_type, started_at, ended_at, sown_area_ha,
          yield_target_kg_per_ha, expected_yield_kg, sync_status, payload_json
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING_SYNC', ?)
        ''',
        variables: [
          Variable<String>(cycle.id),
          Variable<String>(cycle.parcelId),
          Variable<String>(cycle.cropId),
          Variable<String>(cycle.startDate.toIso8601String()),
          Variable<String>(cycle.endDate?.toIso8601String()),
          Variable<double>(cycle.sownAreaHa),
          Variable<double>(cycle.yieldTargetKgPerHa),
          Variable<double>(cycle.expectedYieldKg),
          Variable<String>(jsonEncode({
            ...jsonDecode(payload) as Map<String, dynamic>,
            'id': cycle.id,
            'parcelId': cycle.parcelId,
            'cropName': cycle.cropName,
            'stages': plannedStages,
          })),
        ],
      );
      await customInsert(
        '''
        INSERT INTO sync_queue(
          entity_type, entity_id, http_method, resource_path, payload_json,
          depends_on_idempotency_key, idempotency_key, status, created_at
        ) VALUES ('CYCLE', ?, 'POST', ?, ?, ?, ?, 'PENDING_SYNC', ?)
        ''',
        variables: [
          Variable<String>(cycle.id),
          Variable<String>('/api/v1/parcels/$parcelRouteId/cycles'),
          Variable<String>(payload),
          Variable<String>(parentKey),
          Variable<String>(idempotencyKey),
          Variable<String>(DateTime.now().toUtc().toIso8601String()),
        ],
      );

      await customUpdate(
        'DELETE FROM local_reminders WHERE cycle_id = ?',
        variables: [Variable<String>(cycle.id)],
      );
      for (final stage in plannedStages) {
        final dueAt = DateTime.tryParse(
          (stage['startDate'] ?? stage['performedDate']).toString(),
        );
        if (dueAt == null) continue;
        final stageId = stage['id'].toString();
        await customInsert(
          '''
          INSERT INTO cultural_stages(
            id, cycle_id, name, occurred_at, status, sync_status, payload_json
          ) VALUES (?, ?, ?, ?, 'PENDING', 'PENDING_SYNC', ?)
          ''',
          variables: [
            Variable<String>(stageId),
            Variable<String>(cycle.id),
            Variable<String>(stage['name']?.toString() ?? 'Étape prévue'),
            Variable<String>(dueAt.toIso8601String()),
            Variable<String>(jsonEncode(stage)),
          ],
        );
        final notificationId = Random.secure().nextInt(2147483647) + 1;
        await customInsert(
          '''
          INSERT INTO local_reminders(
            cycle_id, stage_name, due_at, notification_id, status
          ) VALUES (?, ?, ?, ?, 'PENDING')
          ''',
          variables: [
            Variable<String>(cycle.id),
            Variable<String>(stage['name']?.toString() ?? 'Étape prévue'),
            Variable<String>(dueAt.toIso8601String()),
            Variable<int>(notificationId),
          ],
        );
      }
    });
  }

  Future<String> enqueueCulturalStage({
    required String cycleId,
    required String stageId,
    required String name,
    required DateTime occurredAt,
    required double cost,
    required String status,
    required String? description,
    required List<Map<String, dynamic>> inputs,
    required String payload,
    required String idempotencyKey,
  }) async {
    await transaction(() async {
      final cycleRows = await customSelect(
        'SELECT remote_id, sync_status FROM crop_cycles WHERE id = ?',
        variables: [Variable<String>(cycleId)],
      ).get();
      if (cycleRows.isEmpty) throw StateError('The crop cycle is unavailable.');
      final remoteCycleId = cycleRows.first.data['remote_id'] as String?;
      String? parentKey;
      final routeId = remoteCycleId ?? cycleId;
      if (remoteCycleId == null) {
        final queueRows = await customSelect(
          "SELECT idempotency_key FROM sync_queue WHERE entity_type = 'CYCLE' AND entity_id = ? AND status = 'PENDING_SYNC' ORDER BY id DESC LIMIT 1",
          variables: [Variable<String>(cycleId)],
        ).get();
        if (queueRows.isEmpty) {
          throw StateError('The cycle must be synced before adding an intervention.');
        }
        parentKey = queueRows.first.data['idempotency_key'] as String;
      }
      final stagePayload = {
        ...jsonDecode(payload) as Map<String, dynamic>,
        'inputs': inputs,
      };
      final plannedRows = await customSelect(
        '''
        SELECT id FROM cultural_stages
        WHERE cycle_id = ? AND name = ? AND status = 'PENDING'
        ORDER BY occurred_at LIMIT 1
        ''',
        variables: [Variable<String>(cycleId), Variable<String>(name)],
      ).get();
      final localStageId = plannedRows.isEmpty
          ? stageId
          : plannedRows.first.data['id'] as String;
      if (plannedRows.isEmpty) {
        await customInsert(
          '''
          INSERT INTO cultural_stages(
            id, cycle_id, name, occurred_at, cost, status, description, sync_status, payload_json
          ) VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING_SYNC', ?)
          ''',
          variables: [
            Variable<String>(localStageId),
            Variable<String>(cycleId),
            Variable<String>(name),
            Variable<String>(occurredAt.toIso8601String()),
            Variable<double>(cost),
            Variable<String>(status),
            Variable<String>(description),
            Variable<String>(jsonEncode(stagePayload)),
          ],
        );
      } else {
        await customUpdate(
          '''
          UPDATE cultural_stages
          SET occurred_at = ?, cost = ?, status = ?, description = ?,
              sync_status = 'PENDING_SYNC', payload_json = ?
          WHERE id = ?
          ''',
          variables: [
            Variable<String>(occurredAt.toIso8601String()),
            Variable<double>(cost),
            Variable<String>(status),
            Variable<String>(description),
            Variable<String>(jsonEncode(stagePayload)),
            Variable<String>(localStageId),
          ],
        );
      }
      await customInsert(
        '''
        INSERT INTO sync_queue(
          entity_type, entity_id, http_method, resource_path, payload_json,
          depends_on_idempotency_key, idempotency_key, status, created_at
        ) VALUES ('STAGE', ?, 'POST', ?, ?, ?, ?, 'PENDING_SYNC', ?)
        ''',
        variables: [
          Variable<String>(localStageId),
          Variable<String>('/api/v1/cycles/$routeId/stages'),
          Variable<String>(jsonEncode(stagePayload)),
          Variable<String>(parentKey),
          Variable<String>(idempotencyKey),
          Variable<String>(DateTime.now().toUtc().toIso8601String()),
        ],
      );
      await customUpdate(
        "UPDATE local_reminders SET status = 'DONE' WHERE cycle_id = ? AND stage_name = ?",
        variables: [Variable<String>(cycleId), Variable<String>(name)],
      );
      return localStageId;
    });
    final resultRows = await customSelect(
      '''
      SELECT id FROM cultural_stages
      WHERE cycle_id = ? AND name = ? AND status = ? AND sync_status = 'PENDING_SYNC'
      ORDER BY occurred_at DESC LIMIT 1
      ''',
      variables: [
        Variable<String>(cycleId),
        Variable<String>(name),
        Variable<String>(status),
      ],
    ).get();
    if (resultRows.isEmpty) {
      throw StateError('The cultural stage was not stored.');
    }
    return resultRows.first.data['id'] as String;
  }

  Future<void> enqueueHarvest({
    required Harvest harvest,
    required String payload,
    required String idempotencyKey,
  }) async {
    await transaction(() async {
      final cycleRows = await customSelect(
        'SELECT remote_id FROM crop_cycles WHERE id = ?',
        variables: [Variable<String>(harvest.cycleId)],
      ).get();
      if (cycleRows.isEmpty) throw StateError('The crop cycle is unavailable.');
      final remoteCycleId = cycleRows.first.data['remote_id'] as String?;
      String? parentKey;
      final routeId = remoteCycleId ?? harvest.cycleId;
      if (remoteCycleId == null) {
        final queueRows = await customSelect(
          "SELECT idempotency_key FROM sync_queue WHERE entity_type = 'CYCLE' AND entity_id = ? AND status = 'PENDING_SYNC' ORDER BY id DESC LIMIT 1",
          variables: [Variable<String>(harvest.cycleId)],
        ).get();
        if (queueRows.isEmpty) {
          throw StateError('The crop cycle must be synced before harvesting.');
        }
        parentKey = queueRows.first.data['idempotency_key'] as String;
      }
      await customInsert(
        '''
        INSERT INTO harvests(
          id, cycle_id, harvest_date, gross_weight_kg, sorting_loss_kg,
          moisture_percent, quality_grade, notes, sync_status
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING_SYNC')
        ''',
        variables: [
          Variable<String>(harvest.id),
          Variable<String>(harvest.cycleId),
          Variable<String>(harvest.harvestDate.toIso8601String()),
          Variable<double>(harvest.grossWeightKg),
          Variable<double>(harvest.sortingLossKg),
          Variable<double>(harvest.moisturePercent),
          Variable<String>(harvest.qualityGrade),
          Variable<String>(harvest.notes),
        ],
      );
      await customInsert(
        '''
        INSERT INTO sync_queue(
          entity_type, entity_id, http_method, resource_path, payload_json,
          depends_on_idempotency_key, idempotency_key, status, created_at
        ) VALUES ('HARVEST', ?, 'POST', ?, ?, ?, ?, 'PENDING_SYNC', ?)
        ''',
        variables: [
          Variable<String>(harvest.id),
          Variable<String>('/api/v1/cycles/$routeId/harvests'),
          Variable<String>(payload),
          Variable<String>(parentKey),
          Variable<String>(idempotencyKey),
          Variable<String>(DateTime.now().toUtc().toIso8601String()),
        ],
      );
    });
  }

  Future<void> enqueuePhoto({
    required String id,
    required String stageId,
    required String path,
    required double latitude,
    required double longitude,
    required DateTime capturedAt,
    required double accuracyMeters,
    required String idempotencyKey,
  }) async {
    final stageRows = await customSelect(
      'SELECT remote_id FROM cultural_stages WHERE id = ?',
      variables: [Variable<String>(stageId)],
    ).get();
    final stageRemoteId =
        stageRows.isNotEmpty ? stageRows.first.data['remote_id'] as String? : null;
    String? parentKey;
    final routeStageId = stageRemoteId ?? stageId;
    if (stageRemoteId == null) {
      final queueRows = await customSelect(
        "SELECT idempotency_key FROM sync_queue WHERE entity_type = 'STAGE' AND entity_id = ? AND status = 'PENDING_SYNC' ORDER BY id DESC LIMIT 1",
        variables: [Variable<String>(stageId)],
      ).get();
      if (queueRows.isEmpty) {
        throw StateError('The stage must be queued before adding a photo.');
      }
      parentKey = queueRows.first.data['idempotency_key'] as String;
    }
    final timestamp = capturedAt.toUtc().toIso8601String();
    final payload = jsonEncode({
      'takenAt': timestamp,
      'latitude': latitude,
      'longitude': longitude,
      'accuracyMeters': accuracyMeters,
    });
    await transaction(() async {
      await customInsert(
        '''
        INSERT INTO pending_photos(id, stage_id, local_path, captured_at, latitude, longitude)
        VALUES (?, ?, ?, ?, ?, ?)
        ''',
        variables: [
          Variable<String>(id),
          Variable<String>(stageId),
          Variable<String>(path),
          Variable<String>(timestamp),
          Variable<double>(latitude),
          Variable<double>(longitude),
        ],
      );
      await customInsert(
        '''
        INSERT INTO sync_queue(
          entity_type, entity_id, http_method, resource_path, payload_json,
          photo_path, depends_on_idempotency_key, idempotency_key, status, created_at
        ) VALUES ('PHOTO', ?, 'POST', ?, ?, ?, ?, ?, 'PENDING_SYNC', ?)
        ''',
        variables: [
          Variable<String>(id),
          Variable<String>('/api/v1/stages/$routeStageId/photos'),
          Variable<String>(payload),
          Variable<String>(path),
          Variable<String>(parentKey),
          Variable<String>(idempotencyKey),
          Variable<String>(timestamp),
        ],
      );
    });
  }

  Future<void> markSynced(SyncQueueItem item, {String? remoteId}) async {
    await transaction(() async {
      await customUpdate(
        '''
        UPDATE sync_queue
        SET status = 'SYNCED', synced_at = ?, last_error = NULL
        WHERE id = ?
        ''',
        variables: [
          Variable<String>(DateTime.now().toUtc().toIso8601String()),
          Variable<int>(item.id),
        ],
      );
      if (item.entityType == 'PARCEL') {
        await customUpdate(
          "UPDATE parcels SET remote_id = ?, sync_status = 'SYNCED' WHERE id = ?",
          variables: [
            Variable<String>(remoteId),
            Variable<String>(item.entityId),
          ],
        );
      } else if (item.entityType == 'CYCLE') {
        await customUpdate(
          "UPDATE crop_cycles SET remote_id = ?, sync_status = 'SYNCED' WHERE id = ?",
          variables: [
            Variable<String>(remoteId),
            Variable<String>(item.entityId),
          ],
        );
      } else if (item.entityType == 'STAGE') {
        await customUpdate(
          "UPDATE cultural_stages SET remote_id = ?, sync_status = 'SYNCED' WHERE id = ?",
          variables: [
            Variable<String>(remoteId),
            Variable<String>(item.entityId),
          ],
        );
      } else if (item.entityType == 'HARVEST') {
        await customUpdate(
          "UPDATE harvests SET remote_id = ?, sync_status = 'SYNCED' WHERE id = ?",
          variables: [
            Variable<String>(remoteId),
            Variable<String>(item.entityId),
          ],
        );
      } else if (item.entityType == 'PHOTO') {
        await customUpdate(
          "UPDATE pending_photos SET sync_status = 'SYNCED' WHERE id = ?",
          variables: [Variable<String>(item.entityId)],
        );
      }
    });
  }

  Future<void> markConflict(SyncQueueItem item, String reason) async {
    await transaction(() async {
      await customUpdate(
        "UPDATE sync_queue SET status = 'CONFLICT', last_error = ? WHERE id = ?",
        variables: [Variable<String>(reason), Variable<int>(item.id)],
      );
      if (item.entityType == 'PARCEL') {
        await customUpdate(
          "UPDATE parcels SET sync_status = 'CONFLICT' WHERE id = ?",
          variables: [Variable<String>(item.entityId)],
        );
      } else if (item.entityType == 'CYCLE') {
        await customUpdate(
          "UPDATE crop_cycles SET sync_status = 'CONFLICT' WHERE id = ?",
          variables: [Variable<String>(item.entityId)],
        );
      } else if (item.entityType == 'STAGE') {
        await customUpdate(
          "UPDATE cultural_stages SET sync_status = 'CONFLICT' WHERE id = ?",
          variables: [Variable<String>(item.entityId)],
        );
      } else if (item.entityType == 'HARVEST') {
        await customUpdate(
          "UPDATE harvests SET sync_status = 'CONFLICT' WHERE id = ?",
          variables: [Variable<String>(item.entityId)],
        );
      } else if (item.entityType == 'PHOTO') {
        await customUpdate(
          "UPDATE pending_photos SET sync_status = 'CONFLICT' WHERE id = ?",
          variables: [Variable<String>(item.entityId)],
        );
      }
    });
  }

  Future<void> recordAttemptFailure(SyncQueueItem item, String reason) async {
    await customUpdate(
        'UPDATE sync_queue SET attempts = attempts + 1, last_error = ? WHERE id = ?',
        variables: [Variable<String>(reason), Variable<int>(item.id)],
      );
  }

  Future<void> saveCyclesAndStages(
    String parcelId,
    List<Map<String, dynamic>> cycles,
  ) async {
    await transaction(() async {
      for (final cycle in cycles) {
        final remoteCycleId = cycle['id'].toString();
        final existingCycles = await customSelect(
          'SELECT id FROM crop_cycles WHERE remote_id = ?',
          variables: [Variable<String>(remoteCycleId)],
        ).get();
        final cycleId = existingCycles.isEmpty
            ? remoteCycleId
            : existingCycles.first.data['id'] as String;
        final startDate = cycle['startDate']?.toString();
        final sownArea = (cycle['sownAreaHa'] as num?)?.toDouble() ?? 0;
        final cyclePayload = jsonEncode({...cycle, 'stages': cycle['stages']});
        await customInsert(
          '''
          INSERT INTO crop_cycles(
            id, remote_id, parcel_id, crop_type, started_at, ended_at,
            sown_area_ha, yield_target_kg_per_ha, expected_yield_kg,
            sync_status, payload_json
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'SYNCED', ?)
          ON CONFLICT(id) DO UPDATE SET
            remote_id = excluded.remote_id,
            crop_type = excluded.crop_type,
            started_at = excluded.started_at,
            ended_at = excluded.ended_at,
            sown_area_ha = excluded.sown_area_ha,
            yield_target_kg_per_ha = excluded.yield_target_kg_per_ha,
            expected_yield_kg = excluded.expected_yield_kg,
            sync_status = 'SYNCED',
            payload_json = excluded.payload_json
          ''',
          variables: [
            Variable<String>(cycleId),
            Variable<String>(remoteCycleId),
            Variable<String>(parcelId),
            Variable<String>(
              cycle['cropId']?.toString() ?? 'UNKNOWN',
            ),
            Variable<String>(startDate),
            Variable<String>(cycle['endDate']?.toString()),
            Variable<double>(sownArea),
            Variable<double>(
              (cycle['yieldTargetKgPerHa'] as num?)?.toDouble(),
            ),
            Variable<double>((cycle['expectedYieldKg'] as num?)?.toDouble()),
            Variable<String>(cyclePayload),
          ],
        );
        final stages = cycle['stages'];
        if (stages is! List) continue;
        for (final stage in stages.whereType<Map<String, dynamic>>()) {
          final remoteStageId = stage['id'].toString();
          final existingStages = await customSelect(
            'SELECT id FROM cultural_stages WHERE remote_id = ?',
            variables: [Variable<String>(remoteStageId)],
          ).get();
          final stageId = existingStages.isEmpty
              ? remoteStageId
              : existingStages.first.data['id'] as String;
          final dueDate =
              stage['startDate']?.toString() ?? stage['performedDate']?.toString();
          final stageStatus = stage['status']?.toString() ?? 'PENDING';
          await customInsert(
            '''
            INSERT INTO cultural_stages(
              id, remote_id, cycle_id, name, occurred_at, cost, status,
              description, latitude, longitude, sync_status, payload_json
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SYNCED', ?)
            ON CONFLICT(id) DO UPDATE SET
              remote_id = excluded.remote_id,
              name = excluded.name,
              occurred_at = excluded.occurred_at,
              cost = excluded.cost,
              status = excluded.status,
              description = excluded.description,
              latitude = excluded.latitude,
              longitude = excluded.longitude,
              sync_status = 'SYNCED',
              payload_json = excluded.payload_json
            ''',
            variables: [
              Variable<String>(stageId),
              Variable<String>(remoteStageId),
              Variable<String>(cycleId),
              Variable<String>(stage['name']?.toString() ?? 'Étape'),
              Variable<String>(dueDate),
              Variable<double>((stage['cost'] as num?)?.toDouble() ?? 0),
              Variable<String>(stageStatus),
              Variable<String>(stage['description']?.toString()),
              Variable<double>((stage['latitude'] as num?)?.toDouble()),
              Variable<double>((stage['longitude'] as num?)?.toDouble()),
              Variable<String>(jsonEncode(stage)),
            ],
          );
          if (stageStatus == 'COMPLETED') {
            await customUpdate(
              "UPDATE local_reminders SET status = 'DONE' WHERE cycle_id = ? AND stage_name = ?",
              variables: [
                Variable<String>(cycleId),
                Variable<String>(stage['name']?.toString() ?? 'Étape'),
              ],
            );
          } else if (dueDate != null) {
            final notificationId = Random.secure().nextInt(2147483647) + 1;
            await customInsert(
              '''
              INSERT INTO local_reminders(
                cycle_id, stage_name, due_at, notification_id, status
              ) VALUES (?, ?, ?, ?, 'PENDING')
              ON CONFLICT(cycle_id, stage_name) DO UPDATE SET
                due_at = excluded.due_at, status = 'PENDING'
              ''',
              variables: [
                Variable<String>(cycleId),
                Variable<String>(stage['name']?.toString() ?? 'Étape'),
                Variable<String>(dueDate),
                Variable<int>(notificationId),
              ],
            );
          }
        }
      }
    });
  }

  @override
  Future<void> close() => super.close();
}
