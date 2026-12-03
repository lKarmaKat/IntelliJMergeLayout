# P0 — Spike API

## Objectif
Savoir ce que la plateforme 252 met à disposition en API publique pour : calculer les zones de merge à trois voies, créer des éditeurs sur des documents, gérer l'undo, dessiner des marges, synchroniser le scroll. Décider de l'algorithme.

## Exigences couvertes
NFR-6 ; prépare FR-4, FR-5, FR-10, FR-13.

## Critères d'acceptation
- `docs/spike-P0.md` : inventaire (classe, public/interne, rôle) pour chaque besoin, vérifié sur les sources 252 **et** sur le jar de l'IDE (`javap`/annotations).
- Décision écrite sur le calcul à trois voies : API de la plateforme (laquelle) ou algorithme maison.
- Preuve par test : à partir de trois textes, on obtient la liste des zones (conflit, changement gauche, changement droit, identique) avec leurs plages, cohérente avec ce que montre le merge natif sur le dépôt de test (3 conflits + bleu/vert/gris).
- Preuve par test : un éditeur sur le document Result d'une `TextMergeRequest` est modifiable, undo fonctionne, et `finishMerge` est atteignable.
- Rapport de viabilité (porte de décision).

## Hors périmètre
UI finale.

## Risques
Calcul à trois voies entièrement interne : il faudrait un algorithme maison (coût élevé).
