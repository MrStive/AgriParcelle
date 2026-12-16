enum SyncState {
  pendingSync('PENDING_SYNC'),
  synced('SYNCED'),
  conflict('CONFLICT');

  const SyncState(this.value);

  final String value;
}

class SyncQueueItem {
  const SyncQueueItem({
    required this.id,
    required this.entityType,
    required this.entityId,
    required this.method,
    required this.path,
    required this.payload,
    required this.idempotencyKey,
    required this.state,
    this.photoPath,
    this.dependsOnIdempotencyKey,
  });

  final int id;
  final String entityType;
  final String entityId;
  final String method;
  final String path;
  final String payload;
  final String idempotencyKey;
  final SyncState state;
  final String? photoPath;
  final String? dependsOnIdempotencyKey;
}
