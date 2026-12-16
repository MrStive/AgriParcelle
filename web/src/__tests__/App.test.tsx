import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../App';

vi.mock('../components/ParcelMap', () => ({
  ParcelMap: (props: { userLocation?: { lng: number; lat: number } | null; drawMode?: string }) => (
    <div
      data-testid="parcel-map"
      data-draw-mode={props.drawMode ?? ''}
      data-user-lng={props.userLocation?.lng ?? ''}
      data-user-lat={props.userLocation?.lat ?? ''}
    />
  ),
}));

function jsonResponse(body: unknown): Response {
  return {
    ok: true,
    status: 200,
    json: async () => body,
  } as Response;
}

const farm = {
  id: 'farm-1',
  name: 'Les Jardins du Centre',
  city: 'Yaoundé',
  ownerId: 'user-1',
  createdAt: new Date().toISOString(),
};

const parcelCollection = {
  type: 'FeatureCollection',
  features: [
    {
      type: 'Feature',
      id: 'parcel-1',
      geometry: {
        type: 'Polygon',
        coordinates: [[[11.49, 3.86], [11.505, 3.86], [11.505, 3.872], [11.49, 3.872], [11.49, 3.86]]],
      },
      properties: {
        id: 'parcel-1',
        farmId: 'farm-1',
        name: 'Parcelle Manguier',
        cropType: 'MAIZE',
        status: 'ACTIVE',
        areaHectares: 2.4,
        createdAt: new Date().toISOString(),
      },
    },
  ],
};

describe('App', () => {
  let getCurrentPositionMock: ReturnType<typeof vi.fn>;
  let watchPositionMock: ReturnType<typeof vi.fn>;
  let clearWatchMock: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    sessionStorage.clear();
    getCurrentPositionMock = vi.fn((success: PositionCallback) => {
      success({
        coords: {
          latitude: 3.8712,
          longitude: 11.5214,
          accuracy: 8,
          altitude: null,
          altitudeAccuracy: null,
          heading: null,
          speed: null,
          toJSON: () => ({}),
        },
        timestamp: Date.now(),
        toJSON: () => ({}),
      } as GeolocationPosition);
    });
    watchPositionMock = vi.fn(() => 1);
    clearWatchMock = vi.fn();

    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: getCurrentPositionMock,
        watchPosition: watchPositionMock,
        clearWatch: clearWatchMock,
      },
    });

    vi.stubGlobal(
      'fetch',
      vi.fn((input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes('/health')) {
          return Promise.resolve(jsonResponse({ status: 'UP' }));
        }
        if (url.includes('/auth/login')) {
          return Promise.resolve(jsonResponse({
            accessToken: 'access-token',
            refreshToken: 'refresh-token',
            tokenType: 'Bearer',
            expiresIn: 900,
            user: { id: 'user-1', email: 'agriculteur@example.cm' },
          }));
        }
        if (url.endsWith('/farms')) return Promise.resolve(jsonResponse([farm]));
        if (url.includes('/farms/farm-1/parcels')) return Promise.resolve(jsonResponse(parcelCollection));
        if (url.endsWith('/crops')) return Promise.resolve(jsonResponse([]));
        return Promise.resolve(jsonResponse([]));
      }),
    );
  });

  it('shows the authenticated login form before accessing farm data', async () => {
    render(<App />);

    expect(screen.getByRole('heading', { name: 'Connectez-vous' })).toBeInTheDocument();
    expect(screen.getByLabelText('Adresse e-mail')).toBeInTheDocument();
    expect(screen.queryByTestId('parcel-map')).not.toBeInTheDocument();
    expect(await screen.findByText(/API opérationnelle/)).toBeInTheDocument();
  });

  it('authenticates, centers map on user geolocation, and displays parcels', async () => {
    render(<App />);

    fireEvent.change(screen.getByLabelText('Adresse e-mail'), {
      target: { value: 'agriculteur@example.cm' },
    });
    fireEvent.change(screen.getByLabelText('Mot de passe'), {
      target: { value: 'motdepasse123' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Se connecter/ }));

    expect((await screen.findAllByText('Les Jardins du Centre')).length).toBeGreaterThan(0);
    expect(await screen.findByText('Parcelle Manguier')).toBeInTheDocument();
    const mapEl = await screen.findByTestId('parcel-map');
    expect(mapEl).toBeInTheDocument();
    expect(getCurrentPositionMock).toHaveBeenCalledWith(
      expect.any(Function),
      expect.any(Function),
      expect.objectContaining({ enableHighAccuracy: true, timeout: 8000 }),
    );
    expect(mapEl).toHaveAttribute('data-user-lng', '11.5214');
    expect(mapEl).toHaveAttribute('data-user-lat', '3.8712');
    expect(await screen.findByText(/API connectée/)).toBeInTheDocument();
  });

  it('offers 3 creation modes centered on user location and filters GPS accuracy > 15 m', async () => {
    render(<App />);

    fireEvent.change(screen.getByLabelText('Adresse e-mail'), {
      target: { value: 'agriculteur@example.cm' },
    });
    fireEvent.change(screen.getByLabelText('Mot de passe'), {
      target: { value: 'motdepasse123' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Se connecter/ }));

    await screen.findByText('Parcelle Manguier');
    await screen.findByTestId('parcel-map');
    fireEvent.click(screen.getByRole('button', { name: '＋ Nouvelle parcelle' }));

    // 3 onglets disponibles et mode rapide 1 ha généré automatiquement sans clic manuel
    expect(screen.getByRole('tab', { name: 'Depuis ma position' })).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('tab', { name: 'Relevé GPS' })).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Tracer sur carte' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Enregistrer' })).not.toBeDisabled();

    // Bascule en mode Relevé GPS et vérification du filtre > 15 m
    watchPositionMock.mockImplementation((success: PositionCallback) => {
      success({
        coords: {
          latitude: 3.872,
          longitude: 11.522,
          accuracy: 25,
          altitude: null,
          altitudeAccuracy: null,
          heading: null,
          speed: null,
          toJSON: () => ({}),
        },
        timestamp: Date.now(),
        toJSON: () => ({}),
      } as GeolocationPosition);
      return 42;
    });

    fireEvent.click(screen.getByRole('tab', { name: 'Relevé GPS' }));
    expect(await screen.findByText(/précision/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Ajouter ma position actuelle/ }));
    expect(screen.getByText(/Point filtré/i)).toBeInTheDocument();
    expect(screen.getByText('0 coin')).toBeInTheDocument();
  });

  it('renders interactive field journal with progress, cycle switcher, stage editor, and custom stage creation', async () => {
    const cyclesFixture = [
      {
        id: 'cycle-1',
        parcelId: 'parcel-1',
        cropId: 'crop-plantain',
        cropName: 'Banane plantain',
        season: '2026A',
        startDate: '2026-03-01',
        status: 'IN_PROGRESS',
        sownAreaHa: 2.4,
        stages: [
          {
            id: 'stage-1',
            cycleId: 'cycle-1',
            name: 'Préparation du sol',
            stageOrder: 1,
            status: 'PENDING',
            photos: [],
          },
          {
            id: 'stage-2',
            cycleId: 'cycle-1',
            name: 'Plantation',
            stageOrder: 2,
            status: 'COMPLETED',
            performedDate: '2026-03-05',
            cost: 45000,
            inputs: [
              { id: 'in-1', type: 'SEED', productName: 'Rejets PIF', quantity: 400, unit: 'unités' },
            ],
            photos: [],
          },
        ],
      },
      {
        id: 'cycle-2',
        parcelId: 'parcel-1',
        cropId: 'crop-maize',
        cropName: 'Maïs',
        season: '2025B',
        startDate: '2025-09-01',
        status: 'COMPLETED',
        sownAreaHa: 2.4,
        stages: [],
      },
    ];

    const fetchMock = vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.includes('/health')) return Promise.resolve(jsonResponse({ status: 'UP' }));
      if (url.includes('/auth/login')) {
        return Promise.resolve(
          jsonResponse({
            accessToken: 'access-token',
            refreshToken: 'refresh-token',
            tokenType: 'Bearer',
            expiresIn: 900,
            user: { id: 'user-1', email: 'agriculteur@example.cm' },
          }),
        );
      }
      if (url.endsWith('/farms')) return Promise.resolve(jsonResponse([farm]));
      if (url.includes('/farms/farm-1/parcels')) return Promise.resolve(jsonResponse(parcelCollection));
      if (url.includes('/parcels/parcel-1/cycles')) return Promise.resolve(jsonResponse(cyclesFixture));
      if (url.includes('/stages/stage-1') && init?.method === 'PATCH') {
        return Promise.resolve(jsonResponse({ ...cyclesFixture[0].stages[0], status: 'COMPLETED' }));
      }
      if (url.includes('/cycles/cycle-1/stages') && init?.method === 'POST') {
        return Promise.resolve(
          jsonResponse({
            id: 'stage-3',
            cycleId: 'cycle-1',
            name: 'Désherbage complémentaire',
            stageOrder: 3,
            status: 'COMPLETED',
            photos: [],
          }),
        );
      }
      return Promise.resolve(jsonResponse([]));
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<App />);
    fireEvent.change(screen.getByLabelText('Adresse e-mail'), {
      target: { value: 'agriculteur@example.cm' },
    });
    fireEvent.change(screen.getByLabelText('Mot de passe'), {
      target: { value: 'motdepasse123' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Se connecter/ }));

    fireEvent.click(await screen.findByText('Parcelle Manguier'));

    expect(await screen.findByText('Suivi de : Banane plantain — 2026A')).toBeInTheDocument();
    expect(screen.getByText('1 / 2 étapes')).toBeInTheDocument();
    expect(screen.getByLabelText('Cycle suivi dans le carnet')).toBeInTheDocument();

    // Case à cocher pour marquer l'étape 1 comme terminée
    fireEvent.click(screen.getByLabelText('Marquer Préparation du sol comme terminée'));
    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining('/api/v1/stages/stage-1'),
        expect.objectContaining({ method: 'PATCH' }),
      );
    });

    // Ouverture de l'accordéon de saisie sur une étape
    fireEvent.click((await screen.findAllByRole('button', { name: 'Saisir' }))[0]);
    expect(screen.getByLabelText('Coût FCFA de Préparation du sol')).toBeInTheDocument();
    expect(screen.getByLabelText('Note d’observation de Préparation du sol')).toBeInTheDocument();

    // Ajout d'une étape libre
    fireEvent.click(screen.getByRole('button', { name: /Ajouter une étape/ }));
    fireEvent.change(screen.getByLabelText('Nom de l’intervention'), {
      target: { value: 'Désherbage complémentaire' },
    });
    const saveStageButton = await screen.findByRole('button', { name: 'Enregistrer l’étape' });
    fireEvent.click(saveStageButton);
    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining('/api/v1/cycles/cycle-1/stages'),
        expect.objectContaining({ method: 'POST' }),
      );
    });
  });

  it('switches to sign up, validates confirmation, surfaces 409 errors, and redirects to map on success', async () => {
    let attempt = 0;
    const fetchMock = vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.includes('/health')) return Promise.resolve(jsonResponse({ status: 'UP' }));
      if (url.includes('/auth/register') && init?.method === 'POST') {
        attempt += 1;
        if (attempt === 1) {
          return Promise.resolve({
            ok: false,
            status: 409,
            json: async () => ({
              code: 'AGRIPARCELLE-409-002',
              message: 'un compte existe déjà avec cette adresse e-mail',
            }),
          } as Response);
        }
        return Promise.resolve({
          ok: true,
          status: 201,
          json: async () => ({
            accessToken: 'new-access-token',
            refreshToken: 'new-refresh-token',
            tokenType: 'Bearer',
            expiresIn: 900,
            user: {
              id: 'user-new',
              fullName: 'Amina Kouam',
              email: 'amina@exploitation.cm',
              role: 'EXPLOITANT',
              farmId: 'farm-new',
            },
          }),
        } as Response);
      }
      if (url.endsWith('/farms')) {
        return Promise.resolve(
          jsonResponse([{ ...farm, id: 'farm-new', name: 'Ferme Kouam' }]),
        );
      }
      if (url.includes('/farms/farm-new/parcels')) {
        return Promise.resolve(jsonResponse({ type: 'FeatureCollection', features: [] }));
      }
      return Promise.resolve(jsonResponse([]));
    });
    vi.stubGlobal('fetch', fetchMock);

    render(<App />);
    fireEvent.click(screen.getByRole('tab', { name: 'Créer un compte' }));

    fireEvent.change(screen.getByLabelText('Nom complet'), {
      target: { value: 'Amina Kouam' },
    });
    fireEvent.change(screen.getByLabelText('Adresse e-mail'), {
      target: { value: 'amina@exploitation.cm' },
    });
    fireEvent.change(screen.getByLabelText(/Nom de l’exploitation/), {
      target: { value: 'Ferme Kouam' },
    });
    fireEvent.change(screen.getByLabelText('Mot de passe'), {
      target: { value: 'Secret2026!' },
    });
    fireEvent.change(screen.getByLabelText('Confirmation'), {
      target: { value: 'Different2026!' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Créer mon compte/ }));

    expect(screen.getByRole('alert')).toHaveTextContent(
      'Les mots de passe ne correspondent pas.',
    );

    fireEvent.change(screen.getByLabelText('Confirmation'), {
      target: { value: 'Secret2026!' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Créer mon compte/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'un compte existe déjà avec cette adresse e-mail',
    );

    fireEvent.click(screen.getByRole('button', { name: /Créer mon compte/ }));
    expect(await screen.findByTestId('parcel-map')).toBeInTheDocument();
    expect(await screen.findByText('Amina Kouam')).toBeInTheDocument();
  });
});
