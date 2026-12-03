# P1 — Modèle pur

## Objectif
Le cœur logique, sans Swing : zones, états, numérotation, opérations de résolution exprimées en éditions du texte Result.

## Exigences couvertes
FR-5 (numéros stables), FR-13, base de FR-4, FR-6, FR-9.

## Critères d'acceptation
- Un `MergeModel` construit à partir des trois textes expose les changements (type, plages Left/Result/Right, ouvert/résolu).
- `accept(change, side)`, `ignore(change)`, `reset(change)` produisent l'édition attendue du Result ; les plages restent cohérentes après chaque opération (y compris quand une résolution décale les suivantes).
- Numérotation : uniquement les conflits ouverts, numéros stables après résolution d'un autre conflit.
- Tests unitaires sur cas limites : conflits adjacents, début/fin de fichier, ajout/suppression pur, fichier vide, fins de ligne.
- Aucun import Swing/éditeur ; classes internes : aucune.

## Hors périmètre
Rendu. Provenance (P7).

## Risques
Tenir les plages à jour pendant l'édition manuelle du Result (RangeMarkers) : le modèle doit rester cohérent quand l'utilisateur tape.
