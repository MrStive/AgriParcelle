import { describe, expect, it } from 'vitest';
import {
  buildAccuracyCircle,
  buildRectangleAroundCenter,
  buildSquareFromArea,
  closedBoundary,
  polygonAreaM2,
  polygonCentroid,
  translatePolygon,
} from '../utils/geo';

describe('geo utilities', () => {
  it('builds a 1 ha square polygon centered on user coordinates', () => {
    const poly = buildSquareFromArea(11.52, 3.87, 10_000);
    const ring = poly.coordinates[0];
    expect(ring).toHaveLength(5);
    expect(ring[0]).toEqual(ring[4]);

    const centroid = polygonCentroid(poly);
    expect(centroid[0]).toBeCloseTo(11.52, 5);
    expect(centroid[1]).toBeCloseTo(3.87, 5);

    const areaM2 = polygonAreaM2(poly);
    expect(areaM2).toBeGreaterThan(9900);
    expect(areaM2).toBeLessThan(10100);
  });

  it('builds a rectangle from length and width in meters', () => {
    const poly = buildRectangleAroundCenter(11.52, 3.87, 200, 50);
    const areaM2 = polygonAreaM2(poly);
    expect(areaM2).toBeGreaterThan(9900);
    expect(areaM2).toBeLessThan(10100);
  });

  it('translates polygon cleanly while keeping closed ring', () => {
    const poly = buildSquareFromArea(11.52, 3.87, 10_000);
    const moved = translatePolygon(poly, 0.01, -0.02);
    const centroid = polygonCentroid(moved);
    expect(centroid[0]).toBeCloseTo(11.53, 5);
    expect(centroid[1]).toBeCloseTo(3.85, 5);
    expect(moved.coordinates[0][0]).toEqual(moved.coordinates[0][4]);
  });

  it('builds closed accuracy circles and polygons from at least 3 points', () => {
    expect(closedBoundary([[11.5, 3.8], [11.51, 3.8]])).toBeNull();
    const tri = closedBoundary([[11.5, 3.8], [11.51, 3.8], [11.505, 3.81]]);
    expect(tri?.coordinates[0]).toHaveLength(4);

    const circle = buildAccuracyCircle(11.52, 3.87, 12, 24);
    expect(circle.coordinates[0]).toHaveLength(25);
    expect(circle.coordinates[0][0]).toEqual(circle.coordinates[0][24]);
  });
});
