# P4 — Navigation et scroll

## Objectif
Naviguer entre changements et synchroniser le scroll Left↔Right, séparateurs mémorisés.

## Exigences couvertes
FR-3, FR-11 (navigation).

## Critères d'acceptation
- Flèches précédent/suivant de la barre d'outils : saut au changement/conflit et centrage dans les trois volets.
- Scroll Left↔Right synchronisé en tenant compte des lignes ajoutées/supprimées ; Result indépendant.
- Ratios des séparateurs mémorisés (`PersistentStateComponent`).

## Hors périmètre
Mode ciblé (P6).

## Risques
Alignement du scroll quand les nombres de lignes diffèrent.
