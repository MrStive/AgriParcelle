class PlannedReminder {
  const PlannedReminder({
    required this.stageId,
    required this.cycleId,
    required this.parcelId,
    required this.parcelName,
    required this.stageName,
    required this.dueAt,
    required this.status,
    required this.notificationId,
    this.notifiedAt,
  });

  final String stageId;
  final String cycleId;
  final String parcelId;
  final String parcelName;
  final String stageName;
  final DateTime dueAt;
  final String status;
  final int notificationId;
  final DateTime? notifiedAt;

  bool get isDue => !dueAt.isAfter(DateTime.now());
}
