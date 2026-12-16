class HealthStatus {
  const HealthStatus({
    required this.status,
    required this.service,
    required this.version,
  });

  factory HealthStatus.fromJson(Map<String, dynamic> json) {
    return HealthStatus(
      status: json['status'] as String? ?? 'UNKNOWN',
      service: json['service'] as String? ?? 'agriparcelle-backend',
      version: json['version'] as String? ?? 'unknown',
    );
  }

  final String status;
  final String service;
  final String version;

  bool get isUp => status.toUpperCase() == 'UP';
}
