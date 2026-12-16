import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:flutter_cache_manager/flutter_cache_manager.dart';
import 'package:geolocator/geolocator.dart';
import 'package:latlong2/latlong.dart';

import '../models/farm.dart';
import '../models/parcel.dart';
import '../repositories/offline_repository.dart';
import '../utils/polygon_area.dart';
import 'cached_network_tile_provider.dart';

class ParcelMapScreen extends StatefulWidget {
  const ParcelMapScreen({
    super.key,
    required this.farm,
    required this.repository,
  });

  final Farm farm;
  final OfflineRepository repository;

  @override
  State<ParcelMapScreen> createState() => _ParcelMapScreenState();
}

enum _DrawingMode { none, manual, walking }

class _ParcelMapScreenState extends State<ParcelMapScreen> {
  static final _tileCache = CacheManager(
    Config(
      'agriparcelle_tiles',
      stalePeriod: const Duration(days: 7),
      maxNrOfCacheObjects: 8000,
    ),
  );

  final _mapController = MapController();
  final List<GeoPoint> _draft = [];
  StreamSubscription<Position>? _positionSubscription;
  _DrawingMode _mode = _DrawingMode.none;
  String _gpsMessage = 'Les points GPS de précision supérieure à 10 m sont ignorés.';
  double? _lastAccuracy;
  bool _hasFittedParcels = false;

  double get _draftArea => polygonAreaSquareMeters(_draft);

  @override
  void dispose() {
    unawaited(_positionSubscription?.cancel() ?? Future<void>.value());
    super.dispose();
  }

  Future<void> _selectMode(_DrawingMode mode) async {
    await _positionSubscription?.cancel();
    _positionSubscription = null;
    if (!mounted) return;
    setState(() {
      _draft.clear();
      _mode = mode;
      _lastAccuracy = null;
    });
    if (mode == _DrawingMode.walking) {
      try {
        await _startWalking();
      } on PermissionDefinitionsNotFoundException {
        _showMessage('Ajoutez les permissions de localisation à la plateforme.');
        await _selectMode(_DrawingMode.none);
      } on PlatformException catch (error) {
        _showMessage('Impossible de démarrer le GPS : ${error.message}');
        await _selectMode(_DrawingMode.none);
      }
    }
  }

  Future<void> _startWalking() async {
    final serviceEnabled = await Geolocator.isLocationServiceEnabled();
    if (!serviceEnabled) {
      _showMessage('Activez la localisation pour relever la parcelle.');
      await _selectMode(_DrawingMode.none);
      return;
    }

    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }
    if (permission == LocationPermission.denied ||
        permission == LocationPermission.deniedForever) {
      _showMessage(
        permission == LocationPermission.deniedForever
            ? 'Autorisez la localisation dans les paramètres de l’application.'
            : 'L’autorisation de localisation est nécessaire.',
      );
      await _selectMode(_DrawingMode.none);
      return;
    }

    _positionSubscription = Geolocator.getPositionStream(
      locationSettings: const LocationSettings(
        accuracy: LocationAccuracy.best,
        distanceFilter: 2,
      ),
    ).listen(
      _acceptPosition,
      onError: (Object error) {
        if (mounted) setState(() => _gpsMessage = 'GPS indisponible : $error');
      },
    );
  }

  void _acceptPosition(Position position) {
    if (!mounted) return;
    setState(() {
      _lastAccuracy = position.accuracy;
      if (!isGpsAccuracyAcceptable(position.accuracy)) {
        _gpsMessage =
            'Point ignoré : précision ${position.accuracy.toStringAsFixed(1)} m (> 10 m).';
        return;
      }
      if (!position.latitude.isFinite ||
          !position.longitude.isFinite ||
          position.latitude < -90 ||
          position.latitude > 90 ||
          position.longitude < -180 ||
          position.longitude > 180) {
        _gpsMessage = 'Point ignoré : coordonnées GPS invalides.';
        return;
      }
      final point = GeoPoint(position.latitude, position.longitude);
      if (_draft.isNotEmpty &&
          const Distance().as(
                LengthUnit.Meter,
                LatLng(_draft.last.latitude, _draft.last.longitude),
                LatLng(point.latitude, point.longitude),
              ) <
              1) {
        _gpsMessage = 'Précision ${position.accuracy.toStringAsFixed(1)} m.';
        return;
      }
      _draft.add(point);
      _gpsMessage = 'Point accepté · précision ${position.accuracy.toStringAsFixed(1)} m.';
      _mapController.move(LatLng(point.latitude, point.longitude), 18);
    });
  }

  Future<void> _saveDraft() async {
    if (_draft.length < 3) {
      _showMessage('Ajoutez au moins trois points pour fermer la parcelle.');
      return;
    }
    final nameController = TextEditingController();
    var cropType = 'MAIZE';
    final input = await showDialog<(String, String)>(
      context: context,
      builder: (context) => StatefulBuilder(
        builder: (context, setDialogState) => AlertDialog(
          title: const Text('Enregistrer la parcelle'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                controller: nameController,
                autofocus: true,
                decoration: const InputDecoration(labelText: 'Nom'),
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                value: cropType,
                decoration: const InputDecoration(labelText: 'Culture'),
                items: const [
                  ('MAIZE', 'Maïs'),
                  ('RICE', 'Riz'),
                  ('COCOA', 'Cacao'),
                  ('COFFEE', 'Café'),
                  ('CASSAVA', 'Manioc'),
                  ('PLANTAIN', 'Plantain'),
                  ('MARKET_GARDEN', 'Maraîchage'),
                  ('FALLOW', 'Jachère'),
                  ('OTHER', 'Autre'),
                ]
                    .map(
                      (crop) => DropdownMenuItem(
                        value: crop.$1,
                        child: Text(crop.$2),
                      ),
                    )
                    .toList(),
                onChanged: (value) {
                  if (value != null) setDialogState(() => cropType = value);
                },
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context),
              child: const Text('Annuler'),
            ),
            FilledButton(
              onPressed: () {
                final name = nameController.text.trim();
                if (name.isNotEmpty) {
                  Navigator.pop(context, (name, cropType));
                }
              },
              child: const Text('Enregistrer hors-ligne'),
            ),
          ],
        ),
      ),
    );
    nameController.dispose();
    if (input == null || !mounted) return;

    try {
      await widget.repository.createParcel(
        farmId: widget.farm.id,
        name: input.$1,
        cropType: input.$2,
        boundary: List.of(_draft),
      );
      await _selectMode(_DrawingMode.none);
      if (mounted) _showMessage('Parcelle enregistrée et mise en file de synchronisation.');
    } on ArgumentError catch (error) {
      _showMessage('Contour invalide : ${error.message}');
    }
  }

  void _showMessage(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(message)));
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text('Carte · ${widget.farm.name}')),
      body: Stack(
        children: [
          StreamBuilder<List<Parcel>>(
            stream: widget.repository.watchParcels(widget.farm.id),
            builder: (context, snapshot) {
              if (snapshot.hasError) {
                return Center(
                  child: Text('Impossible de lire les parcelles locales : ${snapshot.error}'),
                );
              }
              final parcels = snapshot.data ?? const <Parcel>[];
              if (!_hasFittedParcels) _fitInitialParcels(parcels);
              return FlutterMap(
                mapController: _mapController,
                options: MapOptions(
                  initialCenter: const LatLng(3.848, 11.502),
                  initialZoom: 13,
                  onTap: (_, point) {
                    if (_mode != _DrawingMode.manual) return;
                    setState(() => _draft.add(GeoPoint(point.latitude, point.longitude)));
                  },
                ),
                children: [
                  TileLayer(
                    urlTemplate:
                        'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
                    userAgentPackageName: 'cm.domeni.agriparcelle_mobile',
                    tileProvider: CachedNetworkTileProvider(
                      cacheManager: _tileCache,
                    ),
                  ),
                  PolygonLayer(
                    polygons: [
                      ...parcels
                          .where((parcel) => parcel.boundary.length >= 3)
                          .map(
                            (parcel) => Polygon(
                              points: parcel.boundary
                                  .map((point) => LatLng(
                                        point.latitude,
                                        point.longitude,
                                      ))
                                  .toList(growable: false),
                              color: Theme.of(context)
                                  .colorScheme
                                  .primary
                                  .withValues(alpha: 0.18),
                              borderColor: Theme.of(context).colorScheme.primary,
                              borderStrokeWidth: 2,
                              label: parcel.name,
                            ),
                          ),
                      if (_draft.length >= 3)
                        Polygon(
                          points: _draft
                              .map((point) => LatLng(point.latitude, point.longitude))
                              .toList(growable: false),
                          color: Theme.of(context)
                              .colorScheme
                              .tertiary
                              .withValues(alpha: 0.25),
                          borderColor: Theme.of(context).colorScheme.tertiary,
                          borderStrokeWidth: 3,
                        ),
                    ],
                  ),
                  if (_draft.length >= 2)
                    PolylineLayer(
                      polylines: [
                        Polyline(
                          points: _draft
                              .map((point) => LatLng(point.latitude, point.longitude))
                              .toList(growable: false),
                          color: Theme.of(context).colorScheme.tertiary,
                          strokeWidth: 3,
                        ),
                      ],
                    ),
                  if (_draft.isNotEmpty)
                    MarkerLayer(
                      markers: _draft
                          .map(
                            (point) => Marker(
                              point: LatLng(point.latitude, point.longitude),
                              width: 18,
                              height: 18,
                              child: const DecoratedBox(
                                decoration: BoxDecoration(
                                  color: Colors.deepOrange,
                                  shape: BoxShape.circle,
                                  border: Border.fromBorderSide(
                                    BorderSide(color: Colors.white, width: 2),
                                  ),
                                ),
                              ),
                            ),
                          )
                          .toList(growable: false),
                    ),
                  RichAttributionWidget(
                    attributions: [
                      TextSourceAttribution(
                        '© OpenStreetMap contributors',
                      ),
                    ],
                  ),
                ],
              );
            },
          ),
          Positioned(
            left: 12,
            right: 12,
            top: 12,
            child: Card(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        _ModeButton(
                          label: 'Tracer',
                          icon: Icons.edit_location_alt,
                          selected: _mode == _DrawingMode.manual,
                          onPressed: () => _selectMode(
                            _mode == _DrawingMode.manual
                                ? _DrawingMode.none
                                : _DrawingMode.manual,
                          ),
                        ),
                        _ModeButton(
                          label: _mode == _DrawingMode.walking ? 'Arrêter le GPS' : 'Marcher',
                          icon: Icons.directions_walk,
                          selected: _mode == _DrawingMode.walking,
                          onPressed: () => _selectMode(
                            _mode == _DrawingMode.walking
                                ? _DrawingMode.none
                                : _DrawingMode.walking,
                          ),
                        ),
                        if (_draft.isNotEmpty) ...[
                          IconButton(
                            tooltip: 'Annuler le dernier point',
                            onPressed: () => setState(() => _draft.removeLast()),
                            icon: const Icon(Icons.undo),
                          ),
                          IconButton(
                            tooltip: 'Effacer le tracé',
                            onPressed: () => setState(_draft.clear),
                            icon: const Icon(Icons.delete_outline),
                          ),
                        ],
                      ],
                    ),
                    if (_mode != _DrawingMode.none) ...[
                      const SizedBox(height: 8),
                      Text(
                        _mode == _DrawingMode.manual
                            ? 'Touchez la carte pour ajouter des sommets.'
                            : _gpsMessage,
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                      const SizedBox(height: 4),
                      Text(
                        _draft.length >= 3
                            ? '${_draft.length} sommet(s) · '
                                '${_draftArea.toStringAsFixed(0)} m² '
                                '(${(_draftArea / 10000).toStringAsFixed(3)} ha, provisoire)'
                            : '${_draft.length} sommet(s)',
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(
                              fontWeight: FontWeight.w600,
                            ),
                      ),
                      if (_lastAccuracy != null &&
                          _mode == _DrawingMode.walking)
                        Text(
                          'Précision actuelle : ${_lastAccuracy!.toStringAsFixed(1)} m',
                          style: Theme.of(context).textTheme.bodySmall,
                        ),
                    ],
                  ],
                ),
              ),
            ),
          ),
          if (_draft.length >= 3)
            Positioned(
              left: 12,
              right: 12,
              bottom: 20,
              child: FilledButton.icon(
                onPressed: _saveDraft,
                icon: const Icon(Icons.save),
                label: Text(
                  'Enregistrer · ${_draftArea.toStringAsFixed(0)} m² · '
                  '${(_draftArea / 10000).toStringAsFixed(3)} ha',
                ),
              ),
            ),
        ],
      ),
    );
  }

  void _fitInitialParcels(List<Parcel> parcels) {
    final coordinates = parcels
        .where((parcel) => parcel.boundary.length >= 3)
        .expand(
          (parcel) => parcel.boundary.map(
            (point) => LatLng(point.latitude, point.longitude),
          ),
        )
        .toList(growable: false);
    if (coordinates.isEmpty) return;
    _hasFittedParcels = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _mapController.fitCamera(
        CameraFit.coordinates(
          coordinates: coordinates,
          padding: const EdgeInsets.all(48),
          maxZoom: 16,
        ),
      );
    });
  }
}

class _ModeButton extends StatelessWidget {
  const _ModeButton({
    required this.label,
    required this.icon,
    required this.selected,
    required this.onPressed,
  });

  final String label;
  final IconData icon;
  final bool selected;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) => OutlinedButton.icon(
        onPressed: onPressed,
        icon: Icon(icon),
        label: Text(label),
        style: OutlinedButton.styleFrom(
          backgroundColor:
              selected ? Theme.of(context).colorScheme.primaryContainer : null,
        ),
      );
}
