import 'dart:convert';

import 'package:http/http.dart' as http;

import '../models/farm.dart';
import '../models/crop.dart';
import '../models/health_status.dart';
import '../models/parcel.dart';
import '../models/sync_queue_item.dart';

abstract interface class AgriParcelleGateway {
  Future<HealthStatus> health();

  Future<List<Farm>> farms();

  Future<List<Crop>> crops();

  Future<List<Parcel>> parcels(String farmId);

  Future<List<Map<String, dynamic>>> cropCycles(String parcelId);

  Future<Map<String, dynamic>> cycleYield(String cycleId);

  Future<SyncResponse> send(SyncQueueItem item);
}

class AgriParcelleApi implements AgriParcelleGateway {
  AgriParcelleApi({http.Client? client, String? baseUrl, String? token})
      : _client = client ?? http.Client(),
        _baseUrl = (baseUrl ??
                const String.fromEnvironment(
                  'API_BASE_URL',
                  defaultValue: 'http://10.0.2.2:8080',
                ))
            .replaceAll(RegExp(r'/$'), ''),
        _token = token ?? const String.fromEnvironment('API_TOKEN');

  final http.Client _client;
  final String _baseUrl;
  final String _token;

  Map<String, String> get _headers => {
        'Accept': 'application/json',
        if (_token.isNotEmpty) 'Authorization': 'Bearer $_token',
      };

  @override
  Future<HealthStatus> health() async {
    final response = await _client.get(
      Uri.parse('$_baseUrl/api/v1/health'),
      headers: _headers,
    ).timeout(const Duration(seconds: 15));
    _requireSuccess(response, 'Health check');
    return HealthStatus.fromJson(_decodeObject(response.body));
  }

  @override
  Future<List<Farm>> farms() async {
    final response = await _client.get(
      Uri.parse('$_baseUrl/api/v1/farms'),
      headers: _headers,
    ).timeout(const Duration(seconds: 20));
    _requireSuccess(response, 'Farm request');
    final decoded = jsonDecode(response.body);
    if (decoded is! List) {
      throw const AgriParcelleApiException('Farm response was not a JSON array.');
    }
    return decoded
        .whereType<Map<String, dynamic>>()
        .map(Farm.fromJson)
        .toList(growable: false);
  }

  @override
  Future<List<Crop>> crops() async {
    final response = await _client.get(
      Uri.parse('$_baseUrl/api/v1/crops'),
      headers: _headers,
    ).timeout(const Duration(seconds: 20));
    _requireSuccess(response, 'Crop catalogue request');
    final decoded = jsonDecode(response.body);
    if (decoded is! List) {
      throw const AgriParcelleApiException(
        'Crop catalogue response was not a JSON array.',
      );
    }
    return decoded
        .whereType<Map<String, dynamic>>()
        .map(Crop.fromJson)
        .toList(growable: false);
  }

  @override
  Future<List<Parcel>> parcels(String farmId) async {
    final response = await _client.get(
      Uri.parse('$_baseUrl/api/v1/farms/$farmId/parcels'),
      headers: _headers,
    ).timeout(const Duration(seconds: 20));
    _requireSuccess(response, 'Parcel request');
    final collection = _decodeObject(response.body);
    final features = collection['features'];
    if (features is! List) {
      throw const AgriParcelleApiException(
        'Parcel response did not contain a GeoJSON feature list.',
      );
    }

    return features.whereType<Map<String, dynamic>>().map((feature) {
      final properties = feature['properties'] as Map<String, dynamic>? ?? {};
      final geometry = feature['geometry'] as Map<String, dynamic>? ?? {};
      final coordinates = geometry['coordinates'];
      final ring = coordinates is List && coordinates.isNotEmpty
          ? coordinates.first
          : null;
      final boundary = ring is List
          ? ring.whereType<List>().map((point) {
              if (point.length < 2) {
                throw const AgriParcelleApiException(
                  'Parcel GeoJSON contains an invalid coordinate.',
                );
              }
              return GeoPoint(
                (point[1] as num).toDouble(),
                (point[0] as num).toDouble(),
              );
            }).toList(growable: false)
          : const <GeoPoint>[];
      final id = (properties['id'] ?? feature['id']).toString();
      return Parcel(
        id: id,
        remoteId: id,
        farmId: farmId,
        name: properties['name'] as String? ?? 'Parcelle sans nom',
        cropType: properties['cropType'] as String?,
        parcelStatus: properties['status'] as String? ?? 'ACTIVE',
        syncStatus: 'SYNCED',
        soilType: properties['soilType'] as String?,
        areaHectares: (properties['areaHectares'] as num?)?.toDouble() ?? 0,
        perimeterMeters: (properties['perimeterM'] as num?)?.toDouble(),
        boundary: boundary,
      );
    }).toList(growable: false);
  }

  @override
  Future<List<Map<String, dynamic>>> cropCycles(String parcelId) async {
    final response = await _client.get(
      Uri.parse('$_baseUrl/api/v1/parcels/$parcelId/cycles'),
      headers: _headers,
    ).timeout(const Duration(seconds: 20));
    _requireSuccess(response, 'Crop-cycle request');
    final decoded = jsonDecode(response.body);
    if (decoded is! List) {
      throw const AgriParcelleApiException(
        'Crop-cycle response was not a JSON array.',
      );
    }
    return decoded.whereType<Map<String, dynamic>>().toList(growable: false);
  }

  @override
  Future<Map<String, dynamic>> cycleYield(String cycleId) async {
    final response = await _client.get(
      Uri.parse('$_baseUrl/api/v1/cycles/$cycleId/yield'),
      headers: _headers,
    ).timeout(const Duration(seconds: 20));
    _requireSuccess(response, 'Yield request');
    return _decodeObject(response.body);
  }

  @override
  Future<SyncResponse> send(SyncQueueItem item) async {
    final uri = Uri.parse('$_baseUrl${item.path}');
    final headers = {
      ..._headers,
      'X-Idempotency-Key': item.idempotencyKey,
    };

    if (item.entityType == 'PHOTO') {
      final photoPath = item.photoPath;
      if (photoPath == null) {
        throw const AgriParcelleApiException(
          'A queued photo is missing its local file path.',
        );
      }
      final metadata = _decodeObject(item.payload);
      final request = http.MultipartRequest('POST', uri)
        ..headers.addAll(headers)
        ..files.add(await http.MultipartFile.fromPath('file', photoPath));
      for (final key in ['latitude', 'longitude', 'takenAt']) {
        final value = metadata[key];
        if (value != null) request.fields[key] = value.toString();
      }
      final streamed =
          await _client.send(request).timeout(const Duration(seconds: 20));
      final response = await http.Response.fromStream(streamed)
          .timeout(const Duration(seconds: 20));
      return SyncResponse(response.statusCode, response.body);
    }

    final request = http.Request(item.method, uri)
      ..headers.addAll({
        ...headers,
        'Content-Type': 'application/json',
      });
    if (item.payload.isNotEmpty) {
      request.body = item.payload;
    }
    final streamed =
        await _client.send(request).timeout(const Duration(seconds: 20));
    final response = await http.Response.fromStream(streamed)
        .timeout(const Duration(seconds: 20));
    return SyncResponse(response.statusCode, response.body);
  }

  Map<String, dynamic> _decodeObject(String body) {
    final decoded = jsonDecode(body);
    if (decoded is! Map<String, dynamic>) {
      throw const AgriParcelleApiException('Backend response was not a JSON object.');
    }
    return decoded;
  }

  void _requireSuccess(http.Response response, String operation) {
    if (response.statusCode < 200 || response.statusCode >= 300) {
      throw AgriParcelleApiException(
        '$operation failed with status ${response.statusCode}.',
        statusCode: response.statusCode,
      );
    }
  }
}

class SyncResponse {
  const SyncResponse(this.statusCode, this.body);

  final int statusCode;
  final String body;

  String? get createdId {
    try {
      final decoded = jsonDecode(body);
      if (decoded is Map<String, dynamic>) {
        final value = decoded['newId'] ?? decoded['id'] ?? decoded['resourceId'];
        return value?.toString();
      }
    } on FormatException {
      return null;
    }
    return null;
  }
}

class AgriParcelleApiException implements Exception {
  const AgriParcelleApiException(this.message, {this.statusCode});

  final String message;
  final int? statusCode;

  @override
  String toString() => 'AgriParcelleApiException: $message';
}
