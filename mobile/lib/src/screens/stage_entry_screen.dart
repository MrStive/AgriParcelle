import 'dart:async';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:geolocator/geolocator.dart';

import '../models/crop_cycle.dart';
import '../models/cultural_stage.dart';
import '../repositories/offline_repository.dart';
import '../services/stage_photo_capture.dart';

class StageEntryScreen extends StatefulWidget {
  const StageEntryScreen({
    super.key,
    required this.cycle,
    required this.repository,
  });

  final CropCycle cycle;
  final OfflineRepository repository;

  @override
  State<StageEntryScreen> createState() => _StageEntryScreenState();
}

class _StageEntryScreenState extends State<StageEntryScreen> {
  static const _stageTypes = [
    'Préparation du sol',
    'Semis',
    'Levée',
    'Désherbage',
    'Fertilisation',
    'Traitement',
    'Irrigation',
    'Taille',
    'Floraison',
    'Récolte',
    'Autre',
  ];

  final _cost = TextEditingController(text: '0');
  final _inputName = TextEditingController();
  final _inputQuantity = TextEditingController();
  final _inputUnit = TextEditingController();
  final _inputCost = TextEditingController(text: '0');
  final _description = TextEditingController();
  final _photoCapture = StagePhotoCapture();

  String _stageType = _stageTypes.first;
  String _inputType = 'OTHER';
  DateTime _date = DateTime.now();
  CapturedStagePhoto? _photo;
  CulturalStage? _savedStage;
  bool _photoQueued = false;
  bool _capturing = false;
  bool _saving = false;
  String? _error;

  @override
  void dispose() {
    _cost.dispose();
    _inputName.dispose();
    _inputQuantity.dispose();
    _inputUnit.dispose();
    _inputCost.dispose();
    _description.dispose();
    super.dispose();
  }

  Future<void> _pickDate() async {
    final date = await showDatePicker(
      context: context,
      initialDate: _date,
      firstDate: DateTime(2000),
      lastDate: DateTime(2100),
    );
    if (date != null) setState(() => _date = date);
  }

  Future<void> _capturePhoto() async {
    setState(() {
      _capturing = true;
      _error = null;
    });
    try {
      final photo = await _photoCapture.capture();
      if (mounted && photo != null) setState(() => _photo = photo);
    } on StagePhotoCaptureException catch (error) {
      if (mounted) setState(() => _error = error.message);
    } on LocationServiceDisabledException catch (error) {
      if (mounted) setState(() => _error = error.toString());
    } on PermissionDeniedException catch (error) {
      if (mounted) setState(() => _error = error.toString());
    } on TimeoutException {
      if (mounted) setState(() => _error = 'Le GPS n’a pas répondu à temps.');
    } on PlatformException catch (error) {
      if (mounted) setState(() => _error = 'Capture impossible : ${error.message}');
    } on FileSystemException catch (error) {
      if (mounted) setState(() => _error = 'Stockage photo impossible : ${error.message}');
    } finally {
      if (mounted) setState(() => _capturing = false);
    }
  }

  Future<void> _save() async {
    final cost = _number(_cost.text);
    final inputName = _inputName.text.trim();
    final inputQuantity = _number(_inputQuantity.text);
    final inputCost = _number(_inputCost.text);
    final hasInput = inputName.isNotEmpty ||
        _inputQuantity.text.trim().isNotEmpty ||
        _inputUnit.text.trim().isNotEmpty;
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      final stage = _savedStage ??
          await _createStage(
            cost: cost,
            inputName: inputName,
            inputQuantity: inputQuantity,
            inputCost: inputCost,
            hasInput: hasInput,
          );
      _savedStage = stage;
      final photo = _photo;
      if (photo != null && !_photoQueued) {
        await widget.repository.enqueuePhoto(
          stageId: stage.id,
          path: photo.path,
          latitude: photo.latitude,
          longitude: photo.longitude,
          capturedAt: photo.capturedAt,
          accuracyMeters: photo.accuracyMeters,
        );
        _photoQueued = true;
      }
      if (mounted) Navigator.pop(context);
    } on ArgumentError catch (error) {
      if (mounted) setState(() => _error = error.message.toString());
    } on StateError catch (error) {
      if (mounted) setState(() => _error = error.message);
    } on FileSystemException catch (error) {
      if (mounted) {
        setState(() => _error = 'Fichier photo indisponible : ${error.message}');
      }
    } on Exception catch (error) {
      if (mounted) setState(() => _error = 'Enregistrement local impossible : $error');
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<CulturalStage> _createStage({
    required double? cost,
    required String inputName,
    required double? inputQuantity,
    required double? inputCost,
    required bool hasInput,
  }) async {
    if (cost == null ||
        inputCost == null ||
        cost < 0 ||
        inputCost < 0 ||
        (hasInput &&
            (inputName.isEmpty ||
                inputQuantity == null ||
                inputQuantity <= 0 ||
                _inputUnit.text.trim().isEmpty))) {
      throw ArgumentError(
        'Vérifiez le coût de l’étape et les informations de l’intrant.',
      );
    }
    final List<Map<String, dynamic>> inputs = hasInput
        ? <Map<String, dynamic>>[
            {
              'type': _inputType,
              'productName': inputName,
              'quantity': inputQuantity,
              'unit': _inputUnit.text.trim(),
              'cost': inputCost,
              'appliedAt': _date.toUtc().toIso8601String(),
            },
          ]
        : <Map<String, dynamic>>[];
    return widget.repository.recordStage(
      cycleId: widget.cycle.id,
      name: _stageType,
      occurredAt: _date,
      cost: cost,
      inputs: inputs,
      description: _description.text,
    );
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Étape culturale rapide')),
        body: ListView(
          padding: const EdgeInsets.all(18),
          children: [
            Text(
              '${widget.cycle.cropName} · ${widget.cycle.season}',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 4),
            const Text('Saisie en un écran, enregistrée localement sans réseau.'),
            if (_savedStage != null) ...[
              const SizedBox(height: 10),
              const Text(
                'Étape enregistrée. Réessayez pour terminer l’ajout de la photo.',
              ),
            ],
            const SizedBox(height: 18),
            DropdownButtonFormField<String>(
              value: _stageType,
              decoration: const InputDecoration(
                labelText: 'Type d’étape',
                border: OutlineInputBorder(),
              ),
              items: _stageTypes
                  .map((type) => DropdownMenuItem(value: type, child: Text(type)))
                  .toList(growable: false),
              onChanged: (value) {
                if (value != null) setState(() => _stageType = value);
              },
            ),
            const SizedBox(height: 12),
            OutlinedButton.icon(
              onPressed: _pickDate,
              icon: const Icon(Icons.calendar_today),
              label: Text('Date : ${_dateLabel(_date)}'),
            ),
            const SizedBox(height: 12),
            _numberField(_cost, 'Coût de main-d’œuvre / opération'),
            const SizedBox(height: 18),
            Text('Intrant (facultatif)',
                style: Theme.of(context).textTheme.titleSmall),
            const SizedBox(height: 8),
            DropdownButtonFormField<String>(
              value: _inputType,
              decoration: const InputDecoration(
                labelText: 'Type d’intrant',
                border: OutlineInputBorder(),
              ),
              items: const {
                'SEED': 'Semence',
                'FERTILIZER': 'Engrais',
                'PESTICIDE': 'Pesticide',
                'HERBICIDE': 'Herbicide',
                'LABOR': 'Main-d’œuvre',
                'OTHER': 'Autre',
              }
                  .entries
                  .map(
                    (entry) => DropdownMenuItem(
                      value: entry.key,
                      child: Text(entry.value),
                    ),
                  )
                  .toList(growable: false),
              onChanged: (value) {
                if (value != null) setState(() => _inputType = value);
              },
            ),
            const SizedBox(height: 10),
            TextField(
              controller: _inputName,
              textInputAction: TextInputAction.next,
              maxLength: 120,
              decoration: const InputDecoration(
                labelText: 'Nom (engrais, semence, traitement…) ',
                border: OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(child: _numberField(_inputQuantity, 'Quantité')),
                const SizedBox(width: 8),
                Expanded(
                  child: TextField(
                    controller: _inputUnit,
                    textInputAction: TextInputAction.next,
                    maxLength: 16,
                    decoration: const InputDecoration(
                      labelText: 'Unité',
                      hintText: 'kg, L…',
                      border: OutlineInputBorder(),
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            _numberField(_inputCost, 'Coût de l’intrant'),
            const SizedBox(height: 12),
            TextField(
              controller: _description,
              maxLines: 2,
              maxLength: 500,
              decoration: const InputDecoration(
                labelText: 'Observations (facultatif)',
                border: OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 16),
            OutlinedButton.icon(
              onPressed:
                  _capturing || _saving || _savedStage != null ? null : _capturePhoto,
              icon: _capturing
                  ? const SizedBox.square(
                      dimension: 18,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.camera_alt),
              label: Text(_photo == null
                  ? 'Photo géolocalisée (facultatif)'
                  : 'Reprendre la photo'),
            ),
            if (_photo case final photo?) ...[
              const SizedBox(height: 10),
              ClipRRect(
                borderRadius: BorderRadius.circular(12),
                child: Image.file(
                  File(photo.path),
                  height: 190,
                  fit: BoxFit.cover,
                  errorBuilder: (_, __, ___) => const SizedBox(
                    height: 80,
                    child: Center(child: Text('Aperçu photo indisponible')),
                  ),
                ),
              ),
              const SizedBox(height: 6),
              Text(
                '${photo.latitude.toStringAsFixed(5)}, '
                '${photo.longitude.toStringAsFixed(5)} · '
                'précision ${photo.accuracyMeters.toStringAsFixed(0)} m',
                textAlign: TextAlign.center,
              ),
            ],
            if (_error != null) ...[
              const SizedBox(height: 10),
              Text(_error!,
                  style: TextStyle(color: Theme.of(context).colorScheme.error)),
            ],
            const SizedBox(height: 16),
            FilledButton.icon(
              onPressed: _saving || _capturing ? null : _save,
              icon: const Icon(Icons.save),
              label: Text(_saving ? 'Enregistrement…' : 'Enregistrer hors-ligne'),
            ),
          ],
        ),
      );
}

Widget _numberField(TextEditingController controller, String label) => TextField(
      controller: controller,
      keyboardType: const TextInputType.numberWithOptions(decimal: true),
      decoration: InputDecoration(
        labelText: label,
        border: const OutlineInputBorder(),
      ),
    );

double? _number(String value) =>
    double.tryParse(value.trim().replaceAll(',', '.'));

String _dateLabel(DateTime date) =>
    '${date.day.toString().padLeft(2, '0')}/'
    '${date.month.toString().padLeft(2, '0')}/${date.year}';
