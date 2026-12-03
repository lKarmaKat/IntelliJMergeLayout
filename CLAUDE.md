# CLAUDE.md — Plugin IntelliJ « Merge Layout »

Ce fichier guide Claude Code sur ce dépôt. **Source de vérité fonctionnelle : `docs/SPEC.md`.** En cas de contradiction, la spec gagne ; on la corrige par commit dédié, jamais en silence.

## 1. But

Plugin IntelliJ qui affiche l'outil de merge Git façon VS Code : Left et Right côte à côte en haut, Result en bas, avec liaison claire conflit ↔ code (voir spec §1, §5, §7).

## 2. Comment l'implémentation sera faite

1. **Accroche** : un `MergeTool` (`order="first"`) crée le viewer de merge natif à trois volets puis le réarrange. (`DiffExtension` n'est pas appelé pour le merge : voir `docs/spike-S1.md`.)
2. **Adaptateur unique** (`platform/MergeViewerAdapter`, nom provisoire) : seule classe autorisée à toucher aux classes internes de la plateforme. Il retrouve les trois éditeurs et leurs panneaux, et expose une API stable au reste du plugin (`leftEditor`, `resultEditor`, `rightEditor`, `conflicts`, `accept(conflict, side)`…).
3. **Layout** : les trois éditeurs d'origine sont déplacés dans un splitter vertical (haut = splitter horizontal Left | Right, bas = Result). On réutilise les éditeurs natifs pour garder couleurs, icônes de marge, navigation et Apply.
4. **Couche UI du plugin** (hors adaptateur) : pastilles numérotées, barre de conflits, bande de liaison, marqueurs de provenance, réglages. Elle ne dépend que de l'API de l'adaptateur.
5. **Repli** : toute exception pendant l'étape 3 → vue native intacte + log + notification discrète (FR-12). Jamais d'état à moitié réarrangé : on construit d'abord, on remplace ensuite, ou on annule tout.
6. **Porte de décision** après la slice S1 : si le hack n'est pas viable (ribbons/scroll impossibles à neutraliser proprement), on s'arrête et on soumet le plan B (`MergeTool` complet) à l'utilisateur.

Pile (spec §12) : Java, JDK 21, cible IntelliJ IDEA 2025.2 (Ubuntu), Gradle + plugin « IntelliJ Platform » 2.x. Les noms de classes IntelliJ de la spec sont non vérifiés : **lire les sources de la plateforme cible avant de coder contre elles**.

## 3. Règles de code

- Tout Swing/éditeur sur l'EDT ; rien de bloquant (NFR-2).
- Tout listener ou composant ajouté est rattaché à un `Disposable` du viewer (NFR-3).
- Couleurs : toujours via `EditorColorsScheme`/`JBColor`/clés de diff ; aucune couleur codée en dur (FR-10).
- Chaînes UI dans un resource bundle (NFR-8). Pas de télémétrie.
- Code et commits en anglais ; docs en français. Petits commits, un sujet par commit.
- Les `@ApiStatus.Internal`/classes internes n'apparaissent **que** dans l'adaptateur (NFR-6).

## 4. Méthode de travail (pipeline)

### Phase 0 — Cadrage
Lire `docs/SPEC.md`. Répondre aux questions bloquantes Q1–Q4 en les posant à l'utilisateur. Sans réponse : ne pas bloquer ; utiliser l'hypothèse par défaut, la consigner dans `docs/QUESTIONS.md` et continuer, sauf Q4 (sans dépôt distant, commits locaux seulement, aucun push).

### Phase 1 — Slices et tâches
- Affiner les slices S0…S9 de la spec §13 dans `docs/slices/Sx-nom.md` : objectif, exigences couvertes, critères d'acceptation vérifiables, hors périmètre, risques.
- Découper chaque slice en tâches de moins d'une demi-journée dans `docs/tasks/Sx.md` (liste cochable : id `Sx-n`, titre, fichiers visés, critères, modèle assigné, dépendances).
- Valider le découpage avec l'utilisateur avant de coder (une seule fois).

### Phase 2 — Boucle implémentation / revue (par tâche)
1. L'agent **implementer** prend une tâche, travaille sur la branche `slice/Sx-nom`, écrit code + tests, lance `./gradlew test` (et `buildPlugin` quand pertinent).
2. Commit(s) conventionnels (`feat:`, `fix:`, `test:`, `docs:`, `refactor:`), puis **push** de la branche après chaque tâche terminée et verte.
3. L'agent **reviewer** relit le diff de la tâche contre la spec (exigences citées), les règles §3 et les critères d'acceptation. Il ne modifie jamais le code ; il écrit ses retours dans `docs/reviews/Sx-n.md` (sévérité : bloquant / important / mineur, avec fichier:ligne et correction proposée) et rend un verdict `APPROUVÉ` ou `CHANGEMENTS DEMANDÉS`.
4. Si changements demandés : renvoi à l'implementer, qui corrige tout le bloquant et l'important (le mineur au choix, justifié), commit `fix: review S-x-n`, push, nouvelle revue limitée aux points soulevés. **Maximum 3 tours** ; au-delà, on consigne le désaccord dans `docs/QUESTIONS.md` et on passe à la suite.
5. Tâche cochée seulement quand le verdict est `APPROUVÉ` et les tests verts.

### Phase 3 — Fin de slice
Revue de slice par le reviewer (cohérence d'ensemble, régressions, spec), PR draft vers la branche principale, puis passage à la slice suivante. **Aucun merge sur la branche principale sans l'utilisateur.**

### Phase 4 — Validation finale et questions
Quand toutes les slices sont validées : récapitulatif (exigences couvertes/non couvertes), checklist de validation visuelle manuelle (`./gradlew runIde` sur le dépôt de test + captures par l'utilisateur), puis **revue ensemble de `docs/QUESTIONS.md`** avec l'utilisateur.

## 5. Choix des modèles

| Type de tâche | Modèle |
|---|---|
| Scripts mécaniques, échafaudage, renommages, docs, i18n, mises en forme | `haiku` |
| Implémentation standard, tests, UI Swing, logique des conflits | `sonnet` |
| Spike S1, adaptateur de la plateforme, scroll/ribbons, décisions d'architecture, revues de slice, désaccords après 2 tours | `opus` |
| Revue de tâche courante | `sonnet` (opus si la tâche touche l'adaptateur ou le threading) |

Le modèle est inscrit dans chaque tâche en phase 1 ; on peut monter d'un cran après deux échecs de la même tâche, jamais descendre en cours de tâche.

## 6. Git

- Branche par slice `slice/Sx-nom`, jamais de commit direct sur la branche principale.
- Commit après chaque tâche (et à chaque étape verte importante), push immédiat.
- Pas de `--force`, pas de réécriture d'historique publié.
- Pas de secrets ni fichiers générés (`build/`, `.gradle/`, `.idea/`) dans le dépôt.

## 7. Économie de tokens

- Lire la tâche et les fichiers visés, pas tout le dépôt ; chercher avant de lire.
- L'implementer reçoit : sa tâche, les exigences citées, les retours de revue. Le reviewer reçoit : le diff, la tâche, les exigences citées.
- Résumés courts dans `docs/` plutôt que de longues discussions ; ne pas recopier le code dans les revues.
- Sorties Gradle : filtrer (`--quiet`, dernières lignes, échecs seulement).

## 8. Test et validation

- Logique pure (fenêtre de contexte, nommage, état des conflits) : tests unitaires.
- Extension : tests plateforme (`BasePlatformTestCase`) quand possible.
- Rendu : un agent ne voit pas l'interface. Le dépôt de test se génère via `scripts/make-test-repo.sh` (trois conflits sur `AidCalculator.java` + changements bleu/vert/gris) ; la vérification visuelle est faite par l'utilisateur et listée dans la checklist de la phase 4.

## 9. Ne pas faire

- Ne pas toucher à la logique Git ni au calcul des conflits d'IntelliJ.
- Ne pas utiliser le vert pour « résolu » (il signifie « ajouté »).
- Ne pas empêcher la résolution d'un conflit si le plugin échoue.
- Ne pas poser une question déjà tranchée dans la spec ou `docs/QUESTIONS.md`.
