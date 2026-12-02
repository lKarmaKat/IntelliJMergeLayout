# S4 — Numérotation des conflits et icônes de marge

## Objectif
Lier visuellement chaque conflit ouvert à son numéro dans les trois volets ; icônes d'acceptation adaptées au layout.

## Exigences couvertes
FR-4, FR-5, FR-13.

## Critères d'acceptation
- Pastille numérotée neutre dans la marge des trois volets, uniquement pour les conflits ouverts ; changements sans conflit sans numéro.
- Numéros stables : résoudre le conflit 2 ne renumérote pas le 3.
- Un conflit résolu perd sa pastille ; le vert n'est jamais utilisé pour « résolu ».
- Volets du haut : icône Ignore (X) et Accept (double chevron vers le bas) sur la première ligne d'un conflit ouvert ; menu contextuel natif conservé.
- Logique de numérotation et d'état testée en unitaire (sans UI) ; couleurs via schéma/`JBColor`.

## Hors périmètre
Barre de conflits (S5).

## Risques
Ajout de gouttières/renderers dans les éditeurs natifs sans casser les icônes natives ; mise à jour en direct quand le Result change.
