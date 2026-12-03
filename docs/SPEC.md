# Spec — Plugin IntelliJ « Merge Layout » (nom provisoire)

- Statut : brouillon v0.1, à valider par KarmaKat
- Date : 2026-12-02
- Source : discussion de conception du 2026-12-01 (recherche, maquettes, retours)
- Convention : les exigences ont un identifiant stable (FR-xx, NFR-xx). Les slices, tâches et revues s'y réfèrent.
- Les noms de classes IntelliJ cités viennent de la connaissance de la plateforme, pas des sources de la version cible : **à vérifier dans le spike (S1) avant de s'y fier**.

## 1. Contexte et objectif

L'outil de résolution de conflits Git d'IntelliJ (dialogue « Merge Revisions ») affiche trois colonnes : version de gauche, Result au centre, version de droite. VS Code affiche à la place deux volets côte à côte en haut (Theirs / Yours) et le Result en bas.

Objectif : un plugin IntelliJ qui permet d'afficher le merge façon VS Code (deux volets en haut, Result en bas), tout en rendant **évident quel conflit correspond à quel bout de code**, ce que l'empilement rend plus difficile qu'en colonnes.

## 2. Constat sur l'existant

- L'outil natif a une disposition figée en trois colonnes. La documentation JetBrains (2026.1 et 2026.2) ne mentionne aucune option de layout.
- Aucun plugin IntelliJ qui change cette disposition n'a été trouvé (recherche web ; le Marketplace JetBrains n'a pas pu être interrogé directement, donc un plugin confidentiel reste possible).
- Il existe en revanche des extensions VS Code qui imitent l'outil JetBrains (Merge Studio, MergeForge, Merge Easy…) : le besoin inverse est connu.
- Contournement sans plugin : utiliser VS Code comme outil de merge externe (Settings | Tools | Diff & Merge | External Diff Tools, ou `git mergetool`). Hors périmètre de ce projet.

## 3. Fonctionnement de l'outil de merge IntelliJ (référence)

1. En cas de conflit (merge, rebase, cherry-pick, stash pop), Git écrit les marqueurs `<<<<<<<` dans le fichier **et** stocke trois versions dans l'index : stage 1 = base (ancêtre commun), stage 2 = « ours », stage 3 = « theirs » (`git ls-files -u`, `git show :1:chemin`, `:2:`, `:3:`).
2. IntelliJ affiche la boîte « Files Merged with Conflicts » (boutons Accept Yours / Accept Theirs / Merge). On peut aussi double-cliquer le fichier dans le nœud « Merge Conflicts » des changements locaux, ou passer par Git | Resolve Conflicts.
3. Le plugin Git (`git4idea`) fournit un `MergeProvider` qui charge les trois versions et les remet à la plateforme (original / courant / dernier). **Les marqueurs écrits dans le fichier sont ignorés.** En rebase, Git inverse ours/theirs et IntelliJ compense pour que la gauche reste la version de l'utilisateur.
4. La plateforme construit une requête de merge (trois contenus + libellés « Changes from <branche> ») et l'ouvre dans l'outil de merge (viewer à trois volets).
5. Le moteur de diff d'IntelliJ compare base↔gauche et base↔droite (lignes, puis mots), puis fusionne les deux listes : changement d'un seul côté = changement sans conflit (bleu modifié, vert ajouté, gris supprimé) ; les deux côtés sur la même zone avec des résultats différents = conflit (rouge) ; même changement des deux côtés = résolu automatiquement.
6. Le volet Result démarre comme la base ; accept/ignore modifient son texte. **Apply** écrit le Result dans le fichier et le provider Git marque le fichier résolu (équivalent d'un `git add`). Le commit de merge reste à faire.

Conséquence : tout le travail de données (récupération des versions, calcul des conflits) est fait avant le plugin. Le plugin ne touche pas à Git : il modifie uniquement l'affichage du viewer.

## 4. Approche technique

### Décision (révisée le 2026-12-03 : plan B retenu)
Le plan initial, un « hack » du viewer natif (réarranger ses composants Swing), a été exploré par le spike S1 (`docs/spike-S1.md`) : il est faisable mais repose sur des classes `@ApiStatus.Internal` (`TextMergeViewer`, `MergeThreesideViewer`). **L'utilisateur a choisi le plan B** : un `MergeTool` propre au plugin (point d'extension public `com.intellij.diff.merge.MergeTool`, `order="first"`) qui prend en charge les `TextMergeRequest`, crée ses propres éditeurs sur les documents de la requête, calcule les zones de conflit, et dispose Left et Right côte à côte en haut, Result en bas. Le code du hack est archivé sur `slice/S1-spike-adaptateur`.

Note de correction : la spec initiale prévoyait une `DiffExtension` ; `DiffExtension.onViewerCreated` n'est appelé que par `DiffRequestProcessor`, jamais pour le merge.

Principes :
- Repli permanent : en cas d'échec, ou si le réglage est « Columns », on délègue au merge natif (`DiffManagerEx.getMergeTools()`).
- Aucune classe interne si possible ; sinon isolée dans une classe adaptateur unique (NFR-6).
- Apply/Cancel via `MergeContext.finishMerge` ; la logique Git et le `MergeProvider` ne sont pas touchés.
- Périmètre v1 : layout empilé, numérotation, barre de conflits, conflit ciblé, provenance. Les actions du bandeau natif (« Apply non-conflicting changes », « Resolve automatically ») viennent ensuite (tranche P8).

### Difficultés
- Calcul des conflits à trois voies : API publique à vérifier (spike P0), sinon algorithme maison.
- Scroll synchronisé, surlignage, marges, undo : à réimplémenter.
- Reproduire fidèlement les libellés et couleurs natifs (FR-10, FR-11).

### Estimation
Plan B : plusieurs semaines ; à resserrer après le spike P0.

## 5. Exigences fonctionnelles

Priorités proposées : MUST / SHOULD / COULD.

| ID | Exigence | Prio |
|---|---|---|
| FR-1 | Layout empilé : Left et Right côte à côte en haut, Result en dessous, dans le dialogue Merge Revisions. | MUST |
| FR-2 | Bascule Columns / Stacked via le menu engrenage de la barre d'outils et un réglage dans Settings, mémorisée. | MUST |
| FR-3 | Séparateur vertical redimensionnable, ratio mémorisé. | SHOULD |
| FR-4 | Dans les volets du haut, icônes de marge sur la première ligne d'un conflit ouvert : Ignore (X) et Accept (double chevron vers le bas, vers le Result). Menu contextuel natif conservé (Accept Left/Right Side, Resolve using…, Ignore…). | MUST |
| FR-5 | Numérotation des conflits : pastille numérotée, **uniquement pour les conflits ouverts**, dans la marge des trois volets. Le numéro reste stable quand un autre conflit est résolu. Les changements sans conflit n'ont pas de numéro. | MUST |
| FR-6 | Barre de conflits : une puce par conflit ouvert (numéro, nom du contexte — méthode/symbole si disponible, sinon plage de lignes —, plage de lignes). Clic = sélection. Boutons Accept Left / Accept Right pour le conflit sélectionné, et Reset. Après un Accept, la sélection passe au conflit ouvert suivant. | SHOULD |
| FR-7 | Deux modes d'affichage des volets du haut : **Fichier complet** (maquette F) et **Conflit ciblé** (maquette E : seul le conflit sélectionné avec ~6 lignes de contexte au-dessus, collé en bas ; le Result défile pour que le conflit soit directement sous la bande). Ordre de réalisation : fichier complet d'abord. | SHOULD |
| FR-8 | Bande de liaison entre le haut et le Result (mode ciblé), couleur « conflit » du schéma IntelliJ, avec pastille (numéro, nom, plage de lignes dans le Result). Grisée quand le conflit est résolu. | SHOULD |
| FR-9 | Provenance : après résolution, marqueur `»` (vient de Left) ou `«` (vient de Right) dans la marge du Result, sur la première ligne du bloc résolu. | SHOULD |
| FR-10 | Couleurs : celles du schéma de couleurs/diff d'IntelliJ (bleu modifié, vert ajouté, gris supprimé, rouge conflit), jamais codées en dur ; thèmes clair et sombre. | MUST |
| FR-11 | Libellés natifs conservés : « Changes from <branche> », « Show Details », « Result », compteur « N changes. M conflicts. ». | MUST |
| FR-12 | Repli : si le layout ne peut pas être appliqué (API changée, composant introuvable), la vue native reste intacte, un message est journalisé et une notification discrète est affichée. Le plugin ne doit jamais empêcher de résoudre un conflit. | MUST |
| FR-13 | Un conflit résolu n'est plus un conflit : il disparaît de la barre et perd son numéro, mais son texte reste dans le Result. **Le vert ne signifie jamais « résolu »** (il est réservé à « ajouté »). | MUST |

## 6. Exigences non fonctionnelles

- NFR-1 Compatibilité : version cible = celle de l'utilisateur (à fournir, voir Q1) ; plage `since-build`/`until-build` explicite ; test sur la version minimale et la plus récente supportées.
- NFR-2 Threading : toute opération Swing/éditeur sur l'EDT ; aucun appel bloquant.
- NFR-3 Cycle de vie : listeners et composants rattachés à un `Disposable` du viewer ; rien ne fuit à la fermeture du dialogue.
- NFR-4 Robustesse : try/catch autour de toute intervention sur le viewer (voir FR-12).
- NFR-5 Performance : aucun ralentissement perceptible à l'ouverture sur un fichier de 10 000 lignes.
- NFR-6 Isolation : une seule classe adaptateur pour tout accès aux classes internes de la plateforme.
- NFR-7 Accessibilité : contrôles réels (boutons) avec libellé accessible ; contraste suffisant en clair et sombre.
- NFR-8 i18n : chaînes dans un resource bundle (anglais par défaut, français optionnel).
- NFR-9 Pas de télémétrie.

## 7. Design (maquettes)

- Les maquettes sont dans un canvas privé : artefact « Merge IntelliJ : variantes de layout » (identifiant `bab6ae9f-9801-407c-b733-1ec508493d21`, accès réservé à KarmaKat). **Les captures de référence et les maquettes retenues (E, F, clair et sombre) sont à déposer dans `docs/design/` du dépôt.**
- Variantes explorées : A (haut/bas façon VS Code), B (avec volet Base), C (conflit ciblé), D (inline avec actions au-dessus), E (conflit sélectionné relié à son code), F (numéros, provenance, menu contextuel). **Retenues : A + E + F.** A–D utilisent l'ancien look (noms Theirs/Yours) et sont obsolètes.
- Règles visuelles retenues :
  1. Palette strictement IntelliJ ; le rouge = conflit, rien d'autre. Pas de couleur « côté » (le bleu signifie déjà « modifié »).
  2. Les côtés s'identifient par leur position et leur libellé « Changes from <branche> », pas par une couleur.
  3. Pastilles de numéro neutres (inverse du texte), pour ne pas entrer en conflit avec la palette.
  4. Dans les volets du haut, l'icône d'acceptation est un double chevron vers le bas (le Result est en dessous).
  5. La barre de conflits ne liste que les conflits ouverts.
  6. Chaque volet garde sa propre numérotation de lignes (elles diffèrent d'un volet à l'autre quand des lignes sont ajoutées/supprimées) : c'est la raison d'être des pastilles.
- Éléments natifs à conserver fidèlement : barre d'outils (flèches précédent/suivant, « Apply non-conflicting changes: Left / All / Right », baguette « Resolve automatically », engrenage), boutons du bas (Accept Left, Accept Right, Cancel, Apply), icônes de marge et infobulles.

## 8. Idées d'amélioration (backlog, hors v1 sauf mention)

| ID | Idée | Difficulté |
|---|---|---|
| FR-20 | « Show Base » : superposer la version d'origine dans le conflit sélectionné (équivalent diff3). | faible |
| FR-21 | Résumé du conflit dans la bande (« Left : signature modifiée / Right : ajout de setScale »), calculé depuis le diff mot à mot, sans IA. | faible |
| FR-22 | Auto-résolution visible des conflits triviaux (imports, espacement, reformatage) avec résolution en un clic. | moyenne |
| FR-23 | « Accept Both » avec ordre (gauche puis droite, ou l'inverse). | faible |
| FR-24 | Au survol d'un volet : commit, auteur et message à l'origine du changement. | moyenne |
| FR-25 | Contrôle post-résolution : remonter les erreurs d'inspection du Result (ex. identifiant disparu) dans la liste des conflits avant Apply. | élevée |
| FR-26 | `git rerere` : « déjà résolu ainsi auparavant » avec rejeu en un clic. | élevée |
| FR-27 | Confort : raccourcis de navigation entre conflits, mini-plan du fichier avec conflits numérotés, bascule dans l'engrenage. | faible |

Les plus faciles à ajouter à la maquette E : FR-20, FR-21, FR-23.

## 9. Rappels Git (information, pas d'exigence)

- Algorithme de diff : Myers par défaut ; `diff.algorithm` = `minimal`, `patience` ou `histogram` (ces deux derniers sont souvent plus lisibles sur du code). Change le découpage des différences, pas le résultat du merge.
- `merge.conflictStyle` : `merge` (défaut, deux côtés), `diff3` (ajoute la base entre `|||||||` et `=======`), `zdiff3` (Git 2.35+, comme diff3 sans les lignes communes aux bords du conflit).
- Stratégie de merge par défaut : `ort` (depuis Git 2.34, remplace `recursive`).
- Ces réglages agissent sur les marqueurs du fichier, **ignorés** par l'outil d'IntelliJ, qui part des stages 1/2/3 et fait son propre diff (déjà un « diff3 » de fait).

## 10. Hors périmètre

- Remplacer le moteur de merge, la logique Git ou l'algorithme de diff d'IntelliJ.
- Outil de merge externe (VS Code) : mentionné comme contournement seulement.
- Variantes A–D comme livrables.
- Autres IDE JetBrains que ceux couvrant la plateforme IntelliJ ciblée (à confirmer : Rider, WebStorm… sont a priori compatibles si le plugin n'utilise que la plateforme).

## 11. Questions ouvertes

**Bloquantes (à poser avant de commencer) :**
- Q1. Quelle version et quelle édition d'IntelliJ (Community / Ultimate, numéro, OS) ? Détermine la plateforme cible et l'API interne du viewer.
- Q2. Kotlin ou Java ? **Tranchée (2026-12-02) : Java.**
- Q3. Nom du plugin, identifiant (`pluginId`), vendeur, groupe/package.
- Q4. Dépôt distant pour les push (URL, branche par défaut), et autorisation de push régulier sur des branches de travail.

**Non bloquantes (hypothèse consignée dans `docs/QUESTIONS.md`, à revoir à la fin) :**
- Q5. Layout par défaut : colonnes (natif) ou empilé ? Hypothèse : colonnes tant que le réglage n'est pas activé.
- Q6. Mode d'affichage par défaut une fois empilé : fichier complet (F) ou conflit ciblé (E) ? Hypothèse : fichier complet.
- Q7. Stratégie de PR : une PR par slice (draft) ? Hypothèse : oui.
- Q8. Distribution : JetBrains Marketplace, dépôt privé, ou usage personnel ? Licence ?
- Q9. Langue des textes de l'interface : anglais seulement, ou anglais + français ?
- Q10. Mettre à jour ou retirer les maquettes obsolètes A–D ?

## 12. Hypothèses par défaut (modifiables)

- Java, JDK 21, Gradle avec le plugin Gradle « IntelliJ Platform » (version 2.x). Langage tranché par l'utilisateur (Q2) ; reste à confirmer : Gradle/plugin 2.x.
- Cible : IntelliJ IDEA 2025.2 (build 252) sous Ubuntu ; `since-build` = 252 (voir `docs/QUESTIONS.md`, Q1).
- Code, identifiants et messages de commit en anglais ; documentation et échanges avec l'utilisateur en français.
- Tests : tests unitaires pour la logique pure (calcul de la fenêtre de contexte, nommage, état des conflits) ; tests plateforme (`BasePlatformTestCase`) pour l'extension ; **validation visuelle manuelle par l'utilisateur** (`./gradlew runIde` + captures), car un agent ne voit pas l'interface graphique.
- Dépôt de test : un script génère un dépôt Git avec trois conflits dans un fichier `AidCalculator.java` (un changement bleu, un vert, un gris en plus), reprenant l'exemple des maquettes.

## 13. Découpage en slices (plan B)

| Slice | Contenu | Exigences |
|---|---|---|
| S0 | Échafaudage (terminée) | — |
| S1 | Spike du hack du viewer natif (terminée, archivée ; a prouvé la faisabilité du hack et corrigé l'accroche) | FR-12, NFR-4 |
| P0 | Spike API : inventaire de l'API publique (calcul à trois voies, éditeurs, undo), décision sur l'algorithme. Porte de décision. | NFR-6 |
| P1 | Modèle pur : zones, états, numérotation, accept/ignore/reset | FR-5, FR-13 |
| P2 | Viewer minimal : `MergeTool` propre, trois éditeurs empilés, Apply/Cancel, repli natif, réglage Columns → natif | FR-1, FR-2, FR-11, FR-12 |
| P3 | Surlignage, marges, icônes Ignore et chevron Accept | FR-4, FR-10 |
| P4 | Navigation, scroll Left↔Right, séparateurs mémorisés | FR-3 |
| P5 | Pastilles numérotées et barre de conflits | FR-5, FR-6 |
| P6 | Mode conflit ciblé et bande de liaison | FR-7, FR-8 |
| P7 | Provenance | FR-9 |
| P8 | Actions natives du bandeau (apply non-conflicting, resolve automatically), undo/redo complet | FR-11 |
| P9 | Finitions : accessibilité, i18n, performance, empaquetage | NFR-5, NFR-7, NFR-8 |
| P10+ | Backlog (section 8) | FR-20… |
