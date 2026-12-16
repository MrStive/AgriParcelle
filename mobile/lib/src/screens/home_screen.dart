import 'dart:async';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:http/http.dart' as http;

import '../map/parcel_map_screen.dart';
import '../models/farm.dart';
import '../models/parcel.dart';
import '../repositories/offline_repository.dart';
import '../services/local_reminder_service.dart';
import '../sync/sync_service.dart';
import 'crop_cycle_screens.dart';
import 'reminders_screen.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({
    super.key,
    required this.repository,
    required this.syncService,
    required this.reminderService,
  });

  final OfflineRepository repository;
  final SyncService syncService;
  final LocalReminderService reminderService;

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  late final StreamSubscription<List<Farm>> _farmSubscription;
  List<Farm> _farms = const [];
  String? _selectedFarmId;
  bool _loading = true;
  String? _loadError;

  @override
  void initState() {
    super.initState();
    _farmSubscription = widget.repository.watchFarms().listen(
      (farms) {
        if (!mounted) return;
        setState(() {
          _farms = farms;
          if (!_farms.any((farm) => farm.id == _selectedFarmId)) {
            _selectedFarmId = _farms.isEmpty ? null : _farms.first.id;
          }
        });
      },
      onError: (Object error) {
        if (!mounted) return;
        setState(() {
          _loadError = 'Lecture locale impossible : $error';
          _loading = false;
        });
      },
    );
    unawaited(widget.syncService.start());
    unawaited(widget.reminderService.start());
    unawaited(_refresh());
  }

  @override
  void dispose() {
    unawaited(_farmSubscription.cancel());
    super.dispose();
  }

  Future<void> _refresh() async {
    setState(() {
      _loading = true;
      _loadError = null;
    });
    try {
      await widget.repository.refreshFromServer();
      await widget.syncService.syncNow();
      if (mounted) setState(() => _loading = false);
    } on FormatException catch (error) {
      _showRefreshError('Réponse serveur invalide : ${error.message}');
    } on AgriParcelleApiException catch (error) {
      _showRefreshError(error.message);
    } on http.ClientException catch (error) {
      _showRefreshError(error.message);
    } on SocketException catch (error) {
      _showRefreshError(error.message);
    } on TimeoutException {
      _showRefreshError('Le serveur AgriParcelle ne répond pas.');
    }
  }

  void _showRefreshError(String message) {
    if (!mounted) return;
    setState(() {
      _loadError = message;
      _loading = false;
    });
  }

  void _openMap(Farm farm) {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => ParcelMapScreen(
          farm: farm,
          repository: widget.repository,
        ),
      ),
    );
  }

  void _openParcel(Parcel parcel) {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => ParcelCyclesScreen(
          parcel: parcel,
          repository: widget.repository,
        ),
      ),
    );
  }

  void _openReminders() {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => RemindersScreen(
          repository: widget.repository,
          reminderService: widget.reminderService,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    Farm? selectedFarm;
    for (final farm in _farms) {
      if (farm.id == _selectedFarmId) {
        selectedFarm = farm;
        break;
      }
    }
    final activeFarm = selectedFarm;

    return Scaffold(
      appBar: AppBar(
        title: const Text('AgriParcelle'),
        actions: [
          IconButton(
            tooltip: 'Actualiser',
            onPressed: _loading ? null : _refresh,
            icon: const Icon(Icons.refresh),
          ),
          IconButton(
            tooltip: 'Rappels culturaux',
            onPressed: _openReminders,
            icon: const Icon(Icons.notifications_none),
          ),
          IconButton(
            tooltip: 'Ouvrir la carte',
            onPressed: activeFarm == null ? null : () => _openMap(activeFarm),
            icon: const Icon(Icons.map_outlined),
          ),
        ],
      ),
      floatingActionButton: activeFarm == null
          ? null
          : FloatingActionButton.extended(
              onPressed: () => _openMap(activeFarm),
              icon: const Icon(Icons.add_location_alt),
              label: const Text('Carte et parcelles'),
            ),
      body: Column(
        children: [
          if (_farms.isNotEmpty)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
              child: DropdownButtonFormField<String>(
                value: _selectedFarmId,
                decoration: const InputDecoration(
                  labelText: 'Exploitation',
                  border: OutlineInputBorder(),
                  prefixIcon: Icon(Icons.agriculture),
                ),
                items: _farms
                    .map(
                      (farm) => DropdownMenuItem(
                        value: farm.id,
                        child: Text(farm.name, overflow: TextOverflow.ellipsis),
                      ),
                    )
                    .toList(growable: false),
                onChanged: (value) => setState(() => _selectedFarmId = value),
              ),
            ),
          if (_loadError != null)
            MaterialBanner(
              content: Text('Actualisation impossible : $_loadError'),
              leading: const Icon(Icons.cloud_off),
              actions: [
                TextButton(onPressed: _refresh, child: const Text('Réessayer')),
              ],
            ),
          Expanded(
            child: activeFarm == null
                ? _EmptyFarmState(loading: _loading, onRefresh: _refresh)
                : StreamBuilder<List<Parcel>>(
                    stream: widget.repository.watchParcels(activeFarm.id),
                    builder: (context, snapshot) {
                      if (snapshot.hasError) {
                        return _LocalDataError(message: '${snapshot.error}');
                      }
                      final parcels = snapshot.data ?? const <Parcel>[];
                      final totalArea = parcels.fold<double>(
                        0,
                        (total, parcel) => total + parcel.areaHectares,
                      );
                      return RefreshIndicator(
                        onRefresh: _refresh,
                        child: ListView(
                          physics: const AlwaysScrollableScrollPhysics(),
                          padding: const EdgeInsets.fromLTRB(16, 12, 16, 88),
                          children: [
                            Text(
                              'Suivi des parcelles',
                              style: Theme.of(context)
                                  .textTheme
                                  .headlineSmall
                                  ?.copyWith(fontWeight: FontWeight.w700),
                            ),
                            const SizedBox(height: 6),
                            Text(
                              '${parcels.length} parcelle(s) · '
                              '${totalArea.toStringAsFixed(2)} ha',
                              style: Theme.of(context).textTheme.bodyMedium,
                            ),
                            const SizedBox(height: 16),
                            if (_loading && parcels.isEmpty)
                              const Center(
                                child: Padding(
                                  padding: EdgeInsets.all(28),
                                  child: CircularProgressIndicator(),
                                ),
                              )
                            else if (parcels.isEmpty)
                              const _EmptyParcelState()
                            else
                              ...parcels.map(
                                (parcel) => Padding(
                                  padding: const EdgeInsets.only(bottom: 10),
                                  child: _ParcelCard(
                                    parcel: parcel,
                                    onTap: () => _openParcel(parcel),
                                  ),
                                ),
                              ),
                          ],
                        ),
                      );
                    },
                  ),
          ),
        ],
      ),
    );
  }
}

class _ParcelCard extends StatelessWidget {
  const _ParcelCard({required this.parcel, required this.onTap});

  final Parcel parcel;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final isConflict = parcel.syncStatus == 'CONFLICT';
    final isPending = parcel.syncStatus == 'PENDING_SYNC';
    final stateText = isConflict
        ? 'Conflit à résoudre'
        : isPending
            ? 'En attente de synchronisation'
            : 'Synchronisée';

    return Card(
      elevation: 0,
      color: Colors.white,
      child: ListTile(
        leading: CircleAvatar(
          backgroundColor: Theme.of(context).colorScheme.primaryContainer,
          child: Icon(
            isConflict ? Icons.warning_amber : Icons.grass,
            color: isConflict
                ? Theme.of(context).colorScheme.error
                : Theme.of(context).colorScheme.onPrimaryContainer,
          ),
        ),
        title: Text(
          parcel.name,
          style: const TextStyle(fontWeight: FontWeight.w600),
        ),
        subtitle: Text(
          '${parcel.cropType ?? 'Culture non définie'} · ${parcel.parcelStatus} · '
          '${parcel.areaHectares.toStringAsFixed(3)} ha\n$stateText',
        ),
        isThreeLine: true,
        trailing: const Icon(Icons.chevron_right),
        onTap: onTap,
      ),
    );
  }
}

class _EmptyFarmState extends StatelessWidget {
  const _EmptyFarmState({required this.loading, required this.onRefresh});

  final bool loading;
  final Future<void> Function() onRefresh;

  @override
  Widget build(BuildContext context) => ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(24),
        children: [
          const SizedBox(height: 64),
          Icon(
            Icons.agriculture,
            size: 54,
            color: Theme.of(context).colorScheme.primary,
          ),
          const SizedBox(height: 16),
          Text(
            loading
                ? 'Chargement des exploitations…'
                : 'Aucune exploitation disponible hors-ligne.',
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.titleMedium,
          ),
          const SizedBox(height: 8),
          const Text(
            'Connectez-vous au serveur pour charger vos exploitations et parcelles.',
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 16),
          Center(
            child: OutlinedButton.icon(
              onPressed: onRefresh,
              icon: const Icon(Icons.refresh),
              label: const Text('Actualiser'),
            ),
          ),
        ],
      );
}

class _EmptyParcelState extends StatelessWidget {
  const _EmptyParcelState();

  @override
  Widget build(BuildContext context) => const Card(
        child: Padding(
          padding: EdgeInsets.all(24),
          child: Text(
            'Aucune parcelle locale. Ouvrez la carte pour dessiner un contour, '
            'même hors-ligne.',
          ),
        ),
      );
}

class _LocalDataError extends StatelessWidget {
  const _LocalDataError({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) => Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text(
            'Impossible de lire les parcelles locales : $message',
            textAlign: TextAlign.center,
          ),
        ),
      );
}
