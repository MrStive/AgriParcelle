import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:flutter/services.dart';
import 'package:flutter_timezone/flutter_timezone.dart';
import 'package:timezone/data/latest.dart' as tz_data;
import 'package:timezone/timezone.dart' as tz;

import '../models/planned_reminder.dart';
import '../repositories/offline_repository.dart';

class LocalReminderService {
  LocalReminderService({required OfflineRepository repository})
      : _repository = repository;

  final OfflineRepository _repository;
  final FlutterLocalNotificationsPlugin _notifications =
      FlutterLocalNotificationsPlugin();
  final ValueNotifier<String?> lastError = ValueNotifier(null);
  StreamSubscription<void>? _changes;
  bool _ready = false;
  final Set<int> _scheduledIds = {};

  Future<void> start() async {
    if (_ready) {
      await refresh();
      return;
    }
    try {
      tz_data.initializeTimeZones();
      final localTimezone = await FlutterTimezone.getLocalTimezone();
      tz.setLocalLocation(tz.getLocation(localTimezone.identifier));
      final initialized = await _notifications.initialize(
        settings: const InitializationSettings(
          android: AndroidInitializationSettings('@mipmap/ic_launcher'),
          iOS: DarwinInitializationSettings(
            requestAlertPermission: true,
            requestBadgePermission: false,
            requestSoundPermission: true,
          ),
        ),
      );
      if (initialized != true) {
        lastError.value = 'Les notifications locales ne sont pas autorisées.';
        return;
      }
      final notificationsGranted = await _notifications
          .resolvePlatformSpecificImplementation<
              AndroidFlutterLocalNotificationsPlugin>()
          ?.requestNotificationsPermission();
      if (notificationsGranted == false) {
        lastError.value = 'Autorisez les notifications pour recevoir les rappels.';
        return;
      }
      _ready = true;
      _changes ??= _repository.changes.listen(
        (_) => unawaited(refresh()),
        onError: (Object error) {
          lastError.value = 'Lecture des rappels impossible : $error';
        },
      );
      await refresh();
    } on PlatformException catch (error) {
      lastError.value = 'Rappels indisponibles : ${error.message}';
    } on ArgumentError catch (error) {
      lastError.value = 'Fuseau horaire invalide : ${error.message}';
    }
  }

  Future<void> refresh() async {
    try {
      final reminders = await _repository.getPendingReminders();
      if (!_ready) return;
      final currentIds =
          reminders.map((reminder) => reminder.notificationId).toSet();
      for (final staleId in _scheduledIds.difference(currentIds)) {
        await _notifications.cancel(id: staleId);
        _scheduledIds.remove(staleId);
      }
      for (final reminder in reminders) {
        await _schedule(reminder);
        _scheduledIds.add(reminder.notificationId);
      }
      lastError.value = null;
    } on PlatformException catch (error) {
      lastError.value = 'Rappels indisponibles : ${error.message}';
    }
  }

  Future<void> _schedule(PlannedReminder reminder) async {
    final due = reminder.dueAt;
    if (!due.isAfter(DateTime.now())) {
      if (reminder.notifiedAt != null) return;
      await _notifications.show(
        id: reminder.notificationId,
        title: 'Étape culturale à échéance',
        body: '${reminder.stageName} · ${reminder.parcelName}',
        notificationDetails: const NotificationDetails(
          android: AndroidNotificationDetails(
            'agriparcelle_stage_reminders',
            'Rappels culturaux',
            channelDescription: 'Rappels hors-ligne des étapes planifiées',
            importance: Importance.high,
            priority: Priority.high,
          ),
          iOS: DarwinNotificationDetails(),
        ),
        payload: reminder.cycleId,
      );
      await _repository.markReminderNotified(reminder.notificationId);
      return;
    }

    final scheduledAt = tz.TZDateTime(
      tz.local,
      due.year,
      due.month,
      due.day,
      8,
    );
    await _notifications.zonedSchedule(
      id: reminder.notificationId,
      title: 'Étape culturale prévue',
      body: '${reminder.stageName} · ${reminder.parcelName}',
      scheduledDate: scheduledAt,
      notificationDetails: const NotificationDetails(
        android: AndroidNotificationDetails(
          'agriparcelle_stage_reminders',
          'Rappels culturaux',
          channelDescription: 'Rappels hors-ligne des étapes planifiées',
          importance: Importance.defaultImportance,
          priority: Priority.defaultPriority,
        ),
        iOS: DarwinNotificationDetails(),
      ),
      androidScheduleMode: AndroidScheduleMode.inexact,
      payload: reminder.cycleId,
    );
  }

  Future<void> dispose() async {
    await _changes?.cancel();
    lastError.dispose();
  }
}
