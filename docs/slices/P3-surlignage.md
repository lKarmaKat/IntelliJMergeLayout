# P3 — Surlignage et marges

## Objectif
Afficher les zones comme le natif (couleurs du schéma) et offrir Ignore/Accept dans la marge.

## Exigences couvertes
FR-4, FR-10, FR-13.

## Critères d'acceptation
- Surlignage des zones dans les trois éditeurs avec les couleurs du schéma de diff (modifié, ajouté, supprimé, conflit), thèmes clair et sombre ; aucune couleur codée en dur.
- Icônes Ignore (X) et Accept (double chevron vers le bas) sur la première ligne d'un conflit ouvert des volets du haut ; clic = opération du modèle.
- Menu contextuel : Accept Left/Right Side, Resolve using…, Ignore….
- Les zones résolues perdent leur surlignage de conflit (jamais de vert pour « résolu »).

## Hors périmètre
Pastilles numérotées (P5).

## Risques
Mise à jour des surlignages pendant l'édition ; performance sur gros fichiers.
