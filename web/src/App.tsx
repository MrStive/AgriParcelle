import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState, type FormEvent, type ReactNode } from 'react';
import {
  ApiError,
  createCropCycle,
  createCulturalStage,
  createFarm,
  createHarvest,
  createParcel,
  downloadFarmExport,
  fetchCrops,
  fetchCropCycles,
  fetchCycleYield,
  fetchFarmAnalytics,
  fetchFarms,
  fetchHealth,
  fetchParcels,
  getSession,
  login,
  logout,
  register,
  updateCulturalStage,
  updateParcel,
  uploadStagePhoto,
  type Crop,
  type CropCycle,
  type CulturalStage,
  type Farm,
  type FarmYieldAnalytics,
  type GeoJsonPolygon,
  type Parcel,
  type StageInputRequest,
  type StageInputType,
} from './api/client';
import type { ParcelDrawMode } from './components/ParcelMap';
import {
  buildRectangleAroundCenter,
  buildSquareFromArea,
  closedBoundary,
  type GeoPosition,
  polygonAreaM2,
} from './utils/geo';

const ParcelMap = lazy(() =>
  import('./components/ParcelMap').then((module) => ({ default: module.ParcelMap })),
);

type ViewName = 'map' | 'parcels' | 'analytics';
type HealthState = 'checking' | 'up' | 'down';

const STAGE_STATUS_LABELS: Record<CulturalStage['status'], string> = {
  PENDING: 'À venir',
  IN_PROGRESS: 'En cours',
  COMPLETED: 'Terminée',
  SKIPPED: 'Ignorée',
};

const INPUT_TYPE_LABELS: Record<StageInputType, string> = {
  SEED: 'Semences',
  FERTILIZER: 'Engrais',
  PESTICIDE: 'Pesticide',
  HERBICIDE: 'Herbicide',
  LABOR: 'Main-d’œuvre',
  OTHER: 'Autre',
};

const INPUT_TYPES = Object.keys(INPUT_TYPE_LABELS) as StageInputType[];

const CROP_LABELS: Record<Parcel['cropType'], string> = {
  MAIZE: 'Maïs',
  COCOA: 'Cacao',
  COFFEE: 'Café',
  CASSAVA: 'Manioc',
  PLANTAIN: 'Plantain',
  RICE: 'Riz',
  MARKET_GARDEN: 'Maraîchage',
  FALLOW: 'Jachère',
  OTHER: 'Autre',
};

const STATUS_LABELS: Record<Parcel['status'], string> = {
  ACTIVE: 'En culture',
  FALLOW: 'En jachère',
  HARVESTED: 'Récoltée',
  ARCHIVED: 'Archivée',
};

const CROP_TYPES = Object.keys(CROP_LABELS) as Parcel['cropType'][];

function areaOf(boundary: GeoJsonPolygon) {
  const ring = boundary.coordinates[0];
  if (!ring || ring.length < 4) return 0;
  const radius = 6_371_008.8;
  let total = 0;
  for (let index = 0; index < ring.length - 1; index += 1) {
    const [lng1, lat1] = ring[index];
    const [lng2, lat2] = ring[index + 1];
    total +=
      ((lng2 - lng1) * Math.PI) / 180 *
      (2 + Math.sin((lat1 * Math.PI) / 180) + Math.sin((lat2 * Math.PI) / 180));
  }
  return Math.abs((total * radius * radius) / 2);
}

function formatArea(hectares: number) {
  return hectares < 0.01
    ? `${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(hectares * 10_000)} m²`
    : `${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 }).format(hectares)} ha`;
}

function formatNumber(value: number, digits = 0) {
  return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: digits }).format(value);
}

function friendlyError(error: unknown) {
  if (error instanceof ApiError && error.status === 409) {
    return `Cette parcelle chevauche une parcelle existante. ${error.message}`;
  }
  return error instanceof Error ? error.message : 'Une erreur inattendue est survenue.';
}

export default function App() {
  const [session, setSession] = useState(getSession);
  const [authMode, setAuthMode] = useState<'login' | 'register'>('login');
  const [health, setHealth] = useState<HealthState>('checking');
  const [farms, setFarms] = useState<Farm[]>([]);
  const [farmId, setFarmId] = useState('');
  const [parcels, setParcels] = useState<Parcel[]>([]);
  const [crops, setCrops] = useState<Crop[]>([]);
  const [analytics, setAnalytics] = useState<FarmYieldAnalytics | null>(null);
  const [view, setView] = useState<ViewName>('map');
  const [selectedId, setSelectedId] = useState('');
  const [cycles, setCycles] = useState<CropCycle[]>([]);
  const [cycleYields, setCycleYields] = useState<Record<string, Awaited<ReturnType<typeof fetchCycleYield>>>>({});
  const [detailVersion, setDetailVersion] = useState(0);
  const [detailLoading, setDetailLoading] = useState(false);
  const [farmLoading, setFarmLoading] = useState(false);
  const [error, setError] = useState('');
  const [drawing, setDrawing] = useState(false);
  const [drawMode, setDrawMode] = useState<ParcelDrawMode>('quick');
  const [quickShape, setQuickShape] = useState<'area' | 'dimensions'>('area');
  const [quickAreaValue, setQuickAreaValue] = useState('1');
  const [quickAreaUnit, setQuickAreaUnit] = useState<'ha' | 'm2'>('ha');
  const [quickLengthM, setQuickLengthM] = useState('100');
  const [quickWidthM, setQuickWidthM] = useState('100');
  const [gpsPoints, setGpsPoints] = useState<number[][]>([]);
  const [gpsReading, setGpsReading] = useState<GeoPosition | null>(null);
  const [gpsFilterMessage, setGpsFilterMessage] = useState('');
  const [userLocation, setUserLocation] = useState<GeoPosition | null>(null);
  const [geoStatus, setGeoStatus] = useState<'idle' | 'locating' | 'ready' | 'denied' | 'unavailable'>('idle');
  const [locateSignal, setLocateSignal] = useState(0);
  const [mapCenter, setMapCenter] = useState<[number, number]>([11.52, 3.87]);
  const [draftBoundary, setDraftBoundary] = useState<GeoJsonPolygon | null>(null);
  const [draftAreaM2, setDraftAreaM2] = useState(0);
  const [draftParcelName, setDraftParcelName] = useState('');
  const [draftCropType, setDraftCropType] = useState<Parcel['cropType']>('MAIZE');
  const initialLocateRequestedRef = useRef(false);
  const quickCustomEditedRef = useRef(false);
  const [editingId, setEditingId] = useState('');
  const [editBoundary, setEditBoundary] = useState<GeoJsonPolygon | null>(null);
  const [satellite, setSatellite] = useState(false);
  const [showFarmForm, setShowFarmForm] = useState(false);
  const [showCycleForm, setShowCycleForm] = useState(false);
  const [showHarvestForm, setShowHarvestForm] = useState(false);
  const [exporting, setExporting] = useState('');
  const [busy, setBusy] = useState(false);
  const [photoPreviews, setPhotoPreviews] = useState<Record<string, string>>({});

  const selectedFarm = farms.find((farm) => farm.id === farmId);
  const selectedParcel = parcels.find((parcel) => parcel.id === selectedId);
  const selectedCycle =
    cycles.find((cycle) => cycle.status === 'IN_PROGRESS') ?? cycles[0];
  const activeParcels = parcels.filter((parcel) => parcel.status === 'ACTIVE').length;
  const totalArea = parcels.reduce((sum, parcel) => sum + parcel.areaHectares, 0);
  const reportError = useCallback((apiError: unknown) => {
    if (apiError instanceof ApiError && apiError.status === 401) {
      logout();
      setSession(null);
    }
    setError(friendlyError(apiError));
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    fetchHealth(controller.signal)
      .then(() => setHealth('up'))
      .catch(() => setHealth('down'));
    return () => controller.abort();
  }, []);

  const loadFarms = useCallback(async () => {
    setFarmLoading(true);
    setError('');
    try {
      const availableFarms = await fetchFarms();
      setFarms(availableFarms);
      setFarmId((current) =>
        availableFarms.some((farm) => farm.id === current)
          ? current
          : (availableFarms[0]?.id ?? ''),
      );
    } catch (loadError) {
      reportError(loadError);
    } finally {
      setFarmLoading(false);
    }
  }, [reportError]);

  useEffect(() => {
    if (session) void loadFarms();
  }, [session, loadFarms]);

  useEffect(() => {
    if (!farmId || !session) {
      setParcels([]);
      setCrops([]);
      setAnalytics(null);
      return;
    }
    let active = true;
    setParcels([]);
    setCrops([]);
    setAnalytics(null);
    setSelectedId('');
    setError('');
    Promise.all([fetchParcels(farmId), fetchCrops()])
      .then(([nextParcels, nextCrops]) => {
        if (!active) return;
        setParcels(nextParcels);
        setCrops(nextCrops);
        setSelectedId((current) =>
          nextParcels.some((parcel) => parcel.id === current) ? current : '',
        );
      })
      .catch((loadError: unknown) => {
        if (active) reportError(loadError);
      });
    return () => {
      active = false;
    };
  }, [farmId, session, reportError]);

  useEffect(() => {
    if (!selectedId) {
      setCycles([]);
      setCycleYields({});
      return;
    }
    let active = true;
    setDetailLoading(true);
    fetchCropCycles(selectedId)
      .then(async (nextCycles) => {
        const yieldEntries = await Promise.all(
          nextCycles.map(async (cycle) => [cycle.id, await fetchCycleYield(cycle.id)] as const),
        );
        if (!active) return;
        setCycles(nextCycles);
        setCycleYields(Object.fromEntries(yieldEntries));
      })
      .catch((loadError: unknown) => {
        if (active) reportError(loadError);
      })
      .finally(() => {
        if (active) setDetailLoading(false);
      });
    return () => {
      active = false;
    };
  }, [selectedId, detailVersion, reportError]);

  useEffect(() => {
    if (view !== 'analytics' || !farmId) return;
    let active = true;
    setAnalytics(null);
    fetchFarmAnalytics(farmId)
      .then((result) => {
        if (active) setAnalytics(result);
      })
      .catch((loadError: unknown) => {
        if (active) reportError(loadError);
      });
    return () => {
      active = false;
    };
  }, [farmId, view, reportError]);

  const requestUserLocation = useCallback((recenter = false) => {
    if (typeof navigator === 'undefined' || !navigator.geolocation?.getCurrentPosition) {
      setGeoStatus('unavailable');
      return;
    }
    setGeoStatus('locating');
    navigator.geolocation.getCurrentPosition(
      (position) => {
        const nextLocation: GeoPosition = {
          lng: position.coords.longitude,
          lat: position.coords.latitude,
          accuracy: Number.isFinite(position.coords.accuracy) ? position.coords.accuracy : 15,
        };
        setUserLocation(nextLocation);
        setGeoStatus('ready');
        if (recenter) {
          setLocateSignal((count) => count + 1);
        }
      },
      (geoError) => {
        setGeoStatus(geoError.code === 1 ? 'denied' : 'unavailable');
      },
      { enableHighAccuracy: true, timeout: 8000, maximumAge: 15000 },
    );
  }, []);

  const buildQuickDraft = useCallback(
    (
      centerLng: number,
      centerLat: number,
      shape = quickShape,
      areaVal = quickAreaValue,
      areaUnit = quickAreaUnit,
      lenM = quickLengthM,
      widM = quickWidthM,
    ) => {
      let polygon: GeoJsonPolygon;
      if (shape === 'area') {
        const parsed = Number.parseFloat(areaVal.replace(',', '.'));
        const areaM2 =
          Number.isFinite(parsed) && parsed > 0
            ? areaUnit === 'ha'
              ? parsed * 10_000
              : parsed
            : 10_000;
        polygon = buildSquareFromArea(centerLng, centerLat, areaM2);
      } else {
        const lengthMeters = Number.parseFloat(lenM.replace(',', '.'));
        const widthMeters = Number.parseFloat(widM.replace(',', '.'));
        polygon = buildRectangleAroundCenter(
          centerLng,
          centerLat,
          Number.isFinite(widthMeters) && widthMeters > 0 ? widthMeters : 100,
          Number.isFinite(lengthMeters) && lengthMeters > 0 ? lengthMeters : 100,
        );
      }
      setDraftBoundary(polygon);
      setDraftAreaM2(polygonAreaM2(polygon));
    },
    [quickShape, quickAreaValue, quickAreaUnit, quickLengthM, quickWidthM],
  );

  const openNewParcelDrawer = useCallback(() => {
    setDrawing(true);
    setDrawMode('quick');
    quickCustomEditedRef.current = false;
    setGpsPoints([]);
    setGpsFilterMessage('');
    setSelectedId('');
    setError('');
    const [centerLng, centerLat] = userLocation
      ? [userLocation.lng, userLocation.lat]
      : mapCenter;
    buildQuickDraft(centerLng, centerLat);
    requestUserLocation(true);
  }, [userLocation, mapCenter, buildQuickDraft, requestUserLocation]);

  const handleModeChange = useCallback(
    (nextMode: ParcelDrawMode) => {
      setDrawMode(nextMode);
      setGpsFilterMessage('');
      if (nextMode === 'quick') {
        quickCustomEditedRef.current = false;
        const [centerLng, centerLat] = userLocation
          ? [userLocation.lng, userLocation.lat]
          : mapCenter;
        buildQuickDraft(centerLng, centerLat);
      } else if (nextMode === 'gps') {
        const boundary = closedBoundary(gpsPoints);
        setDraftBoundary(boundary);
        setDraftAreaM2(polygonAreaM2(boundary));
      } else {
        setDraftBoundary(null);
        setDraftAreaM2(0);
      }
    },
    [userLocation, mapCenter, buildQuickDraft, gpsPoints],
  );

  const handleAddGpsCorner = useCallback(() => {
    const candidate = gpsReading ?? userLocation;
    if (!candidate) {
      setGpsFilterMessage('Position GPS en attente… Vérifiez les autorisations du navigateur.');
      requestUserLocation(true);
      return;
    }
    if (candidate.accuracy > 15) {
      setGpsFilterMessage(
        `Point filtré : précision GPS actuelle ±${Math.round(candidate.accuracy)} m (> 15 m). Attendez un signal plus précis.`,
      );
      return;
    }
    setGpsFilterMessage('');
    const nextPoints = [...gpsPoints, [candidate.lng, candidate.lat]];
    setGpsPoints(nextPoints);
    const boundary = closedBoundary(nextPoints);
    setDraftBoundary(boundary);
    setDraftAreaM2(polygonAreaM2(boundary));
  }, [gpsReading, userLocation, gpsPoints, requestUserLocation]);

  useEffect(() => {
    if (!session || !farmId || (view !== 'map' && view !== 'parcels')) return;
    if (initialLocateRequestedRef.current) return;
    initialLocateRequestedRef.current = true;
    requestUserLocation(true);
  }, [session, farmId, view, requestUserLocation]);

  useEffect(() => {
    if (!drawing || drawMode !== 'quick' || !userLocation || quickCustomEditedRef.current) return;
    buildQuickDraft(userLocation.lng, userLocation.lat);
  }, [drawing, drawMode, userLocation, buildQuickDraft]);

  useEffect(() => {
    if (!drawing || drawMode !== 'gps') return;
    if (typeof navigator === 'undefined' || !navigator.geolocation?.watchPosition) {
      setGeoStatus('unavailable');
      return;
    }
    const watchId = navigator.geolocation.watchPosition(
      (position) => {
        const reading: GeoPosition = {
          lng: position.coords.longitude,
          lat: position.coords.latitude,
          accuracy: Number.isFinite(position.coords.accuracy) ? position.coords.accuracy : 99,
        };
        setGpsReading(reading);
        setUserLocation(reading);
        setGeoStatus('ready');
        if (reading.accuracy > 15) {
          setGpsFilterMessage(
            `Précision actuelle ±${Math.round(reading.accuracy)} m (> 15 m) : les points imprécis sont filtrés.`,
          );
        } else {
          setGpsFilterMessage('');
        }
      },
      (geoError) => {
        setGeoStatus(geoError.code === 1 ? 'denied' : 'unavailable');
      },
      { enableHighAccuracy: true, timeout: 8000, maximumAge: 0 },
    );
    return () => {
      navigator.geolocation.clearWatch(watchId);
    };
  }, [drawing, drawMode]);

  async function handleLogin(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      const tokens = await login(String(data.get('email')), String(data.get('password')));
      setSession(tokens);
    } catch (loginError) {
      reportError(loginError);
    } finally {
      setBusy(false);
    }
  }

  async function handleRegister(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const fullName = String(data.get('fullName') ?? '').trim();
    const email = String(data.get('email') ?? '').trim();
    const phone = String(data.get('phone') ?? '').trim();
    const farmName = String(data.get('farmName') ?? '').trim();
    const password = String(data.get('password') ?? '');
    const confirmPassword = String(data.get('confirmPassword') ?? '');

    if (fullName.length < 2) {
      setError('Veuillez saisir votre nom complet (au moins 2 caractères).');
      return;
    }
    if (password.length < 8) {
      setError('Le mot de passe doit contenir au moins 8 caractères.');
      return;
    }
    if (password !== confirmPassword) {
      setError('Les mots de passe ne correspondent pas.');
      return;
    }

    setBusy(true);
    setError('');
    try {
      const tokens = await register({
        fullName,
        email,
        phone: phone || undefined,
        farmName: farmName || undefined,
        password,
      });
      setSession(tokens);
      if (tokens.user.farmId) {
        setFarmId(tokens.user.farmId);
      }
      setView('map');
    } catch (registerError) {
      reportError(registerError);
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateFarm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      const created = await createFarm({
        name: String(data.get('name')),
        region: String(data.get('region')) || undefined,
        city: String(data.get('city')) || undefined,
      });
      await loadFarms();
      setFarmId(created.newId);
      setShowFarmForm(false);
    } catch (createError) {
      reportError(createError);
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateParcel(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!draftBoundary || !farmId) return;
    const data = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      await createParcel(farmId, {
        name: String(data.get('name')),
        cropType: String(data.get('cropType')) as Parcel['cropType'],
        boundary: draftBoundary,
      });
      setDrawing(false);
      setDraftBoundary(null);
      setDraftAreaM2(0);
      setGpsPoints([]);
      setDraftParcelName('');
      setError('');
      setParcels(await fetchParcels(farmId));
    } catch (createError) {
      reportError(createError);
    } finally {
      setBusy(false);
    }
  }

  async function handleSaveGeometry() {
    if (!editingId || !editBoundary) return;
    setBusy(true);
    setError('');
    try {
      await updateParcel(editingId, { boundary: editBoundary });
      setEditingId('');
      setEditBoundary(null);
      setParcels(await fetchParcels(farmId));
    } catch (updateError) {
      reportError(updateError);
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateCycle(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedParcel) return;
    const data = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      await createCropCycle(selectedParcel.id, {
        cropId: String(data.get('cropId')),
        season: String(data.get('season')),
        startDate: String(data.get('startDate')),
        variety: String(data.get('variety')) || undefined,
        yieldTargetKgPerHa: Number(data.get('target')) || undefined,
      });
      setShowCycleForm(false);
      setDetailVersion((version) => version + 1);
    } catch (cycleError) {
      reportError(cycleError);
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateHarvest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedCycle) return;
    const data = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      await createHarvest(selectedCycle.id, {
        harvestDate: String(data.get('harvestDate')),
        grossWeightKg: Number(data.get('grossWeightKg')),
        sortingLossKg: Number(data.get('sortingLossKg')) || 0,
        qualityGrade: String(data.get('qualityGrade')) || undefined,
        notes: String(data.get('notes')) || undefined,
      });
      setShowHarvestForm(false);
      setDetailVersion((version) => version + 1);
    } catch (harvestError) {
      reportError(harvestError);
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateStage(
    cycleId: string,
    input: Parameters<typeof createCulturalStage>[1],
  ) {
    setBusy(true);
    setError('');
    try {
      await createCulturalStage(cycleId, input);
      setDetailVersion((version) => version + 1);
      return true;
    } catch (stageError) {
      reportError(stageError);
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function handleUpdateStage(
    stageId: string,
    input: Parameters<typeof updateCulturalStage>[1],
  ) {
    setBusy(true);
    setError('');
    try {
      await updateCulturalStage(stageId, input);
      setDetailVersion((version) => version + 1);
      return true;
    } catch (stageError) {
      reportError(stageError);
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function handlePhotoUpload(stageId: string, file?: File) {
    if (!file) return;
    setBusy(true);
    setError('');
    try {
      const position = await new Promise<GeolocationPosition | null>((resolve) => {
        if (!navigator.geolocation) {
          resolve(null);
          return;
        }
        navigator.geolocation.getCurrentPosition(resolve, () => resolve(null), {
          timeout: 5000,
          maximumAge: 60_000,
        });
      });
      const photo = await uploadStagePhoto(stageId, file, {
        latitude: position?.coords.latitude,
        longitude: position?.coords.longitude,
      });
      setPhotoPreviews((previews) => ({
        ...previews,
        [photo.id]: URL.createObjectURL(file),
      }));
      setDetailVersion((version) => version + 1);
    } catch (photoError) {
      reportError(photoError);
    } finally {
      setBusy(false);
    }
  }

  async function handleExport(format: 'pdf' | 'csv' | 'geojson') {
    if (!farmId) return;
    setExporting(format);
    setError('');
    try {
      const blob = await downloadFarmExport(farmId, format);
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      const extension = format === 'geojson' ? 'geojson' : format;
      link.download = `${selectedFarm?.name ?? 'exploitation'}.${extension}`;
      document.body.append(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch (exportError) {
      reportError(exportError);
    } finally {
      setExporting('');
    }
  }

  function handleLogout() {
    Object.values(photoPreviews).forEach((preview) => URL.revokeObjectURL(preview));
    setPhotoPreviews({});
    logout();
    setSession(null);
    setFarms([]);
    setFarmId('');
    setParcels([]);
    setError('');
  }

  const ranking = useMemo(
    () => [...(analytics?.byParcel ?? [])].sort((a, b) => b.netYieldKgPerHa - a.netYieldKgPerHa),
    [analytics],
  );
  const maxYield = Math.max(...ranking.map((parcel) => parcel.netYieldKgPerHa), 1);

  if (!session) {
    return (
      <main className="auth-page">
        <div className="auth-visual">
          <div className="auth-brand"><span className="brand-mark">a</span> agri<span>parcelle</span></div>
          <div className="auth-message">
            <span className="eyebrow">LE TERRAIN, EN CLAIR</span>
            <h1>Votre exploitation,<br /><em>à portée de main.</em></h1>
            <p>Cartographiez vos parcelles. Suivez chaque culture. Prenez de meilleures décisions, saison après saison.</p>
            <div className="auth-note"><span className="pulse-dot" /> Une agriculture mieux suivie, naturellement.</div>
          </div>
          <div className="auth-visual-footer">AgriParcelle · La terre a tant à raconter.</div>
        </div>
        <section className="auth-form-wrap">
          <div className="auth-card">
            <div className="auth-tabs" role="tablist" aria-label="Authentification">
              <button
                type="button"
                role="tab"
                aria-selected={authMode === 'login'}
                className={`auth-tab${authMode === 'login' ? ' auth-tab--active' : ''}`}
                onClick={() => {
                  setAuthMode('login');
                  setError('');
                }}
              >
                Se connecter
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={authMode === 'register'}
                className={`auth-tab${authMode === 'register' ? ' auth-tab--active' : ''}`}
                onClick={() => {
                  setAuthMode('register');
                  setError('');
                }}
              >
                Créer un compte
              </button>
            </div>
            {authMode === 'login' ? (
              <form onSubmit={handleLogin}>
                <p className="eyebrow">BON RETOUR</p>
                <h2>Connectez-vous</h2>
                <p className="muted">Accédez à votre espace agricole.</p>
                <label className="field-label" htmlFor="login-email">Adresse e-mail</label>
                <input id="login-email" name="email" type="email" autoComplete="email" placeholder="vous@exploitation.cm" required />
                <label className="field-label" htmlFor="login-password">Mot de passe</label>
                <input id="login-password" name="password" type="password" autoComplete="current-password" minLength={8} required />
                {error && <p className="form-error" role="alert">{error}</p>}
                <button className="button button--primary button--wide" disabled={busy}>
                  {busy ? 'Connexion…' : 'Se connecter'} <span aria-hidden="true">→</span>
                </button>
              </form>
            ) : (
              <form className="auth-register-form" onSubmit={handleRegister}>
                <p className="eyebrow">NOUVEL EXPLOITANT</p>
                <h2>Créer un compte</h2>
                <p className="muted">Démarrez votre carnet parcellaire en quelques secondes.</p>
                <label className="field-label" htmlFor="register-fullname">Nom complet</label>
                <input id="register-fullname" name="fullName" type="text" autoComplete="name" placeholder="Ex. Jean-Paul Mbarga" minLength={2} maxLength={120} required />
                <div className="form-grid">
                  <div>
                    <label className="field-label" htmlFor="register-email">Adresse e-mail</label>
                    <input id="register-email" name="email" type="email" autoComplete="email" placeholder="vous@exploitation.cm" required />
                  </div>
                  <div>
                    <label className="field-label" htmlFor="register-phone">Téléphone <span>(facultatif)</span></label>
                    <input id="register-phone" name="phone" type="tel" autoComplete="tel" placeholder="+237 6XX XXX XXX" maxLength={32} />
                  </div>
                </div>
                <label className="field-label" htmlFor="register-farm">Nom de l’exploitation <span>(facultatif)</span></label>
                <input id="register-farm" name="farmName" type="text" placeholder="Mon exploitation" maxLength={120} />
                <div className="form-grid">
                  <div>
                    <label className="field-label" htmlFor="register-password">Mot de passe</label>
                    <input id="register-password" name="password" type="password" autoComplete="new-password" placeholder="Min. 8 caractères" minLength={8} maxLength={128} required />
                  </div>
                  <div>
                    <label className="field-label" htmlFor="register-confirm">Confirmation</label>
                    <input id="register-confirm" name="confirmPassword" type="password" autoComplete="new-password" placeholder="Retapez le mot de passe" minLength={8} maxLength={128} required />
                  </div>
                </div>
                {error && <p className="form-error" role="alert">{error}</p>}
                <button className="button button--primary button--wide" disabled={busy}>
                  {busy ? 'Création…' : 'Créer mon compte'} <span aria-hidden="true">→</span>
                </button>
              </form>
            )}
            <p className="auth-footnote"><span className={`service-dot service-dot--${health}`} /> API {health === 'up' ? 'opérationnelle' : health === 'down' ? 'indisponible' : 'en cours de connexion'}</p>
          </div>
        </section>
      </main>
    );
  }

  if (!farmId && !farmLoading) {
    return (
      <main className="setup-page">
        <div className="setup-card">
          <div className="brand-mark brand-mark--large">a</div>
          <p className="eyebrow">VOTRE ESPACE AGRICOLE</p>
          <h1>{farms.length ? 'Choisissez une exploitation' : 'Commençons par votre exploitation'}</h1>
          <p className="muted">{farms.length ? 'Sélectionnez l’exploitation à gérer.' : 'Créez votre première exploitation pour cartographier vos parcelles.'}</p>
          {farms.map((farm) => (
            <button className="farm-choice" key={farm.id} onClick={() => setFarmId(farm.id)}>
              <span className="farm-icon">⌂</span><span><strong>{farm.name}</strong><small>{farm.city || farm.region || 'Exploitation agricole'}</small></span><b>→</b>
            </button>
          ))}
          {showFarmForm ? (
            <form className="stack-form" onSubmit={handleCreateFarm}>
              <label className="field-label" htmlFor="farm-name">Nom de l’exploitation</label>
              <input id="farm-name" name="name" placeholder="Ex. Les Jardins du Centre" required maxLength={120} />
              <div className="form-grid">
                <div><label className="field-label" htmlFor="farm-region">Région</label><input id="farm-region" name="region" placeholder="Centre" /></div>
                <div><label className="field-label" htmlFor="farm-city">Ville</label><input id="farm-city" name="city" placeholder="Yaoundé" /></div>
              </div>
              {error && <p className="form-error" role="alert">{error}</p>}
              <button className="button button--primary button--wide" disabled={busy}>{busy ? 'Création…' : 'Créer mon exploitation'}</button>
            </form>
          ) : (
            <button className="button button--primary button--wide" onClick={() => setShowFarmForm(true)}>+ Créer une exploitation</button>
          )}
          {error && !showFarmForm && <p className="form-error" role="alert">{error}</p>}
          <button className="text-button" onClick={handleLogout}>Se déconnecter</button>
        </div>
      </main>
    );
  }

  return (
    <div className="portal-shell">
      <aside className="sidebar">
        <a className="sidebar-brand" href="#" onClick={(event) => { event.preventDefault(); setView('map'); }}>
          <span className="brand-mark">a</span><span>agri<strong>parcelle</strong></span>
        </a>
        <div className="sidebar-section-label">ESPACE DE TRAVAIL</div>
        <nav className="main-nav" aria-label="Navigation principale">
          <button className={view === 'map' ? 'nav-item nav-item--active' : 'nav-item'} onClick={() => setView('map')}><span>⌖</span> Carte</button>
          <button className={view === 'parcels' ? 'nav-item nav-item--active' : 'nav-item'} onClick={() => setView('parcels')}><span>▦</span> Parcelles <small>{parcels.length}</small></button>
          <button className={view === 'analytics' ? 'nav-item nav-item--active' : 'nav-item'} onClick={() => setView('analytics')}><span>▥</span> Analyses</button>
        </nav>
        <div className="sidebar-bottom">
          <div className="sidebar-status"><span className={`service-dot service-dot--${health}`} /> API {health === 'up' ? 'connectée' : health === 'down' ? 'hors ligne' : 'connexion…'}</div>
          <button className="profile-button" onClick={handleLogout}>
            <span className="avatar">{(session.user.fullName?.[0] ?? session.user.firstName?.[0] ?? session.user.email[0]).toUpperCase()}</span>
            <span className="profile-copy"><strong>{session.user.fullName || [session.user.firstName, session.user.lastName].filter(Boolean).join(' ') || session.user.email}</strong><small>Mon compte</small></span>
            <span className="profile-menu">↗</span>
          </button>
        </div>
      </aside>

      <div className="portal-main">
        <header className="topbar">
          <div className="breadcrumb"><span>Exploitation</span><b>/</b><strong>{selectedFarm?.name ?? 'Chargement…'}</strong></div>
          <div className="topbar-actions">
            <span className="date-chip">{new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium' }).format(new Date())}</span>
            <label className="farm-select-wrap">
              <span className="sr-only">Exploitation active</span>
              <select value={farmId} onChange={(event) => { setFarmId(event.target.value); setSelectedId(''); }}>
                {farms.map((farm) => <option value={farm.id} key={farm.id}>{farm.name}</option>)}
              </select>
            </label>
            <button className="icon-button" aria-label="Ajouter une exploitation" title="Ajouter une exploitation" onClick={() => setShowFarmForm(true)}>＋</button>
          </div>
        </header>

        <main className="workspace">
          {error && <div className="notice notice--error" role="alert"><span>!</span>{error}<button onClick={() => setError('')} aria-label="Fermer">×</button></div>}
          {view === 'analytics' ? (
            <section className="analytics-view">
              <div className="page-heading">
                <div><p className="eyebrow">VOTRE SAISON EN CHIFFRES</p><h1>Analyses de rendement</h1><p className="muted">Les performances de vos parcelles, réunies au même endroit.</p></div>
                <div className="export-actions">
                  {(['pdf', 'csv', 'geojson'] as const).map((format) => (
                    <button className="button button--light" key={format} onClick={() => void handleExport(format)} disabled={Boolean(exporting)}>
                      {exporting === format ? 'Préparation…' : `↓ ${format === 'geojson' ? 'GeoJSON' : format.toUpperCase()}`}
                    </button>
                  ))}
                </div>
              </div>
              <div className="metric-grid">
                <MetricCard label="Rendement net moyen" value={analytics ? `${formatNumber(analytics.averageNetYieldTonsPerHa, 2)} t/ha` : '—'} detail="récoltes enregistrées" icon="↗" />
                <MetricCard label="Production totale" value={analytics ? `${formatNumber(analytics.totalNetWeightKg / 1000, 1)} t` : '—'} detail="poids net commercialisable" icon="◉" />
                <MetricCard label="Surface ensemencée" value={analytics ? `${formatNumber(analytics.totalSownAreaHa, 1)} ha` : '—'} detail="sur tous les cycles" icon="⌖" />
                <MetricCard label="Parcelles suivies" value={String(analytics?.byParcel.length ?? '—')} detail="avec historique de culture" icon="▦" />
              </div>
              <section className="panel analytics-panel">
                <div className="panel-heading"><div><p className="eyebrow">COMPARATIF</p><h2>Classement des parcelles</h2></div><span className="unit-label">Rendement net · kg/ha</span></div>
                {analytics && ranking.length ? (
                  <div className="ranking-list">
                    {ranking.map((parcel, index) => {
                      const goal = analytics.cycles.filter((cycle) => cycle.parcelId === parcel.parcelId).reduce((sum, cycle) => sum + (cycle.targetYieldKgPerHa ?? 0), 0);
                      const value = parcel.netYieldKgPerHa;
                      return <button className="ranking-row" key={parcel.parcelId} onClick={() => { setSelectedId(parcel.parcelId); setView('map'); }}>
                        <span className={`rank-number ${index === 0 ? 'rank-number--top' : ''}`}>{String(index + 1).padStart(2, '0')}</span>
                        <span className="rank-name"><strong>{parcel.parcelName}</strong><small>{parcel.cycleCount} cycle{parcel.cycleCount > 1 ? 's' : ''} · {formatNumber(parcel.totalSownAreaHa, 1)} ha</small></span>
                        <span className="bar-track"><span className="bar-actual" style={{ width: `${Math.min((value / maxYield) * 100, 100)}%` }} />{goal > 0 && <span className="bar-target" style={{ left: `${Math.min((goal / parcel.cycleCount / maxYield) * 100, 100)}%` }} />}</span>
                        <span className="rank-yield">{formatNumber(value)} <small>kg/ha</small></span>
                        <span className="rank-delta">{goal > 0 ? `${value >= goal / parcel.cycleCount ? '+' : ''}${formatNumber(((value - goal / parcel.cycleCount) / (goal / parcel.cycleCount)) * 100)}%` : '—'}</span>
                      </button>;
                    })}
                    <div className="chart-legend"><span><i className="legend-dot legend-dot--actual" /> Réel</span><span><i className="legend-dot legend-dot--target" /> Objectif moyen</span></div>
                  </div>
                ) : <EmptyState title="Pas encore de données de rendement" text="Enregistrez une récolte pour commencer à comparer vos parcelles." />}
              </section>
            </section>
          ) : (
            <section className="map-view">
              <div className="map-toolbar">
                <div className="page-heading page-heading--compact">
                  <div><p className="eyebrow">VOTRE TERRE, VUE D’ENSEMBLE</p><h1>{view === 'parcels' ? 'Toutes vos parcelles' : 'Bonjour, voici vos terres.'}</h1></div>
                </div>
                <div className="toolbar-actions">
                  <button className={satellite ? 'button button--light' : 'button button--light button--selected'} onClick={() => setSatellite(false)}>Plan</button>
                  <button className={satellite ? 'button button--light button--selected' : 'button button--light'} onClick={() => setSatellite(true)}>Satellite</button>
                  {!drawing && !editingId && <button className="button button--primary" onClick={openNewParcelDrawer}>＋ Nouvelle parcelle</button>}
                  {editingId && <><button className="button button--light" onClick={() => { setEditingId(''); setEditBoundary(null); }}>Annuler</button><button className="button button--primary" onClick={() => void handleSaveGeometry()} disabled={busy}>Enregistrer le tracé</button></>}
                </div>
              </div>

              <div className="overview-strip">
                <div><span className="overview-icon">▦</span><span><small>Parcelles</small><strong>{parcels.length} <em>au total</em></strong></span></div>
                <div><span className="overview-icon overview-icon--green">⌖</span><span><small>Surface totale</small><strong>{formatNumber(totalArea, 1)} <em>ha</em></strong></span></div>
                <div><span className="overview-icon overview-icon--blue">↗</span><span><small>En activité</small><strong>{activeParcels} <em>parcelles</em></strong></span></div>
                <span className="overview-location">{selectedFarm?.city || selectedFarm?.region || 'Cameroun'} <span>⌖</span></span>
              </div>

              <div className={`map-layout${selectedParcel ? ' map-layout--detail' : ''}`}>
                <section className="map-card">
                  <div className="map-card__topline"><span><i className="live-dot" /> CARTE DES PARCELLES</span><span>{parcels.length} affichée{parcels.length === 1 ? '' : 's'}</span></div>
                  <div className="map-stage">
                    <Suspense fallback={<div className="map-loading">Préparation de la carte…</div>}>
                      <ParcelMap
                        parcels={parcels}
                        selectedId={selectedId}
                        drawing={drawing}
                        drawMode={drawMode}
                        draftBoundary={draftBoundary}
                        draftPoints={drawMode === 'gps' ? gpsPoints : []}
                        userLocation={userLocation}
                        locateSignal={locateSignal}
                        editingId={editingId}
                        satellite={satellite}
                        onSelect={(id) => { setSelectedId(id); setEditingId(''); setError(''); }}
                        onDrawChange={(boundary, area) => {
                          if (drawMode === 'quick') quickCustomEditedRef.current = true;
                          setDraftBoundary(boundary);
                          setDraftAreaM2(area);
                        }}
                        onEditBoundary={setEditBoundary}
                        onLocateClick={() => requestUserLocation(true)}
                        onMapCenterChange={setMapCenter}
                      />
                    </Suspense>
                    <div className="map-legend"><span><i className="legend-swatch" /> Parcelle active</span><span><i className="legend-swatch legend-swatch--selected" /> Sélectionnée</span></div>
                    {drawing && <div className="draw-panel">
                      <div className="draw-panel__head">
                        <strong>Nouvelle parcelle</strong>
                        <span>
                          {drawMode === 'quick'
                            ? userLocation
                              ? `Centrée sur votre position (±${Math.round(userLocation.accuracy)} m) · glissez les points pour ajuster.`
                              : geoStatus === 'locating'
                                ? 'Recherche de votre position GPS…'
                                : 'GPS indisponible : centrée sur la carte · glissez les points pour ajuster.'
                            : drawMode === 'gps'
                              ? 'Enregistrez chaque coin en marchant (filtre GPS ≤ 15 m).'
                              : 'Cliquez sur la carte pour placer les sommets.'}
                        </span>
                      </div>
                      <div className="draw-mode-tabs" role="tablist" aria-label="Mode de création de parcelle">
                        <button type="button" role="tab" aria-selected={drawMode === 'quick'} className={`draw-mode-tab${drawMode === 'quick' ? ' draw-mode-tab--active' : ''}`} onClick={() => handleModeChange('quick')}>Depuis ma position</button>
                        <button type="button" role="tab" aria-selected={drawMode === 'gps'} className={`draw-mode-tab${drawMode === 'gps' ? ' draw-mode-tab--active' : ''}`} onClick={() => handleModeChange('gps')}>Relevé GPS</button>
                        <button type="button" role="tab" aria-selected={drawMode === 'manual'} className={`draw-mode-tab${drawMode === 'manual' ? ' draw-mode-tab--active' : ''}`} onClick={() => handleModeChange('manual')}>Tracer sur carte</button>
                      </div>
                      {drawMode === 'quick' && <div className="draw-quick-controls">
                        <div className="draw-quick-switch">
                          <button type="button" className={quickShape === 'area' ? 'active' : ''} onClick={() => {
                            setQuickShape('area');
                            quickCustomEditedRef.current = false;
                            const [lng, lat] = userLocation ? [userLocation.lng, userLocation.lat] : mapCenter;
                            buildQuickDraft(lng, lat, 'area');
                          }}>Par surface</button>
                          <button type="button" className={quickShape === 'dimensions' ? 'active' : ''} onClick={() => {
                            setQuickShape('dimensions');
                            quickCustomEditedRef.current = false;
                            const [lng, lat] = userLocation ? [userLocation.lng, userLocation.lat] : mapCenter;
                            buildQuickDraft(lng, lat, 'dimensions');
                          }}>Longueur × Largeur</button>
                        </div>
                        {quickShape === 'area' ? (
                          <div className="draw-quick-inputs">
                            <input
                              aria-label="Surface souhaitée"
                              type="number"
                              min="0.01"
                              step="0.1"
                              value={quickAreaValue}
                              onChange={(event) => {
                                const val = event.target.value;
                                setQuickAreaValue(val);
                                quickCustomEditedRef.current = false;
                                const [lng, lat] = userLocation ? [userLocation.lng, userLocation.lat] : mapCenter;
                                buildQuickDraft(lng, lat, 'area', val, quickAreaUnit);
                              }}
                            />
                            <select
                              aria-label="Unité de surface"
                              value={quickAreaUnit}
                              onChange={(event) => {
                                const unit = event.target.value as 'ha' | 'm2';
                                setQuickAreaUnit(unit);
                                quickCustomEditedRef.current = false;
                                const [lng, lat] = userLocation ? [userLocation.lng, userLocation.lat] : mapCenter;
                                buildQuickDraft(lng, lat, 'area', quickAreaValue, unit);
                              }}
                            >
                              <option value="ha">ha</option>
                              <option value="m2">m²</option>
                            </select>
                          </div>
                        ) : (
                          <div className="draw-quick-inputs draw-quick-inputs--dims">
                            <input
                              aria-label="Longueur en mètres"
                              type="number"
                              min="5"
                              step="5"
                              placeholder="Long. (m)"
                              value={quickLengthM}
                              onChange={(event) => {
                                const val = event.target.value;
                                setQuickLengthM(val);
                                quickCustomEditedRef.current = false;
                                const [lng, lat] = userLocation ? [userLocation.lng, userLocation.lat] : mapCenter;
                                buildQuickDraft(lng, lat, 'dimensions', quickAreaValue, quickAreaUnit, val, quickWidthM);
                              }}
                            />
                            <span className="dims-sep">×</span>
                            <input
                              aria-label="Largeur en mètres"
                              type="number"
                              min="5"
                              step="5"
                              placeholder="Larg. (m)"
                              value={quickWidthM}
                              onChange={(event) => {
                                const val = event.target.value;
                                setQuickWidthM(val);
                                quickCustomEditedRef.current = false;
                                const [lng, lat] = userLocation ? [userLocation.lng, userLocation.lat] : mapCenter;
                                buildQuickDraft(lng, lat, 'dimensions', quickAreaValue, quickAreaUnit, quickLengthM, val);
                              }}
                            />
                          </div>
                        )}
                      </div>}
                      {drawMode === 'gps' && <div className="draw-gps-controls">
                        <div className="draw-gps-status">
                          <span className={`gps-badge${(gpsReading ?? userLocation)?.accuracy && (gpsReading ?? userLocation)!.accuracy > 15 ? ' gps-badge--warn' : ''}`}>
                            {(gpsReading ?? userLocation)
                              ? `GPS ±${Math.round((gpsReading ?? userLocation)!.accuracy)} m`
                              : 'Signal GPS en attente…'}
                          </span>
                          <span className="gps-points-count">{gpsPoints.length} coin{gpsPoints.length > 1 ? 's' : ''}</span>
                        </div>
                        <div className="draw-gps-actions">
                          <button type="button" className="button button--light" onClick={handleAddGpsCorner}>＋ Ajouter ma position actuelle</button>
                          {gpsPoints.length > 0 && <button type="button" className="button button--quiet" onClick={() => {
                            const next = gpsPoints.slice(0, -1);
                            setGpsPoints(next);
                            const boundary = closedBoundary(next);
                            setDraftBoundary(boundary);
                            setDraftAreaM2(polygonAreaM2(boundary));
                          }}>Retirer</button>}
                          {gpsPoints.length > 0 && <button type="button" className="button button--quiet" onClick={() => {
                            setGpsPoints([]);
                            setDraftBoundary(null);
                            setDraftAreaM2(0);
                          }}>Effacer</button>}
                        </div>
                        {gpsFilterMessage && <p className="gps-filter-note">{gpsFilterMessage}</p>}
                      </div>}
                      {drawMode === 'manual' && draftBoundary && <div className="draw-manual-actions">
                        <button type="button" className="button button--quiet" onClick={() => { setDraftBoundary(null); setDraftAreaM2(0); }}>Effacer le tracé</button>
                      </div>}
                      <div className="draw-area">{draftBoundary ? formatArea(draftAreaM2 / 10_000) : drawMode === 'gps' ? `Ajoutez au moins 3 coins (${gpsPoints.length}/3)` : 'Ajoutez au moins 3 points'}</div>
                      <form className="draw-form" onSubmit={handleCreateParcel}>
                        <input aria-label="Nom de la parcelle" name="name" placeholder="Nom de la parcelle" value={draftParcelName} onChange={(event) => setDraftParcelName(event.target.value)} required maxLength={120} />
                        <select aria-label="Culture de la parcelle" name="cropType" value={draftCropType} onChange={(event) => setDraftCropType(event.target.value as Parcel['cropType'])}>
                          {CROP_TYPES.map((crop) => <option value={crop} key={crop}>{CROP_LABELS[crop]}</option>)}
                        </select>
                        <button className="button button--primary" disabled={!draftBoundary || busy}>{busy ? 'Enregistrement…' : 'Enregistrer'}</button>
                        <button className="button button--quiet" type="button" onClick={() => { setDrawing(false); setDraftBoundary(null); setDraftAreaM2(0); setGpsPoints([]); setGpsFilterMessage(''); }}>Annuler</button>
                      </form>
                    </div>}
                    {!drawing && !parcels.length && <div className="map-empty">
                      <span className="map-empty-icon">⌖</span><strong>Votre carte est prête à pousser</strong><span>Positionnez ou tracez votre première parcelle.</span>
                      <button className="button button--primary" onClick={openNewParcelDrawer}>＋ Ajouter une parcelle</button>
                    </div>}
                    {editingId && editBoundary && <div className="edit-tip">Faites glisser les points blancs pour ajuster les limites · {formatArea(areaOf(editBoundary) / 10_000)}</div>}
                  </div>
                </section>
                <aside className="right-rail">
                  {selectedParcel ? (
                    <ParcelDetails
                      parcel={selectedParcel}
                      cycles={cycles}
                      yields={cycleYields}
                      crops={crops}
                      photoPreviews={photoPreviews}
                      loading={detailLoading}
                      busy={busy}
                      onEdit={() => { setEditingId(selectedParcel.id); setEditBoundary(selectedParcel.boundary); setDraftBoundary(null); }}
                      onAddCycle={() => setShowCycleForm(true)}
                      onAddHarvest={() => setShowHarvestForm(true)}
                      onCreateStage={handleCreateStage}
                      onUpdateStage={handleUpdateStage}
                      onUploadPhoto={handlePhotoUpload}
                    />
                  ) : <ParcelList parcels={parcels} selectedId={selectedId} onSelect={setSelectedId} onNew={openNewParcelDrawer} />}
                  {showCycleForm && selectedParcel && <Modal title="Démarrer une nouvelle culture" onClose={() => setShowCycleForm(false)}>
                    <form className="stack-form" onSubmit={handleCreateCycle}>
                      <label className="field-label" htmlFor="cycle-crop">Culture</label><select id="cycle-crop" name="cropId" required defaultValue=""><option value="" disabled>Choisir une culture</option>{crops.map((crop) => <option key={crop.id} value={crop.id}>{crop.name}{crop.variety ? ` · ${crop.variety}` : ''}</option>)}</select>
                      <label className="field-label" htmlFor="cycle-season">Saison</label><input id="cycle-season" name="season" placeholder="2026A" required maxLength={32} />
                      <label className="field-label" htmlFor="cycle-start">Date de semis</label><input id="cycle-start" type="date" name="startDate" required defaultValue={new Date().toISOString().slice(0, 10)} />
                      <label className="field-label" htmlFor="cycle-variety">Variété <span>(facultatif)</span></label><input id="cycle-variety" name="variety" placeholder="Ex. CMS 8704" />
                      <label className="field-label" htmlFor="cycle-target">Objectif de rendement (kg/ha)</label><input id="cycle-target" name="target" type="number" min="0" placeholder="2500" />
                      <button className="button button--primary button--wide" disabled={busy}>{busy ? 'Enregistrement…' : 'Créer le cycle cultural'}</button>
                    </form>
                  </Modal>}
                  {showHarvestForm && selectedCycle && <Modal title="Enregistrer une récolte" onClose={() => setShowHarvestForm(false)}>
                    <form className="stack-form" onSubmit={handleCreateHarvest}>
                      <label className="field-label" htmlFor="harvest-date">Date de récolte</label><input id="harvest-date" type="date" name="harvestDate" required defaultValue={new Date().toISOString().slice(0, 10)} />
                      <label className="field-label" htmlFor="harvest-weight">Poids brut (kg)</label><input id="harvest-weight" name="grossWeightKg" type="number" min="0.01" step="0.01" required />
                      <label className="field-label" htmlFor="harvest-loss">Pertes au tri (kg)</label><input id="harvest-loss" name="sortingLossKg" type="number" min="0" step="0.01" defaultValue="0" />
                      <label className="field-label" htmlFor="harvest-quality">Qualité</label><input id="harvest-quality" name="qualityGrade" placeholder="Ex. A" maxLength={16} />
                      <label className="field-label" htmlFor="harvest-notes">Notes</label><textarea id="harvest-notes" name="notes" rows={3} maxLength={500} placeholder="Observations de récolte…" />
                      <button className="button button--primary button--wide" disabled={busy}>{busy ? 'Enregistrement…' : 'Enregistrer la récolte'}</button>
                    </form>
                  </Modal>}
                </aside>
              </div>
              {view === 'map' && <div className="below-map"><span>Un suivi plus clair, une saison à la fois.</span><button className="text-button" onClick={() => setView('analytics')}>Voir les analyses <span>→</span></button></div>}
            </section>
          )}
          {showFarmForm && <Modal title="Ajouter une exploitation" onClose={() => setShowFarmForm(false)}>
            <form className="stack-form" onSubmit={handleCreateFarm}>
              <label className="field-label" htmlFor="portal-farm-name">Nom de l’exploitation</label><input id="portal-farm-name" name="name" placeholder="Ex. Les Jardins du Centre" required maxLength={120} />
              <label className="field-label" htmlFor="portal-farm-region">Région</label><input id="portal-farm-region" name="region" placeholder="Centre" />
              <label className="field-label" htmlFor="portal-farm-city">Ville</label><input id="portal-farm-city" name="city" placeholder="Yaoundé" />
              <button className="button button--primary button--wide" disabled={busy}>{busy ? 'Création…' : 'Créer l’exploitation'}</button>
            </form>
          </Modal>}
        </main>
      </div>
    </div>
  );
}

function MetricCard({ label, value, detail, icon }: { label: string; value: string; detail: string; icon: string }) {
  return <article className="metric-card"><span className="metric-icon">{icon}</span><p>{label}</p><strong>{value}</strong><small>{detail}</small></article>;
}

function EmptyState({ title, text }: { title: string; text: string }) {
  return <div className="empty-state"><span>⌁</span><strong>{title}</strong><p>{text}</p></div>;
}

function ParcelList({ parcels, selectedId, onSelect, onNew }: { parcels: Parcel[]; selectedId: string; onSelect: (id: string) => void; onNew: () => void }) {
  return <section className="rail-card parcel-list-card">
    <div className="rail-heading"><div><p className="eyebrow">VOTRE EXPLOITATION</p><h2>Parcelles</h2></div><button className="icon-button icon-button--small" aria-label="Nouvelle parcelle" onClick={onNew}>＋</button></div>
    <p className="rail-subtitle">{parcels.length} parcelle{parcels.length === 1 ? '' : 's'} enregistrée{parcels.length === 1 ? '' : 's'}</p>
    {parcels.length ? <div className="parcel-list">
      {parcels.map((parcel, index) => <button className={`parcel-row${selectedId === parcel.id ? ' parcel-row--active' : ''}`} key={parcel.id} onClick={() => onSelect(parcel.id)}>
        <span className={`crop-avatar crop-avatar--${index % 4}`}>{CROP_LABELS[parcel.cropType].slice(0, 1)}</span>
        <span className="parcel-row-copy"><strong>{parcel.name}</strong><small>{CROP_LABELS[parcel.cropType]} · {formatArea(parcel.areaHectares)}</small></span>
        <span className={`parcel-status-dot parcel-status-dot--${parcel.status.toLowerCase()}`} title={STATUS_LABELS[parcel.status]} />
      </button>)}
    </div> : <EmptyState title="Aucune parcelle" text="Commencez par dessiner les limites de vos terres sur la carte." />}
    <div className="rail-footnote"><span>✦</span> Une carte à jour, c’est déjà un pas de plus.</div>
  </section>;
}

function ParcelDetails({
  parcel,
  cycles,
  yields,
  crops,
  photoPreviews,
  loading,
  busy,
  onEdit,
  onAddCycle,
  onAddHarvest,
  onCreateStage,
  onUpdateStage,
  onUploadPhoto,
}: {
  parcel: Parcel;
  cycles: CropCycle[];
  yields: Record<string, Awaited<ReturnType<typeof fetchCycleYield>>>;
  crops: Crop[];
  photoPreviews: Record<string, string>;
  loading: boolean;
  busy: boolean;
  onEdit: () => void;
  onAddCycle: () => void;
  onAddHarvest: () => void;
  onCreateStage: (cycleId: string, input: Parameters<typeof createCulturalStage>[1]) => Promise<boolean>;
  onUpdateStage: (stageId: string, input: Parameters<typeof updateCulturalStage>[1]) => Promise<boolean>;
  onUploadPhoto: (stageId: string, file?: File) => void;
}) {
  const defaultCycle = cycles.find((cycle) => cycle.status === 'IN_PROGRESS') ?? cycles[0];
  const [selectedCycleId, setSelectedCycleId] = useState('');
  const [expandedStageId, setExpandedStageId] = useState('');
  const [showAddStageForm, setShowAddStageForm] = useState(false);

  // États d'édition de l'accordéon d'étape active
  const [editStatus, setEditStatus] = useState<CulturalStage['status']>('PENDING');
  const [editPerformedDate, setEditPerformedDate] = useState('');
  const [editCost, setEditCost] = useState('');
  const [editDescription, setEditDescription] = useState('');
  const [editInputs, setEditInputs] = useState<
    Array<{ type: StageInputType; productName: string; quantity: string; unit: string; cost: string }>
  >([]);

  // États du formulaire libre "+ Ajouter une étape"
  const [newStageName, setNewStageName] = useState('');
  const [newStageStatus, setNewStageStatus] = useState<CulturalStage['status']>('COMPLETED');
  const [newStageDate, setNewStageDate] = useState(new Date().toISOString().slice(0, 10));
  const [newStageCost, setNewStageCost] = useState('');
  const [newStageNote, setNewStageNote] = useState('');
  const [newStageInputType, setNewStageInputType] = useState<StageInputType>('FERTILIZER');
  const [newStageInputName, setNewStageInputName] = useState('');
  const [newStageInputQty, setNewStageInputQty] = useState('');
  const [newStageInputUnit, setNewStageInputUnit] = useState('kg');

  useEffect(() => {
    setSelectedCycleId('');
    setExpandedStageId('');
    setShowAddStageForm(false);
  }, [parcel.id]);

  const currentCycle =
    cycles.find((cycle) => cycle.id === selectedCycleId) ?? defaultCycle;
  const currentCrop = crops.find((crop) => crop.id === currentCycle?.cropId);
  const activeCropName = currentCycle?.cropName ?? currentCrop?.name ?? 'Culture';
  const activeSeasonLabel = currentCycle?.season ? ` — ${currentCycle.season}` : '';

  const orderedStages = useMemo(
    () =>
      (currentCycle?.stages ?? [])
        .slice()
        .sort((a, b) => a.stageOrder - b.stageOrder),
    [currentCycle],
  );
  const completedStagesCount = orderedStages.filter((stage) => stage.status === 'COMPLETED').length;
  const totalStagesCount = orderedStages.length;
  const progressPercent = totalStagesCount
    ? Math.round((completedStagesCount / totalStagesCount) * 100)
    : 0;

  function openStageEditor(stage: CulturalStage) {
    if (expandedStageId === stage.id) {
      setExpandedStageId('');
      return;
    }
    setExpandedStageId(stage.id);
    setEditStatus(stage.status);
    setEditPerformedDate(stage.performedDate ?? '');
    setEditCost(stage.cost !== undefined && stage.cost !== null ? String(stage.cost) : '');
    setEditDescription(stage.description ?? '');
    setEditInputs(
      (stage.inputs ?? []).map((item) => ({
        type: item.type,
        productName: item.productName,
        quantity: String(item.quantity),
        unit: item.unit,
        cost: item.cost !== undefined && item.cost !== null ? String(item.cost) : '',
      })),
    );
  }

  async function toggleStageCompleted(stage: CulturalStage) {
    const nextStatus: CulturalStage['status'] =
      stage.status === 'COMPLETED' ? 'PENDING' : 'COMPLETED';
    await onUpdateStage(stage.id, {
      status: nextStatus,
      performedDate:
        nextStatus === 'COMPLETED'
          ? stage.performedDate ?? new Date().toISOString().slice(0, 10)
          : stage.performedDate,
    });
  }

  async function advanceStageStatus(stage: CulturalStage) {
    const nextStatus: CulturalStage['status'] =
      stage.status === 'PENDING'
        ? 'IN_PROGRESS'
        : stage.status === 'IN_PROGRESS'
          ? 'COMPLETED'
          : 'PENDING';
    await onUpdateStage(stage.id, {
      status: nextStatus,
      performedDate:
        nextStatus === 'COMPLETED'
          ? stage.performedDate ?? new Date().toISOString().slice(0, 10)
          : stage.performedDate,
    });
  }

  async function handleSaveStageForm(event: FormEvent<HTMLFormElement>, stageId: string) {
    event.preventDefault();
    const cleanedInputs: StageInputRequest[] = editInputs
      .filter((item) => item.productName.trim() && item.unit.trim())
      .map((item) => ({
        type: item.type,
        productName: item.productName.trim(),
        quantity: Number.parseFloat(item.quantity) || 0,
        unit: item.unit.trim(),
        cost: item.cost ? Number.parseFloat(item.cost) : undefined,
      }));
    const ok = await onUpdateStage(stageId, {
      status: editStatus,
      performedDate: editPerformedDate || undefined,
      cost: editCost ? Number.parseFloat(editCost) : undefined,
      description: editDescription.trim() || undefined,
      inputs: cleanedInputs,
    });
    if (ok) {
      setExpandedStageId('');
    }
  }

  async function handleCreateCustomStage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!currentCycle || !newStageName.trim()) return;
    const inputs: StageInputRequest[] =
      newStageInputName.trim() && newStageInputUnit.trim()
        ? [
            {
              type: newStageInputType,
              productName: newStageInputName.trim(),
              quantity: Number.parseFloat(newStageInputQty) || 0,
              unit: newStageInputUnit.trim(),
            },
          ]
        : [];
    const ok = await onCreateStage(currentCycle.id, {
      name: newStageName.trim(),
      status: newStageStatus,
      performedDate: newStageDate || undefined,
      cost: newStageCost ? Number.parseFloat(newStageCost) : undefined,
      description: newStageNote.trim() || undefined,
      inputs: inputs.length ? inputs : undefined,
    });
    if (ok) {
      setNewStageName('');
      setNewStageCost('');
      setNewStageNote('');
      setNewStageInputName('');
      setNewStageInputQty('');
      setShowAddStageForm(false);
    }
  }

  return <section className="rail-card parcel-detail-card">
    <div className="detail-topline"><span className="detail-kicker">FICHE PARCELLE</span><button className="icon-button icon-button--small" aria-label="Modifier les limites" title="Modifier les limites" onClick={onEdit}>↗</button></div>
    <div className="detail-title"><span className="crop-avatar crop-avatar--large">{CROP_LABELS[parcel.cropType].slice(0, 1)}</span><div><h2>{parcel.name}</h2><p>{CROP_LABELS[parcel.cropType]} · <span className="status-pill">{STATUS_LABELS[parcel.status]}</span></p></div></div>
    <div className="detail-facts"><div><small>Surface</small><strong>{formatArea(parcel.areaHectares)}</strong></div><div><small>Cycles suivis</small><strong>{cycles.length}</strong></div></div>
    <div className="detail-divider" />
    <div className="detail-section-heading"><div><p className="eyebrow">CULTURE ACTUELLE</p><strong>{currentCycle?.cropName ?? currentCrop?.name ?? 'Aucune culture en cours'}</strong></div><span className={`cycle-status ${currentCycle ? 'cycle-status--active' : ''}`}>{currentCycle ? 'En cours' : '—'}</span></div>
    {currentCycle && <p className="cycle-meta">{currentCycle.season || 'Saison non précisée'}{currentCycle.variety ? ` · ${currentCycle.variety}` : ''} · semis {currentCycle.startDate}</p>}
    <button className="button button--outline button--wide detail-add-cycle" onClick={onAddCycle}>＋ Démarrer un cycle</button>
    <div className="detail-divider" />
    <div className="detail-section-heading"><div><p className="eyebrow">ROTATIONS & RENDEMENTS</p><strong>Historique cultural</strong></div><span className="history-count">{cycles.length}</span></div>
    {loading ? <p className="muted small-copy">Chargement de l’historique…</p> : cycles.length ? <div className="history-list">
      {cycles.map((cycle) => {
        const yieldData = yields[cycle.id];
        return <article className="history-item" key={cycle.id}>
          <span className={`history-marker ${cycle.status === 'IN_PROGRESS' ? 'history-marker--active' : ''}`} />
          <div className="history-content"><div><strong>{cycle.cropName ?? crops.find((crop) => crop.id === cycle.cropId)?.name ?? 'Culture'}</strong><span>{cycle.season || cycle.startDate}</span></div>
            {yieldData && <p>{formatNumber(yieldData.netYieldKgPerHa)} kg/ha <small>· {formatNumber(yieldData.totalNetWeightKg / 1000, 2)} t récoltées</small></p>}
            <div className="mini-timeline">{cycle.stages.slice(0, 7).map((stage) => <span key={stage.id} className={`timeline-dot timeline-dot--${stage.status.toLowerCase()}`} title={`${stage.name} · ${stage.status}`} />)}</div>
          </div>
        </article>;
      })}
    </div> : <p className="muted small-copy">Aucun cycle pour le moment. Ajoutez une culture pour démarrer votre historique.</p>}
    {currentCycle && <button className="button button--primary button--wide harvest-button" onClick={onAddHarvest}>＋ Saisir une récolte</button>}
    {currentCycle && yields[currentCycle.id]?.harvests?.length ? <div className="harvest-list">
      <p className="eyebrow">DERNIÈRES RÉCOLTES</p>
      {yields[currentCycle.id].harvests.map((harvest) => <div className="harvest-row" key={harvest.id}><span>{new Date(`${harvest.harvestDate}T00:00:00`).toLocaleDateString('fr-FR')}</span><strong>{formatNumber(harvest.netWeightKg)} kg net</strong></div>)}
    </div> : null}
    <div className="detail-divider" />
    <div className="journal-header">
      <div className="detail-section-heading">
        <div>
          <p className="eyebrow">LE CARNET DE TERRAIN</p>
          <strong>{currentCycle ? `Suivi de : ${activeCropName}${activeSeasonLabel}` : 'Étapes & interventions'}</strong>
        </div>
        <span className="progress-pill">{completedStagesCount} / {totalStagesCount} étapes</span>
      </div>
      {currentCycle && (
        <>
          <div className="journal-progress" aria-label={`Progression ${completedStagesCount} sur ${totalStagesCount} étapes`}>
            <div className="journal-progress__fill" style={{ width: `${progressPercent}%` }} />
          </div>
          <div className="journal-controls">
            {cycles.length > 1 && (
              <select
                aria-label="Cycle suivi dans le carnet"
                className="journal-cycle-select"
                value={currentCycle.id}
                onChange={(event) => {
                  setSelectedCycleId(event.target.value);
                  setExpandedStageId('');
                }}
              >
                {cycles.map((cycle) => {
                  const name = cycle.cropName ?? crops.find((c) => c.id === cycle.cropId)?.name ?? 'Culture';
                  return (
                    <option key={cycle.id} value={cycle.id}>
                      {name}{cycle.season ? ` — ${cycle.season}` : ''}
                    </option>
                  );
                })}
              </select>
            )}
            <button
              type="button"
              className="button button--outline journal-add-btn"
              onClick={() => setShowAddStageForm((open) => !open)}
            >
              {showAddStageForm ? 'Fermer' : '＋ Ajouter une étape'}
            </button>
          </div>
        </>
      )}
    </div>

    {showAddStageForm && currentCycle && (
      <form className="stage-form-card" onSubmit={(event) => void handleCreateCustomStage(event)}>
        <p className="eyebrow">NOUVELLE INTERVENTION LIBRE</p>
        <input
          aria-label="Nom de l’intervention"
          placeholder="Ex. Désherbage manuel complémentaire"
          value={newStageName}
          onChange={(event) => setNewStageName(event.target.value)}
          required
          maxLength={120}
        />
        <div className="stage-form-row">
          <select
            aria-label="Statut initial de l’étape"
            value={newStageStatus}
            onChange={(event) => setNewStageStatus(event.target.value as CulturalStage['status'])}
          >
            <option value="PENDING">À venir</option>
            <option value="IN_PROGRESS">En cours</option>
            <option value="COMPLETED">Terminée</option>
          </select>
          <input
            aria-label="Date de l’intervention"
            type="date"
            value={newStageDate}
            onChange={(event) => setNewStageDate(event.target.value)}
          />
          <input
            aria-label="Coût en FCFA"
            type="number"
            min="0"
            step="100"
            placeholder="Coût (FCFA)"
            value={newStageCost}
            onChange={(event) => setNewStageCost(event.target.value)}
          />
        </div>
        <div className="stage-form-row stage-form-row--input">
          <select
            aria-label="Type d’intrant libre"
            value={newStageInputType}
            onChange={(event) => setNewStageInputType(event.target.value as StageInputType)}
          >
            {INPUT_TYPES.map((type) => <option key={type} value={type}>{INPUT_TYPE_LABELS[type]}</option>)}
          </select>
          <input
            aria-label="Intrant utilisé"
            placeholder="Produit (optionnel)"
            value={newStageInputName}
            onChange={(event) => setNewStageInputName(event.target.value)}
          />
          <input
            aria-label="Quantité"
            type="number"
            min="0"
            step="0.1"
            placeholder="Qté"
            value={newStageInputQty}
            onChange={(event) => setNewStageInputQty(event.target.value)}
          />
          <input
            aria-label="Unité"
            placeholder="kg"
            value={newStageInputUnit}
            onChange={(event) => setNewStageInputUnit(event.target.value)}
          />
        </div>
        <textarea
          aria-label="Note d’observation libre"
          rows={2}
          placeholder="Observation terrain (optionnel)…"
          value={newStageNote}
          onChange={(event) => setNewStageNote(event.target.value)}
        />
        <div className="stage-form-actions">
          <button className="button button--primary" disabled={busy || !newStageName.trim()}>
            {busy ? 'Enregistrement…' : 'Enregistrer l’étape'}
          </button>
          <button type="button" className="button button--quiet" onClick={() => setShowAddStageForm(false)}>
            Annuler
          </button>
        </div>
      </form>
    )}

    {loading ? <p className="muted small-copy">Chargement du calendrier…</p> : orderedStages.length ? <div className="stage-timeline">
      {orderedStages.map((stage) => {
        const isExpanded = expandedStageId === stage.id;
        const inputCount = stage.inputs?.length ?? 0;
        return <article className={`stage-item${stage.status === 'COMPLETED' ? ' stage-item--completed' : ''}`} key={stage.id}>
          <span className={`stage-rail stage-rail--${stage.status.toLowerCase()}`} />
          <div className="stage-main">
            <div className="stage-heading">
              <div className="stage-title-row">
                <input
                  type="checkbox"
                  className="stage-checkbox"
                  checked={stage.status === 'COMPLETED'}
                  disabled={busy}
                  aria-label={`Marquer ${stage.name} comme terminée`}
                  title={stage.status === 'COMPLETED' ? 'Marquer à venir' : 'Marquer terminée'}
                  onChange={() => void toggleStageCompleted(stage)}
                />
                <button type="button" className="stage-title-btn" onClick={() => openStageEditor(stage)}>
                  <strong>{stage.name}</strong>
                </button>
              </div>
              <div className="stage-actions">
                <button
                  type="button"
                  className={`stage-status-chip stage-status-chip--${stage.status.toLowerCase()}`}
                  disabled={busy}
                  title="Changer le statut (À venir → En cours → Terminée)"
                  onClick={() => void advanceStageStatus(stage)}
                >
                  {STAGE_STATUS_LABELS[stage.status]}
                </button>
                <button
                  type="button"
                  className="stage-edit-btn"
                  aria-expanded={isExpanded}
                  onClick={() => openStageEditor(stage)}
                >
                  {isExpanded ? 'Fermer' : 'Saisir'}
                </button>
              </div>
            </div>

            {!isExpanded && (
              <>
                <div className="stage-meta-line">
                  {stage.performedDate && <span>Fait le {new Date(`${stage.performedDate}T00:00:00`).toLocaleDateString('fr-FR')}</span>}
                  {stage.cost !== undefined && stage.cost > 0 && <span>{formatNumber(stage.cost)} FCFA</span>}
                  {inputCount > 0 && <span>{inputCount} intrant{inputCount > 1 ? 's' : ''}</span>}
                </div>
                {stage.description && <p className="stage-note-preview">{stage.description}</p>}
                {stage.photos.length > 0 && <div className="photo-gallery">{stage.photos.map((photo) => <PhotoCard photo={photo} preview={photoPreviews[photo.id]} key={photo.id} />)}</div>}
              </>
            )}

            {isExpanded && (
              <form className="stage-editor" onSubmit={(event) => void handleSaveStageForm(event, stage.id)}>
                <div className="stage-form-row">
                  <select
                    aria-label={`Statut de ${stage.name}`}
                    value={editStatus}
                    onChange={(event) => setEditStatus(event.target.value as CulturalStage['status'])}
                  >
                    <option value="PENDING">À venir</option>
                    <option value="IN_PROGRESS">En cours</option>
                    <option value="COMPLETED">Terminée</option>
                  </select>
                  <input
                    aria-label={`Date d’exécution de ${stage.name}`}
                    type="date"
                    value={editPerformedDate}
                    onChange={(event) => setEditPerformedDate(event.target.value)}
                  />
                  <input
                    aria-label={`Coût FCFA de ${stage.name}`}
                    type="number"
                    min="0"
                    step="100"
                    placeholder="Coût (FCFA)"
                    value={editCost}
                    onChange={(event) => setEditCost(event.target.value)}
                  />
                </div>

                <div className="stage-inputs-box">
                  <div className="stage-inputs-head">
                    <span>Intrants utilisés</span>
                    <button
                      type="button"
                      className="text-button"
                      onClick={() =>
                        setEditInputs((list) => [
                          ...list,
                          { type: 'FERTILIZER', productName: '', quantity: '1', unit: 'kg', cost: '' },
                        ])
                      }
                    >
                      ＋ Ajouter un intrant
                    </button>
                  </div>
                  {editInputs.map((item, idx) => (
                    <div className="stage-input-row" key={idx}>
                      <select
                        aria-label={`Type intrant ${idx + 1}`}
                        value={item.type}
                        onChange={(event) =>
                          setEditInputs((list) =>
                            list.map((row, i) => (i === idx ? { ...row, type: event.target.value as StageInputType } : row)),
                          )
                        }
                      >
                        {INPUT_TYPES.map((type) => <option key={type} value={type}>{INPUT_TYPE_LABELS[type]}</option>)}
                      </select>
                      <input
                        aria-label={`Produit intrant ${idx + 1}`}
                        placeholder="Produit"
                        value={item.productName}
                        onChange={(event) =>
                          setEditInputs((list) =>
                            list.map((row, i) => (i === idx ? { ...row, productName: event.target.value } : row)),
                          )
                        }
                      />
                      <input
                        aria-label={`Quantité intrant ${idx + 1}`}
                        type="number"
                        min="0"
                        step="0.1"
                        placeholder="Qté"
                        value={item.quantity}
                        onChange={(event) =>
                          setEditInputs((list) =>
                            list.map((row, i) => (i === idx ? { ...row, quantity: event.target.value } : row)),
                          )
                        }
                      />
                      <input
                        aria-label={`Unité intrant ${idx + 1}`}
                        placeholder="kg"
                        value={item.unit}
                        onChange={(event) =>
                          setEditInputs((list) =>
                            list.map((row, i) => (i === idx ? { ...row, unit: event.target.value } : row)),
                          )
                        }
                      />
                      <button
                        type="button"
                        className="stage-input-remove"
                        aria-label={`Retirer intrant ${idx + 1}`}
                        onClick={() => setEditInputs((list) => list.filter((_, i) => i !== idx))}
                      >
                        ×
                      </button>
                    </div>
                  ))}
                </div>

                <textarea
                  aria-label={`Note d’observation de ${stage.name}`}
                  rows={2}
                  placeholder="Note d’observation terrain…"
                  value={editDescription}
                  onChange={(event) => setEditDescription(event.target.value)}
                />

                {stage.photos.length > 0 && <div className="photo-gallery">{stage.photos.map((photo) => <PhotoCard photo={photo} preview={photoPreviews[photo.id]} key={photo.id} />)}</div>}
                <label className="photo-upload">
                  ＋ Ajouter une photo géolocalisée
                  <input
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    disabled={busy}
                    onChange={(event) => {
                      onUploadPhoto(stage.id, event.currentTarget.files?.[0]);
                      event.currentTarget.value = '';
                    }}
                  />
                </label>

                <div className="stage-form-actions">
                  <button className="button button--primary" disabled={busy}>
                    {busy ? 'Enregistrement…' : 'Enregistrer'}
                  </button>
                  <button type="button" className="button button--quiet" onClick={() => setExpandedStageId('')}>
                    Fermer
                  </button>
                </div>
              </form>
            )}
          </div>
        </article>;
      })}
    </div> : <p className="muted small-copy">Les étapes culturales apparaîtront dès la création d’un cycle.</p>}
  </section>;
}

function PhotoCard({ photo, preview }: { photo: { id: string; storageKey: string; contentType: string; caption?: string; latitude?: number; longitude?: number; takenAt?: string; stageName?: string }; preview?: string }) {
  const imageUrl = preview ?? (/^https?:\/\//i.test(photo.storageKey) ? photo.storageKey : undefined);
  return <figure className="photo-card">
    {imageUrl ? <img src={imageUrl} alt={photo.caption || photo.stageName || 'Photo de parcelle'} /> : <div className="photo-placeholder"><span>▧</span><small>{photo.contentType.split('/').pop()?.toUpperCase()}</small></div>}
    <figcaption>{photo.caption || photo.stageName}{photo.latitude !== undefined && photo.longitude !== undefined && <small>⌖ {photo.latitude.toFixed(4)}, {photo.longitude.toFixed(4)}</small>}</figcaption>
  </figure>;
}

function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  return <div className="modal-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}>
    <section className="modal-card" role="dialog" aria-modal="true" aria-label={title}><div className="modal-heading"><h2>{title}</h2><button className="icon-button icon-button--small" onClick={onClose} aria-label="Fermer">×</button></div>{children}</section>
  </div>;
}
