import 'package:flutter/material.dart';

import '../models/crop.dart';
import '../models/crop_cycle.dart';
import '../models/cultural_stage.dart';
import '../models/harvest.dart';
import '../models/parcel.dart';
import '../repositories/offline_repository.dart';
import 'stage_entry_screen.dart';

class ParcelCyclesScreen extends StatefulWidget {
  const ParcelCyclesScreen({
    super.key,
    required this.parcel,
    required this.repository,
  });

  final Parcel parcel;
  final OfflineRepository repository;

  @override
  State<ParcelCyclesScreen> createState() => _ParcelCyclesScreenState();
}

class _ParcelCyclesScreenState extends State<ParcelCyclesScreen> {
  late Future<List<CropCycle>> _cycles;

  @override
  void initState() {
    super.initState();
    _cycles = widget.repository.getCycles(widget.parcel.id);
  }

  Future<void> _reload() async {
    setState(() => _cycles = widget.repository.getCycles(widget.parcel.id));
    await _cycles;
  }

  Future<void> _newCampaign() async {
    final created = await Navigator.of(context).push<bool>(
      MaterialPageRoute(
        builder: (_) => CropCycleFormScreen(
          parcel: widget.parcel,
          repository: widget.repository,
        ),
      ),
    );
    if (created == true && mounted) await _reload();
  }

  void _openCycle(CropCycle cycle) {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => CycleWorkspaceScreen(
          parcel: widget.parcel,
          cycle: cycle,
          repository: widget.repository,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(widget.parcel.name)),
        floatingActionButton: FloatingActionButton.extended(
          onPressed: _newCampaign,
          icon: const Icon(Icons.add),
          label: const Text('Nouvelle campagne'),
        ),
        body: FutureBuilder<List<CropCycle>>(
          future: _cycles,
          builder: (context, snapshot) {
            if (snapshot.hasError) {
              return _ErrorState(
                message: 'Chargement des campagnes impossible : ${snapshot.error}',
                onRetry: _reload,
              );
            }
            if (!snapshot.hasData) {
              return const Center(child: CircularProgressIndicator());
            }
            final cycles = snapshot.data!;
            if (cycles.isEmpty) {
              return ListView(
                padding: const EdgeInsets.all(24),
                children: [
                  const SizedBox(height: 52),
                  const Icon(Icons.grass, size: 52),
                  const SizedBox(height: 12),
                  Text(
                    'Aucune culture enregistrée pour ${widget.parcel.name}.',
                    textAlign: TextAlign.center,
                  ),
                  const SizedBox(height: 12),
                  Center(
                    child: OutlinedButton.icon(
                      onPressed: _newCampaign,
                      icon: const Icon(Icons.add),
                      label: const Text('Créer une campagne hors-ligne'),
                    ),
                  ),
                ],
              );
            }
            return RefreshIndicator(
              onRefresh: _reload,
              child: ListView(
                padding: const EdgeInsets.fromLTRB(16, 16, 16, 100),
                children: [
                  Text(
                    'Cultures et campagnes',
                    style: Theme.of(context).textTheme.headlineSmall,
                  ),
                  const SizedBox(height: 12),
                  ...cycles.map(
                    (cycle) => Card(
                      child: ListTile(
                        leading: const CircleAvatar(child: Icon(Icons.grass)),
                        title: Text(cycle.cropName),
                        subtitle: Text(
                          '${cycle.season} · ${cycle.sownAreaHa.toStringAsFixed(2)} ha\n'
                          '${cycle.stages.length} étapes prévues · '
                          '${cycle.syncStatus == 'PENDING_SYNC' ? 'Hors-ligne' : 'Synchronisée'}',
                        ),
                        isThreeLine: true,
                        trailing: const Icon(Icons.chevron_right),
                        onTap: () => _openCycle(cycle),
                      ),
                    ),
                  ),
                ],
              ),
            );
          },
        ),
      );
}

class CropCycleFormScreen extends StatefulWidget {
  const CropCycleFormScreen({
    super.key,
    required this.parcel,
    required this.repository,
  });

  final Parcel parcel;
  final OfflineRepository repository;

  @override
  State<CropCycleFormScreen> createState() => _CropCycleFormScreenState();
}

class _CropCycleFormScreenState extends State<CropCycleFormScreen> {
  late final Future<List<Crop>> _crops;
  late final TextEditingController _season;
  late final TextEditingController _variety;
  late final TextEditingController _area;
  late final TextEditingController _target;
  Crop? _selectedCrop;
  DateTime _startDate = DateTime.now();
  String? _error;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    final year = DateTime.now().year;
    _season = TextEditingController(text: '$year-${(year + 1).toString().substring(2)}');
    _variety = TextEditingController();
    _area = TextEditingController(
      text: widget.parcel.areaHectares.toStringAsFixed(2),
    );
    _target = TextEditingController();
    _crops = widget.repository.getCrops();
  }

  @override
  void dispose() {
    _season.dispose();
    _variety.dispose();
    _area.dispose();
    _target.dispose();
    super.dispose();
  }

  Future<void> _pickDate() async {
    final date = await showDatePicker(
      context: context,
      initialDate: _startDate,
      firstDate: DateTime(2000),
      lastDate: DateTime(2100),
    );
    if (date != null) setState(() => _startDate = date);
  }

  Future<void> _save() async {
    final crop = _selectedCrop;
    final area = double.tryParse(_area.text.replaceAll(',', '.'));
    final targetText = _target.text.trim().replaceAll(',', '.');
    final target = targetText.isEmpty ? null : double.tryParse(targetText);
    if (crop == null || area == null || (targetText.isNotEmpty && target == null)) {
      setState(() => _error = 'Choisissez une culture et vérifiez les nombres saisis.');
      return;
    }

    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      await widget.repository.createCropCycle(
        parcel: widget.parcel,
        crop: crop,
        season: _season.text,
        startDate: _startDate,
        variety: _variety.text,
        sownAreaHa: area,
        yieldTargetKgPerHa: target,
      );
      if (mounted) Navigator.pop(context, true);
    } on ArgumentError catch (error) {
      if (mounted) setState(() => _error = error.message.toString());
    } on StateError catch (error) {
      if (mounted) setState(() => _error = error.message);
    } on Exception catch (error) {
      if (mounted) setState(() => _error = 'Enregistrement local impossible : $error');
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Culture et campagne')),
        body: FutureBuilder<List<Crop>>(
          future: _crops,
          builder: (context, snapshot) {
            if (snapshot.hasError) {
              return _ErrorState(
                message: 'Catalogue local indisponible : ${snapshot.error}',
                onRetry: () => setState(() {}),
              );
            }
            if (!snapshot.hasData) {
              return const Center(child: CircularProgressIndicator());
            }
            final crops = snapshot.data!;
            if (crops.isEmpty) {
              return const _NoCropCatalogue();
            }
            return ListView(
              padding: const EdgeInsets.all(20),
              children: [
                Text(
                  widget.parcel.name,
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                const SizedBox(height: 4),
                Text('Surface parcelle : ${widget.parcel.areaHectares.toStringAsFixed(2)} ha'),
                const SizedBox(height: 20),
                DropdownButtonFormField<Crop>(
                  value: _selectedCrop,
                  decoration: const InputDecoration(
                    labelText: 'Culture',
                    border: OutlineInputBorder(),
                  ),
                  items: crops
                      .map(
                        (crop) => DropdownMenuItem(
                          value: crop,
                          child: Text(crop.name),
                        ),
                      )
                      .toList(growable: false),
                  onChanged: (crop) {
                    setState(() {
                      _selectedCrop = crop;
                      _target.text =
                          crop?.theoreticalYieldKgPerHa?.toStringAsFixed(0) ?? '';
                    });
                  },
                ),
                const SizedBox(height: 14),
                TextField(
                  controller: _season,
                  textInputAction: TextInputAction.next,
                  decoration: const InputDecoration(
                    labelText: 'Campagne / saison',
                    hintText: '2026-27',
                    border: OutlineInputBorder(),
                  ),
                ),
                const SizedBox(height: 14),
                TextField(
                  controller: _variety,
                  textInputAction: TextInputAction.next,
                  decoration: const InputDecoration(
                    labelText: 'Variété (facultatif)',
                    border: OutlineInputBorder(),
                  ),
                ),
                const SizedBox(height: 14),
                OutlinedButton.icon(
                  onPressed: _pickDate,
                  icon: const Icon(Icons.calendar_today),
                  label: Text('Début : ${_dateLabel(_startDate)}'),
                ),
                const SizedBox(height: 14),
                TextField(
                  controller: _area,
                  keyboardType:
                      const TextInputType.numberWithOptions(decimal: true),
                  decoration: const InputDecoration(
                    labelText: 'Surface semée (ha)',
                    border: OutlineInputBorder(),
                  ),
                ),
                const SizedBox(height: 14),
                TextField(
                  controller: _target,
                  keyboardType:
                      const TextInputType.numberWithOptions(decimal: true),
                  decoration: const InputDecoration(
                    labelText: 'Objectif de rendement (kg/ha)',
                    border: OutlineInputBorder(),
                  ),
                ),
                const SizedBox(height: 12),
                const Card(
                  child: Padding(
                    padding: EdgeInsets.all(14),
                    child: Text(
                      'Un itinéraire type de 7 étapes sera créé localement à partir '
                      'de la durée moyenne du cycle. Les rappels fonctionnent sans réseau.',
                    ),
                  ),
                ),
                if (_error != null) ...[
                  const SizedBox(height: 8),
                  Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
                ],
                const SizedBox(height: 16),
                FilledButton.icon(
                  onPressed: _saving ? null : _save,
                  icon: const Icon(Icons.save),
                  label: Text(_saving ? 'Enregistrement…' : 'Enregistrer hors-ligne'),
                ),
              ],
            );
          },
        ),
      );
}

class CycleWorkspaceScreen extends StatefulWidget {
  const CycleWorkspaceScreen({
    super.key,
    required this.parcel,
    required this.cycle,
    required this.repository,
  });

  final Parcel parcel;
  final CropCycle cycle;
  final OfflineRepository repository;

  @override
  State<CycleWorkspaceScreen> createState() => _CycleWorkspaceScreenState();
}

class _CycleWorkspaceScreenState extends State<CycleWorkspaceScreen> {
  List<CulturalStage> _stages = const [];
  List<Harvest> _harvests = const [];
  double _productionCost = 0;
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final stages = await widget.repository.getStages(widget.cycle.id);
      final harvests = await widget.repository.getHarvests(widget.cycle.id);
      final cost = await widget.repository.getProductionCost(widget.cycle.id);
      if (!mounted) return;
      setState(() {
        _stages = stages;
        _harvests = harvests;
        _productionCost = cost;
        _loading = false;
      });
    } on Exception catch (error) {
      if (mounted) setState(() {
        _error = 'Données locales indisponibles : $error';
        _loading = false;
      });
    }
  }

  Future<void> _open(Widget screen) async {
    await Navigator.of(context).push<void>(
      MaterialPageRoute(builder: (_) => screen),
    );
    if (mounted) await _load();
  }

  @override
  Widget build(BuildContext context) {
    final balance = YieldBalance.calculate(
      harvests: _harvests,
      sownAreaHa: widget.cycle.sownAreaHa,
      targetYieldKgPerHa: widget.cycle.yieldTargetKgPerHa,
      productionCost: _productionCost,
    );
    return Scaffold(
      appBar: AppBar(title: Text(widget.cycle.cropName)),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? _ErrorState(message: _error!, onRetry: _load)
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(16, 16, 16, 32),
                    children: [
                      Text(
                        '${widget.parcel.name} · ${widget.cycle.season}',
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      const SizedBox(height: 4),
                      Text(
                        '${widget.cycle.sownAreaHa.toStringAsFixed(2)} ha · '
                        'Début ${_dateLabel(widget.cycle.startDate)}',
                      ),
                      if (widget.cycle.variety != null)
                        Text('Variété : ${widget.cycle.variety}'),
                      const SizedBox(height: 16),
                      Row(
                        children: [
                          Expanded(
                            child: FilledButton.icon(
                              onPressed: () => _open(
                                StageEntryScreen(
                                  cycle: widget.cycle,
                                  repository: widget.repository,
                                ),
                              ),
                              icon: const Icon(Icons.add_task),
                              label: const Text('Étape rapide'),
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: OutlinedButton.icon(
                              onPressed: () => _open(
                                HarvestEntryScreen(
                                  cycle: widget.cycle,
                                  repository: widget.repository,
                                ),
                              ),
                              icon: const Icon(Icons.scale),
                              label: const Text('Récolte'),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      OutlinedButton.icon(
                        onPressed: () => _open(
                          YieldBalanceScreen(
                            cycle: widget.cycle,
                            parcelName: widget.parcel.name,
                            repository: widget.repository,
                          ),
                        ),
                        icon: const Icon(Icons.analytics_outlined),
                        label: const Text('Bilan de rendement'),
                      ),
                      const SizedBox(height: 16),
                      Card(
                        child: ListTile(
                          title: const Text('Bilan provisoire'),
                          subtitle: Text(
                            '${balance.netYieldKgPerHa.toStringAsFixed(0)} kg/ha · '
                            '${balance.netYieldTonsPerHa.toStringAsFixed(2)} t/ha',
                          ),
                          trailing: Text(
                            '${_harvests.length} récolte(s)',
                            textAlign: TextAlign.end,
                          ),
                        ),
                      ),
                      const SizedBox(height: 18),
                      Text('Itinéraire et interventions',
                          style: Theme.of(context).textTheme.titleMedium),
                      const SizedBox(height: 8),
                      if (_stages.isEmpty)
                        const Card(
                          child: Padding(
                            padding: EdgeInsets.all(16),
                            child: Text('Aucune étape locale.'),
                          ),
                        )
                      else
                        ..._stages.map(
                          (stage) => Card(
                            child: ListTile(
                              leading: Icon(
                                stage.status == 'COMPLETED'
                                    ? Icons.check_circle
                                    : Icons.event_available,
                                color: stage.status == 'COMPLETED'
                                    ? Colors.green
                                    : null,
                              ),
                              title: Text(stage.name),
                              subtitle: Text(
                                '${_dateLabel(stage.occurredAt)} · '
                                '${stage.status == 'COMPLETED' ? 'Réalisée' : 'Planifiée'}'
                                '${stage.cost > 0 ? ' · coût ${stage.cost.toStringAsFixed(0)}' : ''}'
                                '${stage.syncStatus == 'PENDING_SYNC' ? ' · à synchroniser' : ''}',
                              ),
                              isThreeLine: true,
                            ),
                          ),
                        ),
                      if (_harvests.isNotEmpty) ...[
                        const SizedBox(height: 12),
                        Text('Récoltes',
                            style: Theme.of(context).textTheme.titleMedium),
                        ..._harvests.map(
                          (harvest) => ListTile(
                            leading: const Icon(Icons.inventory_2_outlined),
                            title: Text(
                              '${harvest.netWeightKg.toStringAsFixed(0)} kg nets',
                            ),
                            subtitle: Text(
                              '${_dateLabel(harvest.harvestDate)} · '
                              '${harvest.qualityGrade ?? 'Qualité non renseignée'}'
                              '${harvest.moisturePercent == null ? '' : ' · ${harvest.moisturePercent!.toStringAsFixed(1)} % humidité'}',
                            ),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
    );
  }
}

class HarvestEntryScreen extends StatefulWidget {
  const HarvestEntryScreen({
    super.key,
    required this.cycle,
    required this.repository,
  });

  final CropCycle cycle;
  final OfflineRepository repository;

  @override
  State<HarvestEntryScreen> createState() => _HarvestEntryScreenState();
}

class _HarvestEntryScreenState extends State<HarvestEntryScreen> {
  final _gross = TextEditingController();
  final _loss = TextEditingController(text: '0');
  final _moisture = TextEditingController();
  final _notes = TextEditingController();
  DateTime _date = DateTime.now();
  String? _quality;
  String? _error;
  bool _saving = false;

  @override
  void dispose() {
    _gross.dispose();
    _loss.dispose();
    _moisture.dispose();
    _notes.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    final gross = _number(_gross.text);
    final losses = _number(_loss.text);
    final moistureText = _moisture.text.trim();
    final moisture = moistureText.isEmpty ? null : _number(moistureText);
    if (gross == null || losses == null ||
        (moistureText.isNotEmpty && moisture == null)) {
      setState(() => _error = 'Vérifiez les poids et le taux d’humidité.');
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      await widget.repository.recordHarvest(
        cycleId: widget.cycle.id,
        grossWeightKg: gross,
        sortingLossKg: losses,
        moisturePercent: moisture,
        qualityGrade: _quality,
        harvestDate: _date,
        notes: _notes.text,
      );
      if (mounted) Navigator.pop(context);
    } on ArgumentError catch (error) {
      if (mounted) setState(() => _error = error.message.toString());
    } on StateError catch (error) {
      if (mounted) setState(() => _error = error.message);
    } on Exception catch (error) {
      if (mounted) setState(() => _error = 'Enregistrement local impossible : $error');
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Saisie de récolte')),
        body: ListView(
          padding: const EdgeInsets.all(20),
          children: [
            Text('Campagne ${widget.cycle.season} · ${widget.cycle.cropName}'),
            const SizedBox(height: 14),
            _NumberField(controller: _gross, label: 'Poids brut (kg)'),
            const SizedBox(height: 12),
            _NumberField(controller: _loss, label: 'Pertes / tri (kg)'),
            const SizedBox(height: 12),
            _NumberField(controller: _moisture, label: 'Humidité (%)'),
            const SizedBox(height: 12),
            DropdownButtonFormField<String>(
              value: _quality,
              decoration: const InputDecoration(
                labelText: 'Qualité',
                border: OutlineInputBorder(),
              ),
              items: const ['A', 'B', 'C', 'PREMIUM', 'STANDARD', 'OTHER']
                  .map((grade) => DropdownMenuItem(
                        value: grade,
                        child: Text(grade),
                      ))
                  .toList(),
              onChanged: (value) => setState(() => _quality = value),
            ),
            const SizedBox(height: 12),
            OutlinedButton.icon(
              onPressed: () async {
                final selected = await showDatePicker(
                  context: context,
                  initialDate: _date,
                  firstDate: DateTime(2000),
                  lastDate: DateTime(2100),
                );
                if (selected != null) setState(() => _date = selected);
              },
              icon: const Icon(Icons.calendar_today),
              label: Text('Date : ${_dateLabel(_date)}'),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _notes,
              maxLines: 3,
              decoration: const InputDecoration(
                labelText: 'Notes',
                border: OutlineInputBorder(),
              ),
            ),
            if (_error != null) ...[
              const SizedBox(height: 8),
              Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            ],
            const SizedBox(height: 18),
            FilledButton.icon(
              onPressed: _saving ? null : _save,
              icon: const Icon(Icons.save),
              label: Text(_saving ? 'Enregistrement…' : 'Enregistrer hors-ligne'),
            ),
            const SizedBox(height: 8),
            const Text(
              'Le bilan net est calculé localement : poids brut moins pertes.',
              textAlign: TextAlign.center,
            ),
          ],
        ),
      );
}

class YieldBalanceScreen extends StatefulWidget {
  const YieldBalanceScreen({
    super.key,
    required this.cycle,
    required this.parcelName,
    required this.repository,
  });

  final CropCycle cycle;
  final String parcelName;
  final OfflineRepository repository;

  @override
  State<YieldBalanceScreen> createState() => _YieldBalanceScreenState();
}

class _YieldBalanceScreenState extends State<YieldBalanceScreen> {
  late Future<(List<Harvest>, double)> _data;

  @override
  void initState() {
    super.initState();
    _data = _load();
  }

  Future<(List<Harvest>, double)> _load() async => (
        await widget.repository.getHarvests(widget.cycle.id),
        await widget.repository.getProductionCost(widget.cycle.id),
      );

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Bilan de rendement')),
        body: FutureBuilder<(List<Harvest>, double)>(
          future: _data,
          builder: (context, snapshot) {
            if (snapshot.hasError) {
              return _ErrorState(
                message: 'Calcul local impossible : ${snapshot.error}',
                onRetry: () => setState(() => _data = _load()),
              );
            }
            if (!snapshot.hasData) {
              return const Center(child: CircularProgressIndicator());
            }
            final (harvests, cost) = snapshot.data!;
            final balance = YieldBalance.calculate(
              harvests: harvests,
              sownAreaHa: widget.cycle.sownAreaHa,
              targetYieldKgPerHa: widget.cycle.yieldTargetKgPerHa,
              productionCost: cost,
            );
            final variance = balance.variancePercent;
            return ListView(
              padding: const EdgeInsets.all(20),
              children: [
                Text(
                  '${widget.parcelName} · ${widget.cycle.cropName}',
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                Text('Campagne ${widget.cycle.season} · hors-ligne'),
                const SizedBox(height: 20),
                _MetricCard(
                  label: 'Poids net cumulé',
                  value: '${balance.netWeightKg.toStringAsFixed(1)} kg',
                  icon: Icons.scale,
                ),
                _MetricCard(
                  label: 'Rendement net',
                  value: '${balance.netYieldKgPerHa.toStringAsFixed(1)} kg/ha',
                  detail: '${balance.netYieldTonsPerHa.toStringAsFixed(3)} t/ha',
                  icon: Icons.agriculture,
                ),
                _MetricCard(
                  label: 'Écart vs objectif',
                  value: variance == null
                      ? 'Objectif non défini'
                      : '${variance >= 0 ? '+' : ''}${variance.toStringAsFixed(1)} %',
                  detail: balance.targetYieldKgPerHa == null
                      ? null
                      : 'Cible ${balance.targetYieldKgPerHa!.toStringAsFixed(0)} kg/ha',
                  icon: Icons.track_changes,
                ),
                _MetricCard(
                  label: 'Coût de production cumulé',
                  value: balance.productionCost.toStringAsFixed(0),
                  detail: 'Devise locale',
                  icon: Icons.payments_outlined,
                ),
                _MetricCard(
                  label: 'Coût unitaire',
                  value: balance.unitCostPerKg == null
                      ? '—'
                      : '${balance.unitCostPerKg!.toStringAsFixed(2)} / kg',
                  detail: 'Calculé sur le poids net récolté',
                  icon: Icons.price_check,
                ),
                const SizedBox(height: 8),
                Text(
                  '${harvests.length} récolte(s) · ${widget.cycle.sownAreaHa.toStringAsFixed(2)} ha semés',
                  textAlign: TextAlign.center,
                ),
              ],
            );
          },
        ),
      );
}

class _MetricCard extends StatelessWidget {
  const _MetricCard({
    required this.label,
    required this.value,
    required this.icon,
    this.detail,
  });

  final String label;
  final String value;
  final String? detail;
  final IconData icon;

  @override
  Widget build(BuildContext context) => Card(
        child: ListTile(
          leading: Icon(icon, color: Theme.of(context).colorScheme.primary),
          title: Text(label),
          subtitle: detail == null ? null : Text(detail!),
          trailing: Text(
            value,
            style: Theme.of(context).textTheme.titleMedium?.copyWith(
                  fontWeight: FontWeight.w700,
                ),
          ),
        ),
      );
}

class _NumberField extends StatelessWidget {
  const _NumberField({required this.controller, required this.label});

  final TextEditingController controller;
  final String label;

  @override
  Widget build(BuildContext context) => TextField(
        controller: controller,
        keyboardType: const TextInputType.numberWithOptions(decimal: true),
        decoration: InputDecoration(
          labelText: label,
          border: const OutlineInputBorder(),
        ),
      );
}

class _NoCropCatalogue extends StatelessWidget {
  const _NoCropCatalogue();

  @override
  Widget build(BuildContext context) => const Center(
        child: Padding(
          padding: EdgeInsets.all(24),
          child: Text(
            'Le catalogue des cultures n’est pas encore disponible hors-ligne. '
            'Connectez-vous une fois et actualisez pour le mettre en cache.',
            textAlign: TextAlign.center,
          ),
        ),
      );
}

class _ErrorState extends StatelessWidget {
  const _ErrorState({required this.message, required this.onRetry});

  final String message;
  final Future<void> Function() onRetry;

  @override
  Widget build(BuildContext context) => Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(message, textAlign: TextAlign.center),
              const SizedBox(height: 12),
              OutlinedButton.icon(
                onPressed: onRetry,
                icon: const Icon(Icons.refresh),
                label: const Text('Réessayer'),
              ),
            ],
          ),
        ),
      );
}

String _dateLabel(DateTime date) =>
    '${date.day.toString().padLeft(2, '0')}/'
    '${date.month.toString().padLeft(2, '0')}/${date.year}';

double? _number(String value) => double.tryParse(value.trim().replaceAll(',', '.'));
