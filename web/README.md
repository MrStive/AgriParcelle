# AgriParcelle Web

Interface cartographique React + TypeScript + Vite + MapLibre GL JS.

## Démarrage

```bash
npm install
cp .env.example .env
npm run dev
```

L'application est servie sur <http://localhost:5173>. Les appels `/api` sont proxyfiés vers
`http://localhost:8080` (configurable via `VITE_PROXY_TARGET`).

## Endpoints utilisés

- `GET /api/v1/health` : état du backend, affiché dans le bandeau.
- `GET /api/v1/parcels` : parcelles authentifiées, chargées si `VITE_API_TOKEN` est défini.

Sans jeton, l'interface affiche un jeu de parcelles de démonstration autour de Yaoundé.

## Scripts

```bash
npm run dev      # serveur de développement
npm run build    # vérification TypeScript + build de production
npm run preview  # prévisualisation du build
npm test         # tests Vitest
npm run lint     # ESLint
```
