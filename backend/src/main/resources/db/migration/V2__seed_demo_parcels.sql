INSERT INTO t_parcel
    (c_id, c_name, c_crop_type, c_status, c_area_hectares, c_boundary, c_created_at)
VALUES
    (
        '6f1f6f6e-9f3e-4f0e-9f5a-1c2b3d4e5f60',
        'Parcelle Manguier',
        'MAIZE',
        'ACTIVE',
        218.5000,
        ST_GeomFromText(
            'POLYGON((11.4900 3.8600, 11.5050 3.8600, 11.5050 3.8720, 11.4900 3.8720, 11.4900 3.8600))',
            4326
        ),
        NOW()
    ),
    (
        '7a2e7a7f-8b4d-4a1e-8a6b-2d3c4e5f6071',
        'Parcelle Nkolbisson',
        'COCOA',
        'ACTIVE',
        142.2500,
        ST_GeomFromText(
            'POLYGON((11.5200 3.8800, 11.5340 3.8800, 11.5340 3.8920, 11.5200 3.8920, 11.5200 3.8800))',
            4326
        ),
        NOW()
    ),
    (
        '8b3f8b80-9c5e-4b2f-9b7c-3e4d5f607182',
        'Parcelle Obili',
        'CASSAVA',
        'FALLOW',
        96.0000,
        ST_GeomFromText(
            'POLYGON((11.4600 3.8400, 11.4700 3.8400, 11.4700 3.8480, 11.4600 3.8480, 11.4600 3.8400))',
            4326
        ),
        NOW()
    )
ON CONFLICT (c_id) DO NOTHING;
