# Checklist de validation visuelle (phase 4)

Un agent ne voit pas l'interface : cette liste est à dérouler par l'utilisateur. Joindre une capture pour chaque point douteux.

## Préparation

1. `bash scripts/make-test-repo.sh` puis `./gradlew runIde`.
2. Ouvrir `build/test-repo`, menu Git | Resolve Conflicts, ouvrir `AidCalculator.java` (« Merge »).
3. Refaire les points marqués (clair/sombre) avec le thème clair puis sombre.

## Disposition et couleurs (FR-1, FR-10, FR-11)

- [ ] Left et Right côte à côte en haut, Result en bas, titres « Changes from … » / « Result » conservés.
- [ ] Conflits en rouge, modifié en bleu, ajouté en vert, supprimé en gris, dans les trois volets (clair et sombre).
- [ ] Aucun vert pour un conflit résolu (un conflit résolu perd sa couleur).
- [ ] Compteur « N changes. M conflicts. » à jour après chaque action, y compris après Ctrl+Z.

## Marges et actions (FR-4, FR-5, FR-9, FR-13)

- [ ] Icônes Accept / Ignore visibles et cliquables dans les marges de Left et Right ; infobulles lisibles.
- [ ] Menu contextuel (clic droit) : Accept Left / Right, Ignore, Reset sur le changement sous le curseur.
- [ ] Pastilles numérotées uniquement sur les conflits ouverts, mêmes numéros après résolution d'un autre conflit ; contraste suffisant en clair et sombre.
- [ ] Marqueur `»` (de Left) / `«` (de Right) sur la première ligne d'un bloc résolu ; absent après Ignore ou Reset ; position correcte après édition du Result.

## Barre de conflits (FR-6)

- [ ] Une puce par conflit ouvert (numéro, nom de méthode si trouvé, plage de lignes) ; le nom de méthode apparaît-il sur un vrai dépôt Java ?
- [ ] Clic sur une puce : sélection et défilement des trois volets ; Accept Left / Right passe au conflit suivant ; Reset agit comme attendu.
- [ ] Navigation au clavier (Tab) et lecteur d'écran : les boutons ont un nom.

## Navigation et scroll (FR-3)

- [ ] Boutons « Previous / Next Change » de la barre d'outils : saut et centrage dans les trois volets, bouton grisé aux extrémités.
- [ ] Scroll de Left entraîne Right en face des mêmes lignes, même quand un côté a des lignes ajoutées ou supprimées ; le Result défile seul.
- [ ] Les deux séparateurs mémorisent leur position après fermeture/réouverture.

## Mode « conflit ciblé » (FR-7, FR-8)

- [ ] Bascule par le bouton de la barre d'outils et par Settings | Tools | Merge Layout.
- [ ] Left et Right ne montrent que le conflit sélectionné avec ~6 lignes de contexte ; **le conflit est-il bien collé en bas des volets du haut (reporté P6) ?**
- [ ] Le Result défile pour que le conflit soit sous la bande ; la bande est rouge, grisée avec « (resolved) » une fois résolue ; **ordre barre / titre « Result » / bande acceptable ?**
- [ ] Aucun pli ne se rouvre tout seul (Ctrl+End, Rechercher) ; pas de trait de séparation parasite sur les lignes de bord.
- [ ] Repasser en « fichier complet » : la position de lecture est raisonnable.

## Actions groupées et undo (FR-11)

- [ ] « Apply Non-Conflicting Changes » (menu Left / All / Right) et la baguette « Resolve automatically » (grisée quand rien à faire) ; **préférer des boutons visibles comme le natif ?**
- [ ] Ctrl+Z / Ctrl+Shift+Z après chaque action : texte, couleurs, pastilles, marqueurs et compteur restent cohérents.
- [ ] Apply / Cancel / Accept Left / Accept Right de la fenêtre se comportent comme le natif (dialogues, marquage résolu dans Git).

## Repli et réglages (FR-2, FR-12)

- [ ] Réglage « Colonnes » : le merge natif s'ouvre, sans erreur.
- [ ] Menu engrenage : entrée Stacked / Columns, prise en compte à la fusion suivante.
- [ ] Fichier binaire, fichier très gros, fichier sans conflit : aucun blocage, repli propre avec notification discrète.

## Thème (FR-10)

- [ ] Changer de thème (clair ↔ sombre, ou schéma de couleurs) fichier de merge ouvert : surlignages, pastilles et bande se redessinent avec les nouvelles couleurs.

## Performance et langue (NFR-5, NFR-8)

- [ ] Fichier de ~10 000 lignes : ouverture et défilement fluides.
- [ ] IDE en français : tous les textes du plugin sont en français ; en anglais : en anglais.
