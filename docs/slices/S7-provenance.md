# S7 — Provenance

## Objectif
Indiquer d'où vient un bloc résolu.

## Exigences couvertes
FR-9, FR-10.

## Critères d'acceptation
- Après Accept, marqueur `»` (de Left) ou `«` (de Right) dans la marge du Result, sur la première ligne du bloc résolu.
- Le marqueur suit le bloc lors des éditions ; il disparaît au Reset.
- Couleurs du schéma uniquement ; infobulle indiquant le côté.
- Modèle de provenance testé en unitaire.

## Hors périmètre
Provenance après édition manuelle libre du bloc (best effort, documenté).

## Risques
Suivre le bloc dans le Result avec des `RangeMarker`.
