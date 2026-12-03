# P8 — Actions du bandeau natif et undo

## Exigences couvertes
FR-11.

## Critères d'acceptation
- « Apply non-conflicting changes : Left / All / Right », baguette « Resolve automatically », compteur « N changes. M conflicts. ».
- Undo/redo cohérents avec les opérations du modèle.

## Risques
Auto-résolution : réutiliser une API publique si elle existe, sinon limiter aux cas triviaux.
