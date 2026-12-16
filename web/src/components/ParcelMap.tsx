import type { FeatureCollection } from 'geojson';
import maplibregl, { type GeoJSONSource, type Map as MapLibreMap } from 'maplibre-gl';
import { useEffect, useRef, useState } from 'react';
import type { GeoJsonPolygon, Parcel } from '../api/client';
import {
  buildAccuracyCircle,
  closedBoundary,
  type GeoPosition,
  polygonAreaM2,
  polygonCentroid,
  translatePolygon,
} from '../utils/geo';

const STREET_STYLE: maplibregl.StyleSpecification = {
  version: 8,
  sources: {
    basemap: {
      type: 'raster',
      tiles: ['https://tile.openstreetmap.org/{z}/{x}/{y}.png'],
      tileSize: 256,
      attribution: '© OpenStreetMap contributors',
    },
  },
  layers: [{ id: 'basemap', type: 'raster', source: 'basemap' }],
};

const SATELLITE_STYLE: maplibregl.StyleSpecification = {
  version: 8,
  sources: {
    imagery: {
      type: 'raster',
      tiles: ['https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}'],
      tileSize: 256,
      attribution: 'Tiles © Esri',
    },
  },
  layers: [{ id: 'imagery', type: 'raster', source: 'imagery' }],
};

const SOURCE_ID = 'parcels';
const DRAW_SOURCE_ID = 'parcel-draft';
const USER_ACCURACY_SOURCE_ID = 'user-location-accuracy';
const FILL_LAYER_ID = 'parcels-fill';
const OUTLINE_LAYER_ID = 'parcels-outline';
const DRAW_LAYER_ID = 'parcel-draft-fill';
const DRAW_LINE_ID = 'parcel-draft-line';
const USER_ACCURACY_FILL_ID = 'user-location-accuracy-fill';
const USER_ACCURACY_LINE_ID = 'user-location-accuracy-line';

export type ParcelDrawMode = 'quick' | 'gps' | 'manual';

interface ParcelMapProps {
  parcels: Parcel[];
  selectedId?: string;
  drawing: boolean;
  drawMode?: ParcelDrawMode;
  draftBoundary?: GeoJsonPolygon | null;
  draftPoints?: number[][];
  userLocation?: GeoPosition | null;
  locateSignal?: number;
  editingId?: string;
  satellite: boolean;
  onSelect: (parcelId: string) => void;
  onDrawChange: (boundary: GeoJsonPolygon | null, areaM2: number) => void;
  onEditBoundary: (boundary: GeoJsonPolygon) => void;
  onLocateClick?: () => void;
  onMapCenterChange?: (center: [number, number]) => void;
}

function toFeatureCollection(parcels: Parcel[]): FeatureCollection {
  return {
    type: 'FeatureCollection',
    features: parcels.map((parcel) => ({
      type: 'Feature',
      id: parcel.id,
      geometry: parcel.boundary,
      properties: {
        id: parcel.id,
        name: parcel.name,
        cropType: parcel.cropType,
        status: parcel.status,
        areaHectares: parcel.areaHectares,
      },
    })),
  };
}

function buildDraftFeatureCollection(
  boundary: GeoJsonPolygon | null,
  points: number[][],
): FeatureCollection {
  if (boundary) {
    return {
      type: 'FeatureCollection',
      features: [{ type: 'Feature', properties: {}, geometry: boundary }],
    };
  }
  if (points.length > 1) {
    return {
      type: 'FeatureCollection',
      features: [
        {
          type: 'Feature',
          properties: {},
          geometry: { type: 'LineString', coordinates: points },
        },
      ],
    };
  }
  if (points.length === 1) {
    return {
      type: 'FeatureCollection',
      features: [
        {
          type: 'Feature',
          properties: {},
          geometry: { type: 'Point', coordinates: points[0] },
        },
      ],
    };
  }
  return { type: 'FeatureCollection', features: [] };
}

function buildAccuracyFeatureCollection(location: GeoPosition | null): FeatureCollection {
  if (!location) {
    return { type: 'FeatureCollection', features: [] };
  }
  return {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        properties: {},
        geometry: buildAccuracyCircle(location.lng, location.lat, location.accuracy),
      },
    ],
  };
}

function webglAvailable() {
  try {
    return Boolean(document.createElement('canvas').getContext('webgl2'));
  } catch {
    return false;
  }
}

export function ParcelMap({
  parcels,
  selectedId,
  drawing,
  drawMode = 'manual',
  draftBoundary = null,
  draftPoints = [],
  userLocation = null,
  locateSignal = 0,
  editingId,
  satellite,
  onSelect,
  onDrawChange,
  onEditBoundary,
  onLocateClick,
  onMapCenterChange,
}: ParcelMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<MapLibreMap | null>(null);
  const userMarkerRef = useRef<maplibregl.Marker | null>(null);
  const [mapError, setMapError] = useState('');
  const parcelsRef = useRef(parcels);
  const selectedIdRef = useRef(selectedId);
  const callbacksRef = useRef({
    onSelect,
    onDrawChange,
    onEditBoundary,
    onLocateClick,
    onMapCenterChange,
  });
  const drawingRef = useRef(drawing);
  const drawModeRef = useRef<ParcelDrawMode>(drawMode);
  const draftBoundaryRef = useRef<GeoJsonPolygon | null>(draftBoundary);
  const draftPointsRef = useRef<number[][]>(draftPoints);
  const pointsRef = useRef<number[][]>([]);
  const userLocationRef = useRef<GeoPosition | null>(userLocation);
  const hasCenteredOnUserRef = useRef(false);
  const isDraggingDraftRef = useRef(false);

  parcelsRef.current = parcels;
  selectedIdRef.current = selectedId;
  callbacksRef.current = {
    onSelect,
    onDrawChange,
    onEditBoundary,
    onLocateClick,
    onMapCenterChange,
  };
  drawingRef.current = drawing;
  drawModeRef.current = drawMode;
  draftBoundaryRef.current = draftBoundary;
  draftPointsRef.current = draftPoints;
  userLocationRef.current = userLocation;

  useEffect(() => {
    if (!containerRef.current) return;
    if (!webglAvailable()) {
      setMapError('WebGL est désactivé ou indisponible dans ce navigateur. La carte ne peut pas être affichée.');
      return;
    }

    const initialCenter: [number, number] = userLocationRef.current
      ? [userLocationRef.current.lng, userLocationRef.current.lat]
      : [11.52, 3.87];
    const initialZoom = userLocationRef.current ? 17 : 12;
    if (userLocationRef.current) {
      hasCenteredOnUserRef.current = true;
    }

    let map: MapLibreMap;
    try {
      map = new maplibregl.Map({
        container: containerRef.current,
        style: STREET_STYLE,
        center: initialCenter,
        zoom: initialZoom,
        attributionControl: false,
      });
    } catch (error) {
      setMapError(
        error instanceof Error
          ? `La carte n’a pas pu démarrer : ${error.message}`
          : 'La carte n’a pas pu démarrer.',
      );
      return;
    }
    map.addControl(new maplibregl.NavigationControl({ visualizePitch: false }), 'top-right');

    const locateControl: maplibregl.IControl = {
      onAdd() {
        const wrapper = document.createElement('div');
        wrapper.className = 'maplibregl-ctrl maplibregl-ctrl-group';
        const button = document.createElement('button');
        button.type = 'button';
        button.className = 'map-locate-btn';
        button.title = 'Ma position';
        button.setAttribute('aria-label', 'Ma position');
        button.innerHTML =
          '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="4"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3"/></svg>';
        button.addEventListener('click', (event) => {
          event.stopPropagation();
          callbacksRef.current.onLocateClick?.();
        });
        wrapper.appendChild(button);
        return wrapper;
      },
      onRemove() {},
    };
    map.addControl(locateControl, 'top-right');

    map.addControl(new maplibregl.AttributionControl({ compact: true }), 'bottom-right');
    map.addControl(new maplibregl.ScaleControl({ unit: 'metric' }), 'bottom-left');
    mapRef.current = map;

    const addDataLayers = () => {
      if (!map.getSource(SOURCE_ID)) {
        map.addSource(SOURCE_ID, {
          type: 'geojson',
          data: toFeatureCollection(parcelsRef.current),
        });
      }
      if (!map.getLayer(FILL_LAYER_ID)) {
        map.addLayer({
          id: FILL_LAYER_ID,
          type: 'fill',
          source: SOURCE_ID,
          paint: {
            'fill-color': [
              'case',
              ['==', ['get', 'id'], selectedIdRef.current ?? ''],
              '#a3cf52',
              '#77a94b',
            ],
            'fill-opacity': 0.38,
          },
        });
      }
      if (!map.getLayer(OUTLINE_LAYER_ID)) {
        map.addLayer({
          id: OUTLINE_LAYER_ID,
          type: 'line',
          source: SOURCE_ID,
          paint: {
            'line-color': [
              'case',
              ['==', ['get', 'id'], selectedIdRef.current ?? ''],
              '#f5fff0',
              '#e7f2ce',
            ],
            'line-width': ['case', ['==', ['get', 'id'], selectedIdRef.current ?? ''], 3, 1.5],
          },
        });
      }
      (map.getSource(SOURCE_ID) as GeoJSONSource).setData(
        toFeatureCollection(parcelsRef.current),
      );

      if (!map.getSource(USER_ACCURACY_SOURCE_ID)) {
        map.addSource(USER_ACCURACY_SOURCE_ID, {
          type: 'geojson',
          data: buildAccuracyFeatureCollection(userLocationRef.current),
        });
      }
      if (!map.getLayer(USER_ACCURACY_FILL_ID)) {
        map.addLayer({
          id: USER_ACCURACY_FILL_ID,
          type: 'fill',
          source: USER_ACCURACY_SOURCE_ID,
          paint: { 'fill-color': '#2563eb', 'fill-opacity': 0.14 },
        });
      }
      if (!map.getLayer(USER_ACCURACY_LINE_ID)) {
        map.addLayer({
          id: USER_ACCURACY_LINE_ID,
          type: 'line',
          source: USER_ACCURACY_SOURCE_ID,
          paint: { 'line-color': '#3b82f6', 'line-width': 1.5, 'line-opacity': 0.65 },
        });
      }

      if (!map.getSource(DRAW_SOURCE_ID)) {
        map.addSource(DRAW_SOURCE_ID, {
          type: 'geojson',
          data: buildDraftFeatureCollection(
            draftBoundaryRef.current,
            drawModeRef.current === 'manual' ? pointsRef.current : draftPointsRef.current,
          ),
        });
      }
      if (!map.getLayer(DRAW_LAYER_ID)) {
        map.addLayer({
          id: DRAW_LAYER_ID,
          type: 'fill',
          source: DRAW_SOURCE_ID,
          filter: ['==', '$type', 'Polygon'],
          paint: { 'fill-color': '#f5b942', 'fill-opacity': 0.32 },
        });
      }
      if (!map.getLayer(DRAW_LINE_ID)) {
        map.addLayer({
          id: DRAW_LINE_ID,
          type: 'line',
          source: DRAW_SOURCE_ID,
          paint: { 'line-color': '#e89a22', 'line-width': 3, 'line-dasharray': [2, 1] },
        });
      }
    };

    map.on('style.load', addDataLayers);
    map.on('moveend', () => {
      const center = map.getCenter();
      callbacksRef.current.onMapCenterChange?.([center.lng, center.lat]);
    });

    map.on('click', (event) => {
      if (drawingRef.current) {
        if (drawModeRef.current !== 'manual') return;
        pointsRef.current.push([event.lngLat.lng, event.lngLat.lat]);
        const boundary = closedBoundary(pointsRef.current);
        const source = map.getSource(DRAW_SOURCE_ID) as GeoJSONSource | undefined;
        source?.setData(buildDraftFeatureCollection(boundary, pointsRef.current));
        callbacksRef.current.onDrawChange(boundary, polygonAreaM2(boundary));
        return;
      }

      if (!map.getLayer(FILL_LAYER_ID)) return;
      const features = map.queryRenderedFeatures(event.point, { layers: [FILL_LAYER_ID] });
      const parcelId = features[0]?.properties?.id;
      if (parcelId) callbacksRef.current.onSelect(String(parcelId));
    });

    map.on('mousemove', (event) => {
      if (drawingRef.current) {
        map.getCanvas().style.cursor = drawModeRef.current === 'manual' ? 'crosshair' : '';
        return;
      }
      if (!map.getLayer(FILL_LAYER_ID)) {
        map.getCanvas().style.cursor = '';
        return;
      }
      const features = map.queryRenderedFeatures(event.point, { layers: [FILL_LAYER_ID] });
      map.getCanvas().style.cursor = features.length ? 'pointer' : '';
    });

    return () => {
      userMarkerRef.current?.remove();
      userMarkerRef.current = null;
      map.remove();
      mapRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    const style = satellite ? SATELLITE_STYLE : STREET_STYLE;
    map.setStyle(style);
  }, [satellite]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    const applyData = () => {
      const source = map.getSource(SOURCE_ID) as GeoJSONSource | undefined;
      source?.setData(toFeatureCollection(parcels));
      if (map.getLayer(FILL_LAYER_ID)) {
        map.setPaintProperty(FILL_LAYER_ID, 'fill-color', [
          'case',
          ['==', ['get', 'id'], selectedId ?? ''],
          '#a3cf52',
          '#77a94b',
        ]);
        map.setPaintProperty(OUTLINE_LAYER_ID, 'line-color', [
          'case',
          ['==', ['get', 'id'], selectedId ?? ''],
          '#f5fff0',
          '#e7f2ce',
        ]);
        map.setPaintProperty(OUTLINE_LAYER_ID, 'line-width', [
          'case',
          ['==', ['get', 'id'], selectedId ?? ''],
          3,
          1.5,
        ]);
      }
    };
    if (map.isStyleLoaded()) applyData();
    else map.once('style.load', applyData);
  }, [parcels, selectedId, satellite]);

  // Synchronise le marqueur bleu utilisateur, le cercle de précision et le centrage GPS
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;

    const applyAccuracy = () => {
      (map.getSource(USER_ACCURACY_SOURCE_ID) as GeoJSONSource | undefined)?.setData(
        buildAccuracyFeatureCollection(userLocation),
      );
    };
    if (map.isStyleLoaded()) applyAccuracy();
    else map.once('style.load', applyAccuracy);

    if (!userLocation) {
      userMarkerRef.current?.remove();
      userMarkerRef.current = null;
      return;
    }

    if (!userMarkerRef.current) {
      const element = document.createElement('div');
      element.className = 'user-location-marker';
      element.title = 'Vous êtes ici';
      element.setAttribute('aria-label', 'Vous êtes ici');

      const dot = document.createElement('span');
      dot.className = 'user-location-dot';
      const label = document.createElement('span');
      label.className = 'user-location-label';
      label.textContent = 'Vous êtes ici';
      element.append(dot, label);

      userMarkerRef.current = new maplibregl.Marker({ element, anchor: 'center' })
        .setLngLat([userLocation.lng, userLocation.lat])
        .addTo(map);
    } else {
      userMarkerRef.current.setLngLat([userLocation.lng, userLocation.lat]);
    }

    if (!hasCenteredOnUserRef.current || locateSignal > 0) {
      hasCenteredOnUserRef.current = true;
      map.flyTo({
        center: [userLocation.lng, userLocation.lat],
        zoom: Math.max(map.getZoom(), 17),
        duration: 700,
      });
    }
  }, [userLocation, locateSignal, satellite]);

  // Synchronise le brouillon de création et réinitialise le tracé manuel au changement de mode
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;

    if (!drawing) {
      pointsRef.current = [];
      (map.getSource(DRAW_SOURCE_ID) as GeoJSONSource | undefined)?.setData({
        type: 'FeatureCollection',
        features: [],
      });
      map.getCanvas().style.cursor = '';
      return;
    }

    if (drawMode === 'manual' && !draftBoundary) {
      pointsRef.current = [];
    }

    map.getCanvas().style.cursor = drawMode === 'manual' ? 'crosshair' : '';

    const activePoints = drawMode === 'manual' ? pointsRef.current : draftPoints;
    const applyDraft = () => {
      (map.getSource(DRAW_SOURCE_ID) as GeoJSONSource | undefined)?.setData(
        buildDraftFeatureCollection(draftBoundary, activePoints),
      );
    };
    if (map.isStyleLoaded()) applyDraft();
    else map.once('style.load', applyDraft);
  }, [drawing, drawMode, draftBoundary, draftPoints, satellite]);

  // Poignées de redimensionnement et de déplacement du brouillon (mode rapide)
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !drawing || drawMode !== 'quick' || !draftBoundary) return;
    if (isDraggingDraftRef.current) return;

    const ring = draftBoundary.coordinates[0];
    if (!ring || ring.length < 4) return;
    let currentBoundary: GeoJsonPolygon = {
      type: 'Polygon',
      coordinates: [[...ring.map((point) => [...point])]],
    };
    const vertices = ring.slice(0, -1).map(([lng, lat]) => [lng, lat]);
    const vertexMarkers: maplibregl.Marker[] = [];

    const centerHandle = document.createElement('button');
    centerHandle.type = 'button';
    centerHandle.className = 'center-move-handle';
    centerHandle.title = 'Déplacer la parcelle';
    centerHandle.setAttribute('aria-label', 'Déplacer la parcelle');

    let previousCenter = polygonCentroid(currentBoundary);
    const centerMarker = new maplibregl.Marker({ element: centerHandle, draggable: true })
      .setLngLat(previousCenter)
      .addTo(map);

    const syncDraftSource = (boundary: GeoJsonPolygon) => {
      (map.getSource(DRAW_SOURCE_ID) as GeoJSONSource | undefined)?.setData(
        buildDraftFeatureCollection(boundary, []),
      );
    };

    centerMarker.on('dragstart', () => {
      isDraggingDraftRef.current = true;
      previousCenter = [centerMarker.getLngLat().lng, centerMarker.getLngLat().lat];
    });
    centerMarker.on('drag', () => {
      const nextLngLat = centerMarker.getLngLat();
      const deltaLng = nextLngLat.lng - previousCenter[0];
      const deltaLat = nextLngLat.lat - previousCenter[1];
      previousCenter = [nextLngLat.lng, nextLngLat.lat];
      currentBoundary = translatePolygon(currentBoundary, deltaLng, deltaLat);
      const nextRing = currentBoundary.coordinates[0];
      vertexMarkers.forEach((marker, idx) => {
        if (nextRing[idx]) marker.setLngLat([nextRing[idx][0], nextRing[idx][1]]);
      });
      syncDraftSource(currentBoundary);
      callbacksRef.current.onDrawChange(currentBoundary, polygonAreaM2(currentBoundary));
    });
    centerMarker.on('dragend', () => {
      isDraggingDraftRef.current = false;
      callbacksRef.current.onDrawChange(currentBoundary, polygonAreaM2(currentBoundary));
    });

    vertices.forEach((point, index) => {
      const handle = document.createElement('button');
      handle.type = 'button';
      handle.className = 'vertex-handle';
      handle.setAttribute('aria-label', `Ajuster le coin ${index + 1}`);
      const marker = new maplibregl.Marker({ element: handle, draggable: true })
        .setLngLat([point[0], point[1]])
        .addTo(map);

      marker.on('dragstart', () => {
        isDraggingDraftRef.current = true;
      });
      marker.on('drag', () => {
        const updatedVertices = currentBoundary.coordinates[0]
          .slice(0, -1)
          .map((coord) => [...coord]);
        updatedVertices[index] = [marker.getLngLat().lng, marker.getLngLat().lat];
        currentBoundary = {
          type: 'Polygon',
          coordinates: [[...updatedVertices.map((vertex) => [...vertex]), [...updatedVertices[0]]]],
        };
        const centroid = polygonCentroid(currentBoundary);
        previousCenter = centroid;
        centerMarker.setLngLat(centroid);
        syncDraftSource(currentBoundary);
        callbacksRef.current.onDrawChange(currentBoundary, polygonAreaM2(currentBoundary));
      });
      marker.on('dragend', () => {
        isDraggingDraftRef.current = false;
        callbacksRef.current.onDrawChange(currentBoundary, polygonAreaM2(currentBoundary));
      });
      vertexMarkers.push(marker);
    });

    return () => {
      isDraggingDraftRef.current = false;
      centerMarker.remove();
      vertexMarkers.forEach((marker) => marker.remove());
    };
  }, [drawing, drawMode, draftBoundary]);

  // Repli propre sur l'emprise des parcelles si aucune localisation utilisateur n'a déjà centré la carte
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !parcels.length || hasCenteredOnUserRef.current || userLocationRef.current) return;
    const bounds = new maplibregl.LngLatBounds();
    for (const parcel of parcelsRef.current) {
      for (const ring of parcel.boundary.coordinates) {
        for (const [longitude, latitude] of ring) bounds.extend([longitude, latitude]);
      }
    }
    if (!bounds.isEmpty()) map.fitBounds(bounds, { padding: 72, maxZoom: 15, duration: 500 });
  }, [parcels.length]);

  useEffect(() => {
    const map = mapRef.current;
    const parcel = parcelsRef.current.find((item) => item.id === editingId);
    if (!map || !parcel) return;
    const ring = parcel.boundary.coordinates[0];
    const vertices = ring.slice(0, -1).map(([longitude, latitude]) => [longitude, latitude]);
    const markers: maplibregl.Marker[] = [];

    vertices.forEach((point, index) => {
      const handle = document.createElement('button');
      handle.type = 'button';
      handle.className = 'vertex-handle';
      handle.setAttribute('aria-label', `Déplacer le sommet ${index + 1}`);
      const marker = new maplibregl.Marker({ element: handle, draggable: true })
        .setLngLat([point[0], point[1]])
        .addTo(map);
      marker.on('drag', () => {
        vertices[index] = [marker.getLngLat().lng, marker.getLngLat().lat];
        const boundary: GeoJsonPolygon = {
          type: 'Polygon',
          coordinates: [[...vertices.map((vertex) => [...vertex]), [...vertices[0]]]],
        };
        (map.getSource(SOURCE_ID) as GeoJSONSource | undefined)?.setData(
          toFeatureCollection(
            parcelsRef.current.map((item) =>
              item.id === editingId ? { ...item, boundary } : item,
            ),
          ),
        );
        callbacksRef.current.onEditBoundary(boundary);
      });
      markers.push(marker);
    });
    return () => markers.forEach((marker) => marker.remove());
  }, [editingId]);

  if (mapError) {
    return <div className="map-unavailable" role="status"><strong>Carte indisponible</strong><span>{mapError}</span></div>;
  }

  return (
    <div
      ref={containerRef}
      className={`parcel-map${drawing && drawMode === 'manual' ? ' parcel-map--drawing' : ''}`}
      role="application"
      aria-label="Carte interactive des parcelles agricoles"
    />
  );
}
