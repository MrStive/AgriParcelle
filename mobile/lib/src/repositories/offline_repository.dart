import 'dart:async';
import 'dart:convert';

import 'package:uuid/uuid.dart';

import '../api/agriparcelle_api.dart';
import '../models/crop.dart';
import '../models/crop_cycle.dart';
import '../models/cultural_stage.dart';
import '../models/farm.dart';
import '../models/harvest.dart';
import '../models/parcel.dart';
import '../models/planned_reminder.dart';
import '../storage/local_database.dart';
import '../utils/polygon_area.dart';

class OfflineRepository {
  OfflineRepository({
    required LocalDatabase database,
    required AgriParcelleGateway gateway,
    Uuid uuid = const Uuid(),
  })  : _database = database,
        _gateway = gateway,
        _uuid = uuid;

  final LocalDatabase _database;
  final AgriParcelleGateway _gateway;
  final Uuid _uuid;
  final StreamController<void> _changes = StreamController<void>.broadcast();
  final StreamController<void> _queueChanges =
      StreamController<void>.broadcast();

  Stream<void> get changes => _changes.stream;
  Stream<void> get queueChanges => _queueChanges.stream;

  Future<List<Crop>> getCrops() => _database.getCrops();

  Future<List<CropCycle>> getCycles(String parcelId) =>
      _database.getCycles(parcelId);

  Future<List<Harvest>> getHarvests(String cycleId) =>
      _database.getHarvests(cycleId);

  Future<List<CulturalStage>> getStages(String cycleId) =>
      _database.getCulturalStages(cycleId);

  Future<double> getProductionCost(String cycleId) =>
      _database.getProductionCost(cycleId);

  Future<List<PlannedReminder>> getPendingReminders() =>
      _database.getPendingReminders();

  Future<void> markReminderNotified(int notificationId) =>
      _database.markReminderNotified(notificationId);

  Future<void> completeReminder(String cycleId, String stageName) async {
    await _database.markReminderDone(cycleId, stageName);
    notifyChanged();
  }

  Stream<List<Farm>> watchFarms() async* {
    final changes = StreamIterator<void>(_changes.stream);
    try {
      yield await _database.getFarms();
      while (await changes.moveNext()) {
        yield await _database.getFarms();
      }
    } finally {
      await changes.cancel();
    }
  }

  Stream<List<Parcel>> watchParcels(String farmId) async* {
    final changes = StreamIterator<void>(_changes.stream);
    try {
      yield await _database.getParcels(farmId);
      while (await changes.moveNext()) {
        yield await _database.getParcels(farmId);
      }
    } finally {
      await changes.cancel();
    }
  }

  Future<void> refreshFromServer() async {
    final health = await _gateway.health().timeout(const Duration(seconds: 8));
    if (!health.isUp) {
      throw const AgriParcelleApiException('AgriParcelle API is not healthy.');
    }

    var changed = false;
    try {
      await _database.saveCrops(await _gateway.crops());
      final farms = await _gateway.farms();
      for (final farm in farms) {
        await _database.saveFarm(farm);
        changed = true;
        final parcels = await _gateway.parcels(farm.id);
        for (final parcel in parcels) {
          final localParcelId = await _database.saveParcel(parcel);
          changed = true;
          final cycles = await _gateway.cropCycles(parcel.remoteId ?? parcel.id);
          await _database.saveCyclesAndStages(localParcelId, cycles);
          for (final cycle in cycles) {
            final cycleId = cycle['id'].toString();
            final yield = await _gateway.cycleYield(cycleId);
            final harvests = yield['harvests'];
            if (harvests is List) {
              await _database.saveHarvests(
                await _database.localCycleId(cycleId),
                harvests.whereType<Map<String, dynamic>>().toList(),
              );
            }
          }
        }
      }
    } finally {
      if (changed) notifyChanged();
    }
  }

  Future<Parcel> createParcel({
    required String farmId,
    required String name,
    required String cropType,
    required List<GeoPoint> boundary,
  }) async {
    if (name.trim().isEmpty) {
      throw ArgumentError.value(name, 'name', 'A parcel name is required.');
    }
    if (boundary.length < 3) {
      throw ArgumentError.value(boundary, 'boundary', 'At least 3 points are required.');
    }
    if (boundary.any(
      (point) =>
          !point.latitude.isFinite ||
          !point.longitude.isFinite ||
          point.latitude < -90 ||
          point.latitude > 90 ||
          point.longitude < -180 ||
          point.longitude > 180,
    )) {
      throw ArgumentError.value(boundary, 'boundary', 'Coordinates are invalid.');
    }
    final squareMeters = polygonAreaSquareMeters(boundary);
    if (squareMeters <= 0 || !squareMeters.isFinite) {
      throw ArgumentError.value(boundary, 'boundary', 'The polygon area must be positive.');
    }

    final parcelId = _uuid.v4();
    final parcel = Parcel(
      id: parcelId,
      farmId: farmId,
      name: name.trim(),
      cropType: cropType,
      syncStatus: 'PENDING_SYNC',
      areaHectares: squareMeters / 10000,
      boundary: List.unmodifiable(boundary),
    );
    final coordinates = boundary
        .map((point) => [point.longitude, point.latitude])
        .toList(growable: true);
    if (coordinates.first[0] != coordinates.last[0] ||
        coordinates.first[1] != coordinates.last[1]) {
      coordinates.add(coordinates.first);
    }
    final payload = jsonEncode({
      'name': name.trim(),
      'cropType': cropType,
      'boundary': {
        'type': 'Polygon',
        'coordinates': [coordinates],
      },
    });

    await _database.enqueueParcel(
      parcel: parcel,
      payload: payload,
      idempotencyKey: _uuid.v4(),
    );
    notifyQueued();
    return parcel;
  }

  Future<CropCycle> createCropCycle({
    required Parcel parcel,
    required Crop crop,
    required String season,
    required DateTime startDate,
    required String? variety,
    required double sownAreaHa,
    required double? yieldTargetKgPerHa,
  }) async {
    if (season.trim().isEmpty) {
      throw ArgumentError.value(season, 'season', 'La campagne est requise.');
    }
    if (!sownAreaHa.isFinite ||
        sownAreaHa <= 0 ||
        sownAreaHa > parcel.areaHectares) {
      throw ArgumentError.value(
        sownAreaHa,
        'sownAreaHa',
        'La surface doit être positive et ne pas dépasser la parcelle.',
      );
    }
    if (yieldTargetKgPerHa != null &&
        (!yieldTargetKgPerHa.isFinite || yieldTargetKgPerHa < 0)) {
      throw ArgumentError.value(
        yieldTargetKgPerHa,
        'yieldTargetKgPerHa',
        'L’objectif doit être positif.',
      );
    }

    final cycleId = _uuid.v4();
    final averageDays = crop.averageCycleDays ?? 100;
    const itinerary = [
      ('PREPARATION', 'Préparation du sol', 0.00),
      ('SOWING', 'Semis', 0.05),
      ('EMERGENCE', 'Levée', 0.18),
      ('WEEDING', 'Désherbage', 0.32),
      ('FERTILIZATION', 'Fertilisation', 0.48),
      ('FLOWERING', 'Floraison', 0.68),
      ('HARVEST', 'Récolte', 0.94),
    ];
    final stages = itinerary.map((step) {
      final due = startDate.add(
        Duration(days: (averageDays * step.$3).round()),
      );
      return <String, dynamic>{
        'id': _uuid.v4(),
        'code': step.$1,
        'name': step.$2,
        'stageOrder': itinerary.indexOf(step) + 1,
        'status': 'PENDING',
        'startDate': _dateOnly(due),
        'inputs': <Map<String, dynamic>>[],
        'photos': <Map<String, dynamic>>[],
      };
    }).toList(growable: false);
    final expected = yieldTargetKgPerHa == null
        ? null
        : yieldTargetKgPerHa * sownAreaHa;
    final cycle = CropCycle(
      id: cycleId,
      parcelId: parcel.id,
      cropId: crop.id,
      cropName: crop.name,
      season: season.trim(),
      startDate: startDate,
      variety: variety?.trim().isEmpty == true ? null : variety?.trim(),
      sownAreaHa: sownAreaHa,
      yieldTargetKgPerHa: yieldTargetKgPerHa,
      expectedYieldKg: expected,
      stages: stages,
      syncStatus: 'PENDING_SYNC',
    );
    final payload = jsonEncode({
      'cropId': crop.id,
      'label': crop.name,
      if (cycle.variety != null) 'variety': cycle.variety,
      'season': cycle.season,
      'startDate': _dateOnly(startDate),
      'sownAreaHa': sownAreaHa,
      if (yieldTargetKgPerHa != null)
        'yieldTargetKgPerHa': yieldTargetKgPerHa,
      if (expected != null) 'expectedYieldKg': expected,
    });
    await _database.enqueueCropCycle(
      cycle: cycle,
      payload: payload,
      idempotencyKey: _uuid.v4(),
      plannedStages: stages,
    );
    notifyQueued();
    return cycle;
  }

  Future<CulturalStage> recordStage({
    required String cycleId,
    required String name,
    required DateTime occurredAt,
    required double cost,
    required List<Map<String, dynamic>> inputs,
    String? description,
  }) async {
    if (name.trim().isEmpty) {
      throw ArgumentError.value(name, 'name', 'Le type d’étape est requis.');
    }
    if (!cost.isFinite || cost < 0) {
      throw ArgumentError.value(cost, 'cost', 'Le coût ne peut pas être négatif.');
    }
    final stageId = _uuid.v4();
    final stage = CulturalStage(
      id: stageId,
      cycleId: cycleId,
      name: name.trim(),
      occurredAt: occurredAt,
      cost: cost,
      inputs: inputs,
      description: description?.trim().isEmpty == true ? null : description?.trim(),
    );
    final payload = jsonEncode({
      'name': stage.name,
      'status': 'COMPLETED',
      'performedDate': _dateOnly(occurredAt),
      'cost': cost,
      if (stage.description != null) 'description': stage.description,
      'inputs': inputs,
    });
    final storedStageId = await _database.enqueueCulturalStage(
      cycleId: cycleId,
      stageId: stage.id,
      name: stage.name,
      occurredAt: occurredAt,
      cost: cost,
      status: 'COMPLETED',
      description: stage.description,
      inputs: inputs,
      payload: payload,
      idempotencyKey: _uuid.v4(),
    );
    notifyQueued();
    return CulturalStage(
      id: storedStageId,
      cycleId: stage.cycleId,
      name: stage.name,
      occurredAt: stage.occurredAt,
      cost: stage.cost,
      inputs: stage.inputs,
      status: stage.status,
      description: stage.description,
      syncStatus: stage.syncStatus,
    );
  }

  Future<Harvest> recordHarvest({
    required String cycleId,
    required double grossWeightKg,
    required double sortingLossKg,
    required double? moisturePercent,
    required String? qualityGrade,
    required DateTime harvestDate,
    String? notes,
  }) async {
    if (!grossWeightKg.isFinite || grossWeightKg <= 0) {
      throw ArgumentError.value(
        grossWeightKg,
        'grossWeightKg',
        'Le poids brut doit être positif.',
      );
    }
    if (!sortingLossKg.isFinite ||
        sortingLossKg < 0 ||
        sortingLossKg > grossWeightKg) {
      throw ArgumentError.value(
        sortingLossKg,
        'sortingLossKg',
        'Les pertes doivent être comprises entre 0 et le poids brut.',
      );
    }
    if (moisturePercent != null &&
        (!moisturePercent.isFinite ||
            moisturePercent < 0 ||
            moisturePercent > 100)) {
      throw ArgumentError.value(
        moisturePercent,
        'moisturePercent',
        'L’humidité doit être comprise entre 0 et 100 %.',
      );
    }
    final harvest = Harvest(
      id: _uuid.v4(),
      cycleId: cycleId,
      harvestDate: harvestDate,
      grossWeightKg: grossWeightKg,
      sortingLossKg: sortingLossKg,
      moisturePercent: moisturePercent,
      qualityGrade: qualityGrade,
      notes: notes,
    );
    final payload = jsonEncode({
      'harvestDate': _dateOnly(harvestDate),
      'grossWeightKg': grossWeightKg,
      'sortingLossKg': sortingLossKg,
      if (qualityGrade?.isNotEmpty == true) 'qualityGrade': qualityGrade,
      if (notes?.trim().isNotEmpty == true) 'notes': notes!.trim(),
    });
    await _database.enqueueHarvest(
      harvest: harvest,
      payload: payload,
      idempotencyKey: _uuid.v4(),
    );
    notifyQueued();
    return harvest;
  }

  Future<void> enqueuePhoto({
    required String stageId,
    required String path,
    required double latitude,
    required double longitude,
    required DateTime capturedAt,
    required double accuracyMeters,
  }) async {
    await _database.enqueuePhoto(
      id: _uuid.v4(),
      stageId: stageId,
      path: path,
      latitude: latitude,
      longitude: longitude,
      capturedAt: capturedAt,
      accuracyMeters: accuracyMeters,
      idempotencyKey: _uuid.v4(),
    );
    notifyQueued();
  }

  void notifyChanged() => _changes.add(null);

  void notifyQueued() {
    notifyChanged();
    _queueChanges.add(null);
  }

  Future<int> pendingCount() => _database.pendingCount();

  Future<int> conflictCount() => _database.conflictCount();

  Future<void> close() async {
    await _changes.close();
    await _queueChanges.close();
  }

  String _dateOnly(DateTime value) =>
      '${value.year.toString().padLeft(4, '0')}-'
      '${value.month.toString().padLeft(2, '0')}-'
      '${value.day.toString().padLeft(2, '0')}';
}
