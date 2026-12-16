# Guide rapide d'utilisation terrain — AgriParcelle

Ce guide présente les opérations essentielles pour les équipes terrain (exploitants et agronomes) sur l'application mobile **Offline-First** et le portail web cartographique.

## 1. Préparation avant le départ sur le terrain (avec réseau)

1. Ouvrez l'application mobile AgriParcelle et connectez-vous avec votre compte exploitation (`EXPLOITANT` ou `AGRONOME`).
2. Depuis l'accueil, lancez une **synchronisation initiale** afin de mettre en cache dans la base locale SQLCipher :
   - votre exploitation et ses parcelles existantes,
   - le **référentiel des cultures** (`Maïs`, `Manioc`, `Cacao`, `Tomate`, `Riz`, `Banane plantain`), indispensable pour créer des campagnes hors-ligne.
3. Affichez la zone cible sur l'écran cartographique : les tuiles OpenStreetMap consultées sont automatiquement conservées en cache disque local.
4. Vérifiez que la bannière supérieure indique **« En ligne »**.

## 2. Relevé d'une parcelle sur le terrain (avec ou sans réseau)

Ouvrez l'onglet **Carte** puis choisissez l'un des deux modes :

- **Tracé manuel** : touchez la carte pour placer chaque sommet du polygone, puis validez dès que la forme est fermée.
- **Mode « Marche autour de la parcelle »** :
  1. Placez-vous au premier coin de la parcelle et démarrez l'enregistrement GPS.
  2. Marchez lentement le long du périmètre. L'application **filtre automatiquement tout point GPS dont la précision est > 10 m** afin d'éviter les polygones déformés sous couvert arboré.
  3. Terminez la marche au point de départ : la surface provisoire (en hectares) s'affiche en temps réel avant enregistrement.
  4. Renseignez le nom de la parcelle, le type de culture et le type de sol, puis enregistrez.

> **Hors-ligne :** la parcelle est immédiatement consultable localement et placée dans `sync_queue` (`PENDING_SYNC`) avec un identifiant d'idempotence `UUID v4` (`X-Idempotency-Key`). La surface définitive (calcul géodésique PostGIS `ST_Area(geom::geography)`) remplace l'estimation locale dès la synchronisation.

## 3. Saisie d'un cycle cultural, des étapes et des photos

1. Sélectionnez la parcelle puis créez un **cycle cultural** (culture, variété, saison, surface emblavée et objectif de rendement). Les **7 étapes prévisionnelles (`ET-01` à `ET-07`)** sont générées automatiquement et planifient les rappels locaux à 8 h.
2. Lors de chaque intervention (semis, sarclage, fertilisation, traitement) :
   - enregistrez l'état, la date, la main-d'œuvre (hommes-jours), le coût et les **intrants** (`SEED`, `FERTILIZER`, `PESTICIDE`, etc.) ;
   - joignez jusqu'à **5 photos** par étape (formats JPEG/PNG/WebP, ≤ 5 Mo) : les coordonnées GPS et l'horodatage sont attachés automatiquement et conservés en local jusqu'au retour du réseau.

## 4. Saisie des récoltes et consultation du bilan

- Enregistrez le **poids brut (kg)** et les **pertes de triage (kg)**.
- L'application calcule instantanément en local :
  - Poids net marchand = `Poids brut − Pertes de triage`
  - Rendement net (`kg/ha` et `t/ha`) = `Somme(poids nets) / Surface emblavée`
  - Écart vs objectif (`%`) et coût unitaire (`FCFA/kg`).

## 5. Retour du réseau et gestion des conflits

- Dès le retour d'une connexion (Wi-Fi / 4G), le bandeau passe à **« Synchronisation… »** puis **« En ligne · 0 en attente »**. Chaque requête rejoue sa clé `X-Idempotency-Key` pour garantir **zéro doublon** même en cas de coupure en cours d'envoi.
- **Si une parcelle passe en état `CONFLICT` (HTTP 409)** : cela signifie qu'elle chevauche une parcelle déjà enregistrée sur la même exploitation. Ouvrez l'élément en conflit, consultez l'identifiant de la parcelle concurrente, ajustez les sommets de votre tracé et relancez la synchronisation.

## 6. Portail Web & Exports

Depuis le portail web React + MapLibre :
- Basculez entre la vue **Plan** et **Satellite** et visualisez toutes les parcelles et alertes d'échéance.
- Consultez le tableau de bord analytique multi-parcelles (comparatif par parcelle, culture et campagne).
- Exportez les bilans en **PDF**, **CSV UTF-8** ou **GeoJSON** en un clic depuis le tableau de bord.
