import 'package:flutter/material.dart';

import '../models/planned_reminder.dart';
import '../repositories/offline_repository.dart';
import '../services/local_reminder_service.dart';

class RemindersScreen extends StatefulWidget {
  const RemindersScreen({
    super.key,
    required this.repository,
    required this.reminderService,
  });

  final OfflineRepository repository;
  final LocalReminderService reminderService;

  @override
  State<RemindersScreen> createState() => _RemindersScreenState();
}

class _RemindersScreenState extends State<RemindersScreen> {
  late Future<List<PlannedReminder>> _reminders;

  @override
  void initState() {
    super.initState();
    _reminders = widget.repository.getPendingReminders();
  }

  Future<void> _reload() async {
    await widget.reminderService.start();
    await widget.reminderService.refresh();
    setState(() => _reminders = widget.repository.getPendingReminders());
    await _reminders;
  }

  Future<void> _complete(PlannedReminder reminder) async {
    try {
      await widget.repository.completeReminder(
        reminder.cycleId,
        reminder.stageName,
      );
      if (mounted) await _reload();
    } on Exception catch (error) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Impossible de terminer le rappel : $error')),
        );
      }
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Rappels culturaux')),
        body: FutureBuilder<List<PlannedReminder>>(
          future: _reminders,
          builder: (context, snapshot) {
            if (snapshot.hasError) {
              return Center(
                child: Padding(
                  padding: const EdgeInsets.all(24),
                  child: Text(
                    'Lecture des rappels impossible : ${snapshot.error}',
                    textAlign: TextAlign.center,
                  ),
                ),
              );
            }
            if (!snapshot.hasData) {
              return const Center(child: CircularProgressIndicator());
            }
            final reminders = snapshot.data!;
            if (reminders.isEmpty) {
              return const Center(
                child: Padding(
                  padding: EdgeInsets.all(24),
                  child: Text(
                    'Aucun rappel à venir. Les échéances des itinéraires enregistrés '
                    'seront affichées ici, même hors-ligne.',
                    textAlign: TextAlign.center,
                  ),
                ),
              );
            }
            return RefreshIndicator(
              onRefresh: _reload,
              child: ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  ValueListenableBuilder<String?>(
                    valueListenable: widget.reminderService.lastError,
                    builder: (context, error, _) => error == null
                        ? const SizedBox.shrink()
                        : Card(
                            color: Theme.of(context).colorScheme.errorContainer,
                            child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Text(error),
                            ),
                          ),
                  ),
                  ...reminders.map(
                    (reminder) => Card(
                      child: ListTile(
                        leading: Icon(
                          reminder.isDue
                              ? Icons.notifications_active_outlined
                              : Icons.notifications_none,
                        ),
                        title: Text(reminder.stageName),
                        subtitle: Text(
                          '${reminder.parcelName} · ${_formatDate(reminder.dueAt)}'
                          '${reminder.isDue ? ' · Échéance atteinte' : ''}',
                        ),
                        trailing: IconButton(
                          tooltip: 'Marquer comme réalisée',
                          onPressed: () => _complete(reminder),
                          icon: const Icon(Icons.check_circle_outline),
                        ),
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

String _formatDate(DateTime date) =>
    '${date.day.toString().padLeft(2, '0')}/'
    '${date.month.toString().padLeft(2, '0')}/${date.year}';
