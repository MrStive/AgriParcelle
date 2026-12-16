import type { Parcel } from '../api/client';

export const SAMPLE_PARCELS: Parcel[] = [
  {
    id: 'demo-manguier',
    name: 'Parcelle Manguier',
    cropType: 'MAIZE',
    status: 'ACTIVE',
    areaHectares: 218.5,
    createdAt: new Date().toISOString(),
    boundary: {
      type: 'Polygon',
      coordinates: [
        [
          [11.49, 3.86],
          [11.505, 3.86],
          [11.505, 3.872],
          [11.49, 3.872],
          [11.49, 3.86],
        ],
      ],
    },
  },
  {
    id: 'demo-nkolbisson',
    name: 'Parcelle Nkolbisson',
    cropType: 'COCOA',
    status: 'ACTIVE',
    areaHectares: 142.25,
    createdAt: new Date().toISOString(),
    boundary: {
      type: 'Polygon',
      coordinates: [
        [
          [11.52, 3.88],
          [11.534, 3.88],
          [11.534, 3.892],
          [11.52, 3.892],
          [11.52, 3.88],
        ],
      ],
    },
  },
  {
    id: 'demo-obili',
    name: 'Parcelle Obili',
    cropType: 'CASSAVA',
    status: 'FALLOW',
    areaHectares: 96,
    createdAt: new Date().toISOString(),
    boundary: {
      type: 'Polygon',
      coordinates: [
        [
          [11.46, 3.84],
          [11.47, 3.84],
          [11.47, 3.848],
          [11.46, 3.848],
          [11.46, 3.84],
        ],
      ],
    },
  },
];
