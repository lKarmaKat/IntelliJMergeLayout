# Plan : aligner la barre d'outils sur celle du merge natif

Source : `MergeThreesideViewer.createToolbarActions()` et classes voisines, IntelliJ tag `idea/252.23892.409`
(`platform/diff-impl/src/com/intellij/diff/merge/` et `tools/`). Le contenu exact du menu engrenage
(`SetEditorSettingsAction`) n'a pas pu être relu dans les sources : à confirmer avant de le coder.

## 1. Ce que fait la barre native, dans l'ordre

| # | Élément (capture) | Action native | Effet | Chez nous |
|---|---|---|---|---|
| 1 | Flèches haut/bas | Différence précédente / suivante | Va au changement voisin (conflits et non-conflits) | **Déjà là** |
| 2 | Icône « comparer » (menu, masqué si étroit) | Groupe `Compare Contents` : Left↔Result, Result↔Right, Left↔Right, et « avec la base » ×3 | Ouvre une fenêtre de diff classique entre deux des trois versions | Absent |
| 3 | « Apply non-conflicting changes : » `>>` `<<` | `ApplyNonConflictsAction` Left / All / Right | Applique d'un coup les changements sans conflit venant de la gauche, de la droite, ou de tous | **Déjà là** : menu Left / All / Right, mais replié dans une icône (le natif affiche les boutons à plat) |
| 4 | Baguette | `MagicResolvedConflictsAction` | Résout les conflits « simples » automatiquement | **Déjà là** |
| 5 | « Do not ignore » | Politique d'ignorance : Do not ignore / Trim whitespaces / Ignore whitespaces | Change le calcul des différences (les écarts d'espaces cessent d'être des changements) | Absent |
| 6 | « Highlight words » | Politique de surlignage : By line / By word | Ajoute le surlignage des mots modifiés à l'intérieur d'une ligne | Absent |
| 7 | Icône « collapse unchanged » | `ToggleExpandByDefaultAction` | Plie ou déplie par défaut le code inchangé | **Équivalent** : notre mode ciblé + « tout afficher » |
| 8 | Icône « synchronize scrolling » | `MyToggleAutoScrollAction` | Active ou coupe le défilement synchronisé des panneaux | Absent (la synchro est toujours active) |
| 9 | Engrenage | `SetEditorSettingsAction` | Réglages d'éditeur propres au diff (espaces visibles, numéros de ligne, retour à la ligne…) | **Conflit** : notre engrenage est le menu de disposition |
| 10 | `Diff.Conflicts.Additional.Actions` | Groupe vide, extensible par des plugins | Rien | Sans objet |
| 11 | « 1 change. 12 conflicts. » | Statut | Compteurs | **Déjà là** |

Menu contextuel des éditeurs (clic droit), natif : Accept/Resolve/Ignore sélection gauche/droite, Reset. Chez nous : flèches de marge et pastilles (hors périmètre ici).

## 2. Plan proposé (du plus simple au plus risqué)

1. **Apply non-conflicting en boutons à plat** (option) : déjà fonctionnel en menu ; seul l'affichage diffère. À ne faire que si vous le voulez.
2. **Bascule « synchroniser le défilement »**. `ScrollSynchronizer.setActive` existe déjà (utilisé par le mode ciblé). Persister dans les réglages. Faible risque.
3. **Surlignage « par mot »** (`Highlight words`). Calcul intra-ligne avec l'API publique `ComparisonManager.compareWords`, rendu comme calque supplémentaire dans `MergeDecorator`. Défaut : *By word* comme le natif. Risque moyen (couleurs via les clés de diff, performance sur gros fichiers).
4. **Politique d'ignorance** (`Do not ignore` / Trim / Ignore whitespaces). Passer la `ComparisonPolicy` à `ThreeWayDiffer` et recalculer. Attention : recalcul pendant que des conflits sont résolus. Proposition : rediff seulement si rien n'est encore résolu, sinon avertir. Risque moyen à élevé (touche au cœur du modèle).
5. **Menu « comparer les contenus »**. Ouvrir `DiffManager.showDiff` sur deux des trois contenus. Risque faible, utilité réelle. Réutilise les contenus de la requête.
6. **Engrenage d'éditeur** : renommer notre engrenage actuel (disposition) pour libérer l'icône, puis un engrenage « éditeur » reprenant les réglages natifs (à relire dans les sources d'abord). Risque faible, valeur moindre.

## 3. Décisions à prendre

- Où placer ces éléments : la barre est déjà dense (8 actions + pastilles). Proposition : regrouper nos réglages propres (disposition, ciblé, tout afficher, style des pastilles) dans un menu unique, et laisser dans la barre les éléments qui ressemblent au natif.
- Faut-il tout reprendre, ou seulement les points 1 à 3 pour commencer ?
- Les choix (ignorance, surlignage, synchro) sont-ils partagés avec l'outil natif (mêmes réglages IDE) ou propres au plugin ? Les partager évite de les redéfinir, mais utilise `TextDiffSettings` (API à vérifier comme publique).
- Maquette claire + sombre à valider avant d'écrire du code (règle du dépôt).

## 4. État d'avancement (2026-12-04)

Implémenté sur `slice/P9-finitions` (maquette validée : `docs/design/toolbar.html`), tests verts, `verifyPlugin` compatible :

- Barre dans l'ordre du natif : flèches, menu « Comparer les contenus » (6 paires, fenêtre de diff de la plateforme), « Apply non-conflicting changes : » en boutons à plat (Left / All / Right), baguette (icône `MagicResolveToolbar`), « Do not ignore » (3 choix), « Highlight words » (par ligne / par mot), bascule « plier » (= mode ciblé), « synchroniser le défilement », engrenage d'éditeur (espaces, numéros de ligne, guides d'indentation, retour à la ligne), puis menu **Merge Layout ▾** (disposition de la prochaine fusion, tout afficher, style des pastilles).
- Tous les réglages sont propres au plugin (`MergeLayoutSettings`, fichier `mergeLayout.xml`), jamais ceux du diff natif.
- « Highlight words » : surlignage des mots qui diffèrent de la base, dans Left et Right (`ComparisonManager.compareWords`, couleurs du schéma, translucide).
- « Do not ignore » : recalcule le diff. Si le Résultat a été modifié, une confirmation prévient qu'il revient à la version de base. Une différence réduite à des espaces n'est plus un changement quand on les ignore.
- Dépôt de test : `bash scripts/make-features-repo.sh` crée `build/features-repo` (conflits de mots, sans conflit gauche / droite, espaces seuls, nom très long, multi-lignes, insertion, bourrage de 14 lignes entre sections).

Limites connues : le menu de l'engrenage d'éditeur reprend quatre réglages, pas toute la liste native (non relue dans les sources) ; le menu clic droit natif n'est pas repris.
