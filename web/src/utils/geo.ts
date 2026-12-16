import type { GeoJsonPolygon } from '../api/client';

export interface GeoPosition {
  lng: number;
  lat: number;
  accuracy: number;
}

const EARTH_RADIUS_M = 6_371_008.8;
const DEG_TO_RAD = Math.PI / 180;

function roundCoord(value: number): number {
  return Math.round(value * 10_000_000) / 10_000_000;
}

function metersToLatDelta(meters: number): number {
  return (meters / EARTH_RADIUS_M) / DEG_TO_RAD;
}

function metersToLngDelta(meters: number, latitude: number): number {
  const cosLat = Math.max(0.01, Math.cos(latitude * DEG_TO_RAD));
  return (meters / (EARTH_RADIUS_M * cosLat)) / DEG_TO_RAD;
}

export function closedBoundary(points: number[][]): GeoJsonPolygon | null {
  if (points.length < 3) return null;
  const ring = [...points.map((point) => [...point]), [...points[0]]];
  return { type: 'Polygon', coordinates: [ring] };
}

export function polygonAreaM2(boundary: GeoJsonPolygon | null): number {
  const ring = boundary?.coordinates[0];
  if (!ring || ring.length < 4) return 0;
  let area = 0;
  for (let index = 0; index < ring.length - 1; index += 1) {
    const [longitude1, latitude1] = ring[index];
    const [longitude2, latitude2] = ring[index + 1];
    const longitudeDelta = (longitude2 - longitude1) * DEG_TO_RAD;
    area +=
      longitudeDelta *
      (2 + Math.sin(latitude1 * DEG_TO_RAD) + Math.sin(latitude2 * DEG_TO_RAD));
  }
  return Math.abs((area * EARTH_RADIUS_M * EARTH_RADIUS_M) / 2);
}

export function buildRectangleAroundCenter(
  lng: number,
  lat: number,
  widthMeters: number,
  heightMeters: number,
): GeoJsonPolygon {
  const safeWidth = Math.max(5, widthMeters);
  const safeHeight = Math.max(5, heightMeters);
  const halfLng = metersToLngDelta(safeWidth / 2, lat);
  const halfLat = metersToLatDelta(safeHeight / 2);

  const minLng = roundCoord(lng - halfLng);
  const maxLng = roundCoord(lng + halfLng);
  const minLat = roundCoord(lat - halfLat);
  const maxLat = roundCoord(lat + halfLat);

  // Anneau orienté anti-horaire (RFC 7946 right-hand rule)
  return {
    type: 'Polygon',
    coordinates: [
      [
        [minLng, minLat],
        [maxLng, minLat],
        [maxLng, maxLat],
        [minLng, maxLat],
        [minLng, minLat],
      ],
    ],
  };
}

export function buildSquareFromArea(lng: number, lat: number, areaM2: number): GeoJsonPolygon {
  const safeArea = Math.max(25, areaM2);
  const side = Math.sqrt(safeArea);
  return buildRectangleAroundCenter(lng, lat, side, side);
}

export function buildAccuracyCircle(
  lng: number,
  lat: number,
  radiusMeters: number,
  steps = 48,
): GeoJsonPolygon {
  const safeRadius = Math.max(2, radiusMeters);
  const ring: number[][] = [];
  for (let i = 0; i < steps; i += 1) {
    const angle = (i / steps) * 2 * Math.PI;
    const dx = Math.cos(angle) * safeRadius;
    const dy = Math.sin(angle) * safeRadius;
    ring.push([
      roundCoord(lng + metersToLngDelta(dx, lat)),
      roundCoord(lat + metersToLatDelta(dy)),
    ]);
  }
  ring.push([...ring[0]]);
  return { type: 'Polygon', coordinates: [ring] };
}

export function polygonCentroid(boundary: GeoJsonPolygon): [number, number] {
  const ring = boundary.coordinates[0];
  if (!ring || ring.length < 4) return [0, 0];
  const vertices = ring.slice(0, -1);
  const sum = vertices.reduce(
    (acc, point) => [acc[0] + point[0], acc[1] + point[1]],
    [0, 0],
  );
  return [sum[0] / vertices.length, sum[1] / vertices.length];
}

export function translatePolygon(
  boundary: GeoJsonPolygon,
  deltaLng: number,
  deltaLat: number,
): GeoJsonPolygon {
  return {
    type: 'Polygon',
    coordinates: boundary.coordinates.map((ring) => {
      const shifted = ring.slice(0, -1).map(([lng, lat]) => [
        roundCoord(lng + deltaLng),
        roundCoord(lat + deltaLat),
      ]);
      return [...shifted, [...shifted[0]]];
    }),
  };
}
