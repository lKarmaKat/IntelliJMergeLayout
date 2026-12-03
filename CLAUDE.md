# CLAUDE.md — Plugin IntelliJ « Merge Layout »

Ce fichier guide Claude Code sur ce dépôt. **Source de vérité fonctionnelle : `docs/SPEC.md`.** En cas de contradiction, la spec gagne ; on la corrige par commit dédié, jamais en silence.

## 1. But

Plugin IntelliJ qui affiche l'outil de merge Git façon VS Code : Left et Right côte à côte en haut, Result en bas, avec liaison claire conflit ↔ code (voir spec §1, §5, §7).

## 2. Comment l'implémentation sera faite (plan B, décidé le 2026-12-03)

Le spike S1 a montré que le « hack » du viewer natif est faisable, mais il dépend de classes `@ApiStatus.Internal`. L'utilisateur a choisi le **plan B : un outil de merge propre au plugin**, sans réarranger le viewer natif. Le code du hack reste archivé sur la branche `slice/S1-spike-adaptateur`.

1. **Accroche** : un `MergeTool` (API publique, `order="first"`) prend en charge les `TextMergeRequest`. Git, le `MergeProvider`, Apply et Cancel restent ceux de la plateforme (`MergeContext.finishMerge`, `MergeRequest.applyResult`).
2. **Repli permanent** : si notre outil échoue (création ou exécution), on délègue au prochain outil de `DiffManagerEx.getMergeTools()` (le merge natif) + log + notification discrète (FR-12). En réglage « Columns », on délègue directement au natif sans rien recréer.
3. **Modèle** (`model/`, logique pure, sans Swing) : zones de changement et de conflit calculées à partir des trois contenus, états (ouvert/résolu/ignoré), numérotation stable, opérations accept/ignore/reset exprimées en éditions du document Result. Testé intensivement en unitaire.
4. **Viewer** (`viewer/`) : trois éditeurs empilés (Left | Right en haut, Result en bas) créés par nos soins sur les documents de la requête ; surlignage, marges, scroll, navigation, undo.
5. **Couche UI** (`ui/`) : pastilles numérotées, barre de conflits, bande de liaison, provenance, réglages.
6. **Classes internes** : le plan B vise zéro classe interne. Si une API utile n'est qu'interne, elle n'est utilisée que dans `platform/` (adaptateur), après décision consignée dans `docs/QUESTIONS.md`.
7. **Porte de décision** après le spike P0 : si le calcul des conflits à trois voies ne peut pas s'appuyer sur une API stable et que l'algorithme maison est trop coûteux, on s'arrête et on consulte l'utilisateur.

Pile (spec §12) : Java, JDK 21, cible IntelliJ IDEA 2025.2 (Ubuntu), Gradle + plugin « IntelliJ Platform » 2.x. Les noms de classes IntelliJ de la spec sont non vérifiés : **lire les sources de la plateforme cible avant de coder contre elles** (sources au tag `idea/252.23892.409` de `JetBrains/intellij-community`).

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
- Affiner les slices (S0, S1 terminées ; P0…P9 du plan B) de la spec §13 dans `docs/slices/Sx-nom.md` : objectif, exigences couvertes, critères d'acceptation vérifiables, hors périmètre, risques.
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
| Spikes (S1, P0), adaptateur de la plateforme, scroll, décisions d'architecture, revues de slice, désaccords après 2 tours | `opus` |
| Revue de tâche courante | `sonnet` (opus si la tâche touche l'adaptateur ou le threading) |

Le modèle est inscrit dans chaque tâche en phase 1 ; on peut monter d'un cran après deux échecs de la même tâche, jamais descendre en cours de tâche.

## 6. Git

- Branche par slice `slice/Sx-nom` ou `slice/Px-nom`, jamais de commit direct sur la branche principale.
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

### Maquettes

Chaque fois que l'utilisateur demande une maquette, la proposer **dans les deux thèmes, clair et sombre**, côte à côte (page HTML dans `docs/design/`, ouverte dans le navigateur).

## 9. Ne pas faire

- Ne pas toucher à la logique Git ni au calcul des conflits d'IntelliJ.
- Ne pas utiliser le vert pour « résolu » (il signifie « ajouté »).
- Ne pas empêcher la résolution d'un conflit si le plugin échoue.
- Ne pas poser une question déjà tranchée dans la spec ou `docs/QUESTIONS.md`.
