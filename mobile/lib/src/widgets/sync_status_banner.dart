import 'package:flutter/material.dart';

import '../sync/sync_service.dart';

class SyncStatusBanner extends StatelessWidget {
  const SyncStatusBanner({super.key, required this.syncService});

  final SyncService syncService;

  @override
  Widget build(BuildContext context) => ValueListenableBuilder<SyncStatus>(
        valueListenable: syncService.status,
        builder: (context, status, _) {
          final color = status.isOnline
              ? const Color(0xFF1E6B3A)
              : const Color(0xFF8A5A00);
          final connection = status.isSyncing
              ? 'Synchronisation…'
              : status.isOnline
                  ? 'En ligne'
                  : 'Hors-ligne';
          final pendingText = status.pendingCount == 1
              ? '1 élément en attente'
              : '${status.pendingCount} éléments en attente';
          final conflictText = status.conflictCount == 0
              ? ''
              : ' · ${status.conflictCount} conflit(s)';

          return Material(
            color: status.isOnline
                ? const Color(0xFFEAF4EC)
                : const Color(0xFFFFF3D9),
            child: InkWell(
              onTap: syncService.syncNow,
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 9),
                child: Row(
                  children: [
                    Icon(
                      status.isOnline ? Icons.cloud_done : Icons.cloud_off,
                      color: color,
                      size: 19,
                    ),
                    const SizedBox(width: 8),
                    Text(
                      connection,
                      style: TextStyle(color: color, fontWeight: FontWeight.w700),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Text(
                        '$pendingText$conflictText',
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(color: color, fontSize: 12),
                      ),
                    ),
                    if (status.lastError != null)
                      Tooltip(
                        message: status.lastError!,
                        child: Icon(Icons.error_outline, color: color, size: 19),
                      ),
                    if (!status.isSyncing)
                      Icon(Icons.sync, color: color, size: 18),
                  ],
                ),
              ),
            ),
          );
        },
      );
}
