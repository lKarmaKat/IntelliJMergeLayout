# S5 — Barre de conflits

## Objectif
Naviguer et résoudre par une barre de puces, une par conflit ouvert.

## Exigences couvertes
FR-6, FR-13, NFR-7.

## Critères d'acceptation
- Une puce par conflit ouvert : numéro, nom du contexte (méthode/symbole sinon plage de lignes), plage de lignes.
- Clic = sélection et défilement vers le conflit dans les volets.
- Boutons Accept Left, Accept Right, Reset pour le conflit sélectionné ; après Accept, sélection du conflit ouvert suivant.
- Un conflit résolu disparaît de la barre.
- Contrôles réels (boutons) avec libellé accessible ; navigation clavier.
- Calcul du nom de contexte testé en unitaire (avec repli sur la plage de lignes).

## Hors périmètre
Mode ciblé (S6).

## Risques
Résolution du nom de symbole selon le langage (PSI optionnel) ; coût sur gros fichiers (NFR-5).
