import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter_cache_manager/flutter_cache_manager.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:flutter/painting.dart';

class CachedNetworkTileProvider extends TileProvider {
  CachedNetworkTileProvider({required this.cacheManager});

  final CacheManager cacheManager;

  @override
  ImageProvider<Object> getImage(
    TileCoordinates coordinates,
    TileLayer options,
  ) {
    return CachedNetworkImageProvider(
      getTileUrl(coordinates, options),
      cacheManager: cacheManager,
      headers: {
        ...headers,
        'User-Agent': options.userAgentPackageName,
      },
    );
  }
}
