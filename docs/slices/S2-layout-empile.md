# S2 — Layout empilé

## Objectif
Layout empilé utilisable : Left | Right en haut, Result en bas, avec liaisons natives conservées.

## Exigences couvertes
FR-1, FR-10, FR-11.

## Critères d'acceptation
- Dans le dialogue Merge Revisions, Left et Right sont côte à côte en haut, Result en dessous.
- Ribbons masqués ou remplacés sans artefact ; aucune exception à l'ouverture, à la fermeture, ni au redimensionnement.
- Scroll synchronisé Left↔Right ; Result indépendant.
- Titres « Changes from <branche> », « Result », « Show Details », compteur « N changes. M conflicts. », barre d'outils et boutons du bas intacts et fonctionnels (FR-11).
- Accept/Ignore natifs, navigation entre changements, Apply fonctionnent.
- Aucune couleur codée en dur ; rendu correct en thème clair et sombre (vérification manuelle).
- Fermeture du dialogue : plus aucun listener vivant (NFR-3).

## Hors périmètre
Réglage bascule (S3), pastilles (S4).

## Risques
Comportement différent selon le contexte d'ouverture (dialogue, onglet éditeur) ; focus clavier après déplacement des composants.
