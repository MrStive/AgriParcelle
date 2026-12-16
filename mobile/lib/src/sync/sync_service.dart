import 'dart:async';
import 'dart:io';

import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:http/http.dart' as http;

import '../api/agriparcelle_api.dart';
import '../repositories/offline_repository.dart';
import '../storage/local_database.dart';

class SyncStatus {
  const SyncStatus({
    this.isOnline = false,
    this.isSyncing = false,
    this.pendingCount = 0,
    this.conflictCount = 0,
    this.lastError,
  });

  final bool isOnline;
  final bool isSyncing;
  final int pendingCount;
  final int conflictCount;
  final String? lastError;
}

class SyncService {
  SyncService({
    required AgriParcelleGateway gateway,
    required LocalDatabase database,
    required OfflineRepository repository,
    Connectivity? connectivity,
  })  : _gateway = gateway,
        _database = database,
        _repository = repository,
        _connectivity = connectivity ?? Connectivity();

  final AgriParcelleGateway _gateway;
  final LocalDatabase _database;
  final OfflineRepository _repository;
  final Connectivity _connectivity;
  final ValueNotifier<SyncStatus> status = ValueNotifier(const SyncStatus());
  StreamSubscription<List<ConnectivityResult>>? _subscription;
  StreamSubscription<void>? _repositorySubscription;
  bool _syncInProgress = false;

  Future<void> start() async {
    if (_subscription != null) return;
    _repositorySubscription = _repository.queueChanges.listen((_) {
      unawaited(_publish());
      if (status.value.isOnline) unawaited(syncNow());
    });
    _subscription = _connectivity.onConnectivityChanged.listen(
      _onConnectivityChanged,
      onError: (Object error) {
        _publish(
          isOnline: false,
          lastError: 'État du réseau indisponible : $error',
        );
      },
    );
    try {
      await _onConnectivityChanged(await _connectivity.checkConnectivity());
    } on PlatformException catch (error) {
      await _publish(
        isOnline: false,
        lastError: 'État du réseau indisponible : ${error.message}',
      );
    }
  }

  Future<void> _onConnectivityChanged(List<ConnectivityResult> results) async {
    final hasNetwork = results.any((result) => result != ConnectivityResult.none);
    if (!hasNetwork) {
      await _publish(isOnline: false, clearError: true);
      return;
    }

    try {
      final health =
          await _gateway.health().timeout(const Duration(seconds: 8));
      if (!health.isUp) {
        await _publish(
          isOnline: false,
          lastError: 'Le serveur AgriParcelle est indisponible.',
        );
        return;
      }
      await _publish(isOnline: true, clearError: true);
      await _syncPending();
    } on FormatException catch (error) {
      await _publish(
        isOnline: false,
        lastError: 'Réponse serveur invalide : ${error.message}',
      );
    } on AgriParcelleApiException catch (error) {
      await _publish(isOnline: false, lastError: error.message);
    } on http.ClientException catch (error) {
      await _publish(isOnline: false, lastError: error.message);
    } on SocketException catch (error) {
      await _publish(isOnline: false, lastError: error.message);
    } on TimeoutException {
      await _publish(
        isOnline: false,
        lastError: 'Le serveur AgriParcelle ne répond pas.',
      );
    }
  }

  Future<void> _syncPending() async {
    if (_syncInProgress) return;
    _syncInProgress = true;
    await _publish(isOnline: true, isSyncing: true, clearError: true);
    try {
      while (true) {
        final items = await _database.pendingItems();
        if (items.isEmpty) break;
        var progressed = false;
        var shouldStop = false;

        for (final item in items) {
          try {
            final response = await _gateway
                .send(item)
                .timeout(const Duration(seconds: 20));
            if (response.statusCode == 409) {
              await _database.markConflict(
                item,
                'Conflit HTTP 409 : ${response.body}',
              );
              _repository.notifyChanged();
              progressed = true;
              continue;
            }
            if (response.statusCode < 200 || response.statusCode >= 300) {
              final reason = 'Synchronisation refusée (${response.statusCode}) : '
                  '${response.body}';
              await _database.recordAttemptFailure(item, reason);
              await _publish(isOnline: true, lastError: reason);
              shouldStop = true;
              break;
            }
            final remoteId = response.createdId;
            if (item.entityType == 'PARCEL' && remoteId == null) {
              const reason = 'La réponse de création ne contient pas newId.';
              await _database.recordAttemptFailure(item, reason);
              await _publish(isOnline: true, lastError: reason);
              shouldStop = true;
              break;
            }
            await _database.markSynced(item, remoteId: remoteId);
            _repository.notifyChanged();
            progressed = true;
          } on http.ClientException catch (error) {
            await _database.recordAttemptFailure(item, error.message);
            await _publish(isOnline: false, lastError: error.message);
            shouldStop = true;
            break;
          } on AgriParcelleApiException catch (error) {
            await _database.recordAttemptFailure(item, error.message);
            await _publish(isOnline: true, lastError: error.message);
            shouldStop = true;
            break;
          } on FormatException catch (error) {
            await _database.recordAttemptFailure(item, error.message);
            await _publish(isOnline: true, lastError: error.message);
            shouldStop = true;
            break;
          } on SocketException catch (error) {
            await _database.recordAttemptFailure(item, error.message);
            await _publish(isOnline: false, lastError: error.message);
            shouldStop = true;
            break;
          } on FileSystemException catch (error) {
            await _database.recordAttemptFailure(item, error.message);
            await _publish(isOnline: true, lastError: error.message);
            shouldStop = true;
            break;
          } on TimeoutException {
            const reason = 'La synchronisation a expiré.';
            await _database.recordAttemptFailure(item, reason);
            await _publish(isOnline: false, lastError: reason);
            shouldStop = true;
            break;
          }
        }

        if (shouldStop || !progressed) break;
      }
    } finally {
      _syncInProgress = false;
      await _publish(
        isSyncing: false,
        pendingCount: await _repository.pendingCount(),
        conflictCount: await _repository.conflictCount(),
      );
    }
  }

  Future<void> _publish({
    bool? isOnline,
    bool? isSyncing,
    int? pendingCount,
    int? conflictCount,
    String? lastError,
    bool clearError = false,
  }) async {
    status.value = SyncStatus(
      isOnline: isOnline ?? status.value.isOnline,
      isSyncing: isSyncing ?? status.value.isSyncing,
      pendingCount: pendingCount ?? await _repository.pendingCount(),
      conflictCount: conflictCount ?? await _repository.conflictCount(),
      lastError: lastError ?? (clearError ? null : status.value.lastError),
    );
  }

  Future<void> syncNow() async {
    try {
      await _onConnectivityChanged(await _connectivity.checkConnectivity());
    } on PlatformException catch (error) {
      await _publish(
        isOnline: false,
        lastError: 'État du réseau indisponible : ${error.message}',
      );
    }
  }

  Future<void> dispose() async {
    await _subscription?.cancel();
    await _repositorySubscription?.cancel();
    status.dispose();
  }
}
