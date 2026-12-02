# S6 — Mode conflit ciblé et bande de liaison

## Objectif
Afficher seulement le conflit sélectionné (contexte ~6 lignes) et le relier au Result.

## Exigences couvertes
FR-7, FR-8 ; hypothèse Q6 (fichier complet par défaut).

## Critères d'acceptation
- Bascule Fichier complet / Conflit ciblé (réglage + engrenage).
- Mode ciblé : volets du haut limités au conflit sélectionné plus ~6 lignes de contexte au-dessus ; le Result défile pour que le conflit soit sous la bande.
- Bande de liaison à la couleur « conflit » du schéma, avec pastille (numéro, nom, plage dans le Result) ; grisée quand résolu.
- Fenêtre de contexte calculée par une fonction pure testée (bords du fichier, conflits adjacents).
- Retour au mode complet sans perte d'état.

## Hors périmètre
Résumé du conflit (FR-21).

## Risques
Restreindre la vue des éditeurs natifs (folding/visible range) sans casser le scroll ; c'est la slice la plus risquée après S1.
