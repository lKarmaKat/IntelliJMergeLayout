# P2 — Viewer minimal

## Objectif
Un `MergeTool` propre qui s'ouvre, affiche trois éditeurs empilés et permet d'appliquer ou d'annuler, avec repli sur le natif.

## Exigences couvertes
FR-1, FR-2 (Columns → natif), FR-11, FR-12, NFR-2, NFR-3, NFR-4.

## Critères d'acceptation
- `StackedMergeTool` crée notre viewer ; Left | Right en haut, Result en bas ; titres « Changes from <branche> » et « Result » repris des titres de la requête.
- Apply : écrit le Result (`finishMerge(RESOLVED)`) ; Cancel et boutons Accept Left/Right natifs du dialogue fonctionnent (`getResolveAction`).
- Échec à la création ou à l'init : délégation au merge natif + notification discrète.
- Réglage Columns : délégation au natif.
- Tout est sur l'EDT et rattaché à des `Disposable`.
- Le code du hack (`MergeViewerAdapter`) est retiré.

## Hors périmètre
Surlignage, marges, scroll sync, numéros.

## Risques
Barre d'outils/bouton Apply du dialogue : s'assurer que les actions de résolution du `MergeViewer` sont bien câblées.
