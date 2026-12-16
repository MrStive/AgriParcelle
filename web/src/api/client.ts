import type { FeatureCollection } from 'geojson';

export type CropType =
  | 'MAIZE'
  | 'COCOA'
  | 'COFFEE'
  | 'CASSAVA'
  | 'PLANTAIN'
  | 'RICE'
  | 'MARKET_GARDEN'
  | 'FALLOW'
  | 'OTHER';
export type ParcelStatus = 'ACTIVE' | 'FALLOW' | 'HARVESTED' | 'ARCHIVED';

export interface GeoJsonPolygon {
  type: 'Polygon';
  coordinates: number[][][];
}

export interface Parcel {
  id: string;
  name: string;
  farmId?: string;
  cropType: CropType;
  status: ParcelStatus;
  areaHectares: number;
  boundary: GeoJsonPolygon;
  createdAt: string;
}

export interface Farm {
  id: string;
  name: string;
  description?: string;
  region?: string;
  city?: string;
  areaHa?: number;
}

export interface Crop {
  id: string;
  code?: string;
  name: string;
  variety?: string;
  theoreticalYieldKgPerHa?: number;
}

export interface StagePhoto {
  id: string;
  stageId: string;
  storageKey: string;
  contentType: string;
  sizeBytes: number;
  originalFilename?: string;
  latitude?: number;
  longitude?: number;
  takenAt?: string;
  uploadedAt: string;
  caption?: string;
}

export type StageInputType = 'SEED' | 'FERTILIZER' | 'PESTICIDE' | 'HERBICIDE' | 'LABOR' | 'OTHER';

export interface StageInput {
  id: string;
  type: StageInputType;
  productName: string;
  quantity: number;
  unit: string;
  appliedAt?: string;
  cost?: number;
}

export interface StageInputRequest {
  type: StageInputType;
  productName: string;
  quantity: number;
  unit: string;
  appliedAt?: string;
  cost?: number;
}

export interface CulturalStage {
  id: string;
  cycleId: string;
  code?: string;
  name: string;
  stageOrder: number;
  status: 'PENDING' | 'IN_PROGRESS' | 'COMPLETED' | 'SKIPPED';
  startDate?: string;
  endDate?: string;
  performedDate?: string;
  description?: string;
  laborPersonDays?: number;
  cost?: number;
  inputs?: StageInput[];
  photos: StagePhoto[];
}

export interface CropCycle {
  id: string;
  parcelId: string;
  cropId: string;
  cropName?: string;
  label?: string;
  variety?: string;
  season?: string;
  startDate: string;
  endDate?: string;
  status: 'PLANNED' | 'IN_PROGRESS' | 'COMPLETED' | 'ABORTED';
  sownAreaHa: number;
  yieldTargetKgPerHa?: number;
  stages: CulturalStage[];
}

export interface Harvest {
  id: string;
  cycleId: string;
  harvestDate: string;
  grossWeightKg: number;
  sortingLossKg: number;
  netWeightKg: number;
  qualityGrade?: string;
  notes?: string;
}

export interface CycleYield {
  cycleId: string;
  parcelId: string;
  parcelName: string;
  cropId: string;
  cropName?: string;
  season?: string;
  sownAreaHa: number;
  harvestCount: number;
  totalNetWeightKg: number;
  netYieldKgPerHa: number;
  targetYieldKgPerHa?: number;
  varianceVsTargetPercent?: number;
  harvests: Harvest[];
}

export interface ParcelYield {
  parcelId: string;
  parcelName: string;
  cycleCount: number;
  totalSownAreaHa: number;
  totalNetWeightKg: number;
  netYieldKgPerHa: number;
  netYieldTonsPerHa: number;
}

export interface CycleYieldSummary {
  cycleId: string;
  parcelId: string;
  parcelName: string;
  cropId: string;
  cropName?: string;
  season?: string;
  targetYieldKgPerHa?: number;
  netYieldKgPerHa: number;
}

export interface FarmYieldAnalytics {
  farmId: string;
  farmName: string;
  totalSownAreaHa: number;
  totalNetWeightKg: number;
  averageNetYieldKgPerHa: number;
  averageNetYieldTonsPerHa: number;
  cycles: CycleYieldSummary[];
  byParcel: ParcelYield[];
}

export interface AuthTokens {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: {
    id: string;
    email: string;
    fullName?: string;
    phone?: string;
    role?: string;
    farmId?: string;
    firstName?: string;
    lastName?: string;
  };
}

export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly code?: string,
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '');
const SESSION_KEY = 'agriparcelle.session';

function readSession(): AuthTokens | null {
  try {
    const stored = sessionStorage.getItem(SESSION_KEY);
    return stored ? (JSON.parse(stored) as AuthTokens) : null;
  } catch {
    return null;
  }
}

function saveSession(tokens: AuthTokens | null) {
  if (tokens) sessionStorage.setItem(SESSION_KEY, JSON.stringify(tokens));
  else sessionStorage.removeItem(SESSION_KEY);
}

let refreshRequest: Promise<AuthTokens> | null = null;

async function renewSession(session: AuthTokens) {
  refreshRequest ??= request<AuthTokens>(
    '/api/v1/auth/refresh',
    {
      method: 'POST',
      body: JSON.stringify({ refreshToken: session.refreshToken }),
    },
    false,
    false,
  ).finally(() => {
    refreshRequest = null;
  });
  const tokens = await refreshRequest;
  saveSession(tokens);
  return tokens;
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  authenticated = true,
  canRefresh = true,
): Promise<T> {
  const session = authenticated ? readSession() : null;
  const headers = new Headers(options.headers);
  headers.set('Accept', 'application/json');
  if (options.body && !(options.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }
  if (session?.accessToken) headers.set('Authorization', `Bearer ${session.accessToken}`);

  const response = await fetch(`${API_BASE_URL}${path}`, { ...options, headers });
  if (response.status === 401 && authenticated && canRefresh && session?.refreshToken) {
    try {
      await renewSession(session);
      return request<T>(path, options, true, false);
    } catch (error) {
      saveSession(null);
      throw error;
    }
  }

  if (!response.ok) {
    const payload: unknown = await response.json().catch(() => null);
    const details =
      payload && typeof payload === 'object'
        ? (payload as { message?: string; detail?: string; code?: string })
        : {};
    throw new ApiError(
      details.message ?? details.detail ?? `La requête a échoué (${response.status}).`,
      response.status,
      details.code,
    );
  }
  if (response.status === 204) return undefined as T;
  return (await response.json()) as T;
}

export function getSession() {
  return readSession();
}

export async function login(email: string, password: string) {
  const tokens = await request<AuthTokens>(
    '/api/v1/auth/login',
    { method: 'POST', body: JSON.stringify({ email, password }) },
    false,
  );
  saveSession(tokens);
  return tokens;
}

export async function register(input: {
  fullName: string;
  email: string;
  phone?: string;
  farmName?: string;
  password: string;
}) {
  const tokens = await request<AuthTokens>(
    '/api/v1/auth/register',
    { method: 'POST', body: JSON.stringify(input) },
    false,
  );
  saveSession(tokens);
  return tokens;
}

export function logout() {
  saveSession(null);
}

export function fetchHealth(signal?: AbortSignal) {
  return request<{ status: string }>('/api/v1/health', { signal }, false);
}

export function fetchFarms() {
  return request<Farm[]>('/api/v1/farms');
}

export function createFarm(input: {
  name: string;
  city?: string;
  region?: string;
  description?: string;
}) {
  return request<{ newId: string }>('/api/v1/farms', {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export async function fetchParcels(farmId: string): Promise<Parcel[]> {
  const collection = await request<FeatureCollection>(
    `/api/v1/farms/${encodeURIComponent(farmId)}/parcels`,
  );
  return collection.features.flatMap((feature) => {
    if (feature.geometry.type !== 'Polygon' || !feature.properties) return [];
    const properties = feature.properties as Record<string, unknown>;
    return [
      {
        id: String(properties.id ?? feature.id),
        farmId: String(properties.farmId ?? farmId),
        name: String(properties.name ?? 'Parcelle sans nom'),
        cropType: String(properties.cropType ?? 'OTHER') as CropType,
        status: String(properties.status ?? 'ACTIVE') as ParcelStatus,
        areaHectares: Number(properties.areaHectares ?? 0),
        createdAt: String(properties.createdAt ?? ''),
        boundary: feature.geometry as GeoJsonPolygon,
      },
    ];
  });
}

export function fetchCrops() {
  return request<Crop[]>('/api/v1/crops');
}

export function fetchCropCycles(parcelId: string) {
  return request<CropCycle[]>(`/api/v1/parcels/${encodeURIComponent(parcelId)}/cycles`);
}

export function fetchCycleYield(cycleId: string) {
  return request<CycleYield>(`/api/v1/cycles/${encodeURIComponent(cycleId)}/yield`);
}

export function createCropCycle(
  parcelId: string,
  input: {
    cropId: string;
    season: string;
    startDate: string;
    variety?: string;
    yieldTargetKgPerHa?: number;
  },
) {
  return request<CropCycle>(`/api/v1/parcels/${encodeURIComponent(parcelId)}/cycles`, {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

function createIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
    const rand = Math.floor(Math.random() * 16);
    const val = char === 'x' ? rand : (rand & 0x3) | 0x8;
    return val.toString(16);
  });
}

export function createCulturalStage(
  cycleId: string,
  input: {
    name: string;
    status?: CulturalStage['status'];
    performedDate?: string;
    description?: string;
    laborPersonDays?: number;
    cost?: number;
    inputs?: StageInputRequest[];
  },
) {
  return request<CulturalStage>(`/api/v1/cycles/${encodeURIComponent(cycleId)}/stages`, {
    method: 'POST',
    headers: { 'X-Idempotency-Key': createIdempotencyKey() },
    body: JSON.stringify(input),
  });
}

export function updateCulturalStage(
  stageId: string,
  input: {
    name?: string;
    status?: CulturalStage['status'];
    performedDate?: string;
    description?: string;
    laborPersonDays?: number;
    cost?: number;
    inputs?: StageInputRequest[];
  },
) {
  return request<CulturalStage>(`/api/v1/stages/${encodeURIComponent(stageId)}`, {
    method: 'PATCH',
    headers: { 'X-Idempotency-Key': createIdempotencyKey() },
    body: JSON.stringify(input),
  });
}

export function createHarvest(
  cycleId: string,
  input: {
    harvestDate: string;
    grossWeightKg: number;
    sortingLossKg: number;
    qualityGrade?: string;
    notes?: string;
  },
) {
  return request<Harvest>(`/api/v1/cycles/${encodeURIComponent(cycleId)}/harvests`, {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function createParcel(
  farmId: string,
  input: { name: string; cropType: CropType; boundary: GeoJsonPolygon },
) {
  return request<{ newId: string }>(
    `/api/v1/farms/${encodeURIComponent(farmId)}/parcels`,
    { method: 'POST', body: JSON.stringify(input) },
  );
}

export function updateParcel(
  parcelId: string,
  input: { boundary: GeoJsonPolygon },
) {
  return request<Parcel>(`/api/v1/parcels/${encodeURIComponent(parcelId)}`, {
    method: 'PATCH',
    body: JSON.stringify(input),
  });
}

export function fetchFarmAnalytics(farmId: string) {
  return request<FarmYieldAnalytics>(
    `/api/v1/farms/${encodeURIComponent(farmId)}/analytics/yields`,
  );
}

export async function uploadStagePhoto(
  stageId: string,
  file: File,
  metadata: { latitude?: number; longitude?: number; caption?: string },
) {
  const body = new FormData();
  body.set('file', file);
  if (metadata.latitude !== undefined) body.set('latitude', String(metadata.latitude));
  if (metadata.longitude !== undefined) body.set('longitude', String(metadata.longitude));
  if (metadata.caption) body.set('caption', metadata.caption);
  return request<StagePhoto>(`/api/v1/stages/${encodeURIComponent(stageId)}/photos`, {
    method: 'POST',
    body,
  });
}

export async function downloadFarmExport(farmId: string, format: 'pdf' | 'csv' | 'geojson') {
  const url = `${API_BASE_URL}/api/v1/farms/${encodeURIComponent(farmId)}/exports?format=${format}`;
  const fetchExport = () =>
    fetch(url, {
      headers: { Authorization: `Bearer ${readSession()?.accessToken ?? ''}` },
    });
  let response = await fetchExport();
  if (response.status === 401) {
    const session = readSession();
    if (session?.refreshToken) {
      try {
        await renewSession(session);
        response = await fetchExport();
      } catch (error) {
        saveSession(null);
        throw error;
      }
    }
  }
  if (!response.ok) {
    const payload: unknown = await response.json().catch(() => null);
    const details =
      payload && typeof payload === 'object'
        ? (payload as { message?: string; detail?: string; code?: string })
        : {};
    throw new ApiError(
      details.message ?? details.detail ?? `L’export a échoué (${response.status}).`,
      response.status,
      details.code,
    );
  }
  return response.blob();
}
