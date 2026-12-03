# Spike S1 — Constats sur la plateforme 2025.2 (build 252.23892.409)

Sources lues : dépôt `JetBrains/intellij-community`, tag `idea/252.23892.409` ; classes confirmées présentes dans `lib/app-client.jar` de l'IDE.

## S1-1 — Classes vérifiées

| Élément | Constat | Statut |
|---|---|---|
| `com.intellij.diff.DiffExtension` | Existe (`platform/diff-api`). **Appelé uniquement par `DiffRequestProcessor`** (ligne ~373). `MergeRequestProcessor` ne le référence pas, et aucune classe de `app-client.jar` ne l'utilise pour le merge. | **La spec est fausse** : pas d'accroche par `DiffExtension` pour le merge. |
| `com.intellij.diff.merge.MergeTool` | Interface **publique** (diff-api), EP `com.intellij.diff.merge.MergeTool` (`dynamic`). `MergeRequestProcessor.getFittedTool` prend le premier outil dont `canShow` est vrai. | Hook retenu, avec `order="first"`. |
| `TextMergeTool` | `@ApiStatus.Internal`. `createComponent` → `new TextMergeViewer(...)` si `request instanceof TextMergeRequest`. | Interne (adaptateur seulement). |
| `TextMergeViewer` | `@ApiStatus.Internal`, classe publique, `loadThreeSideViewer(...)` **protégée et redéfinissable**, `init()`, `getComponent()`. | Sous-classable dans l'adaptateur. |
| `MergeThreesideViewer` | `@ApiStatus.Internal`, `extends ThreesideTextDiffViewerEx`, constructeur public `(DiffContext, ContentDiffRequest, MergeContext, TextMergeRequest, TextMergeViewer)`. | Sous-classable dans l'adaptateur. |
| `ThreesideDiffViewer` | Champs protégés `myPanel` (SimpleDiffPanel), `myContentPanel` (`ThreesideContentPanel.Holders`), `myLoadingPanel`. | Accessibles via une sous-classe. |
| `ThreesideContentPanel` | `BorderLayout` ; centre = `ThreeDiffSplitter` (3 `DiffContentPanel` + 2 dividers). Les titres sont dans chaque `DiffContentPanel`. | Les `DiffContentPanel` se déplacent avec titre et éditeur. |
| Ribbons | Dessinés par les `Divider` du `ThreeDiffSplitter` (`setPainter`). | Sortis du layout dès qu'on retire le splitter : rien à neutraliser. |
| Scroll synchronisé | `ThreesideSyncScrollSupport` créé dans `installEditorListeners` à partir de `getSyncScrollable(Side)` (protégée). `isSyncScrollEnabled()` y lit le réglage global `TextDiffSettings.isEnableSyncScroll()`. | Redéfinir `getSyncScrollable` dans la sous-classe du viewer ; ne pas toucher au réglage global. |

## Conséquences sur la conception

1. Hook : `MergeTool` en premier, qui délègue au viewer natif (sous-classe interne dans l'adaptateur) puis réarrange dans `init()`.
2. Réarrangement : retrouver les trois `DiffContentPanel` (ancêtre direct sous le splitter de chaque éditeur), les déplacer dans un `JBSplitter` vertical (haut = `JBSplitter` Left | Right, bas = Result), puis remplacer le splitter dans `ThreesideContentPanel`. Annulation complète (parents et index d'origine mémorisés) en cas d'exception.
3. Le plugin reste sans dépendance sur d'autres plugins que Git4Idea.

## Résultats (S1-2 à S1-7)

Implémenté : `StackedMergeTool` (public API, `order="first"`), `platform/MergeViewerAdapter` (seule classe touchant aux internes : `TextMergeViewer`, `MergeThreesideViewer`), `ui/MergeLayoutNotifier` (notification de repli), `platform/SwingTreeDump` (diagnostic).

Vérifié par tests plateforme headless (`MergeViewerAdapterTest`, 6 tests verts) :
- `StackedMergeTool` est proposé avant le `TextMergeTool` natif (un `JupyterMergeTool` d'IDEA passe aussi avant ; il ne concerne que les notebooks).
- Hiérarchie obtenue : `ThreesideContentPanel` → `JBSplitter` (vertical) → [`JBSplitter` (horizontal) → Left, Right] et Result. Chaque côté garde son `DiffContentPanel` (titre, éditeur, gouttière). Le dump complet est écrit dans `build/spike-S1-hierarchy.txt` par le test.
- Repli, testé à quatre étapes (`create`, `before-move`, `after-top`, `after-swap`) avec `RuntimeException`, `AssertionError` et `LinkageError` : splitter natif restauré, notification unique, scroll synchronisé natif conservé. Si la création du viewer échoue, `StackedMergeTool` délègue à l'outil suivant de `DiffManagerEx.getMergeTools()` (le `TextMergeTool` natif n'est pas une extension : la plateforme l'ajoute après les extensions) ; le test `testCreationFailureFallsBackToTheNativeMergeTool` le vérifie. Limite : la comparaison de hiérarchie ne distingue pas une inversion Left/Right (mêmes classes).

### Verdict S1-7 : ribbons et scroll

- **Ribbons : neutralisés d'office.** Ils sont peints par les `Divider` du `ThreeDiffSplitter` natif ; une fois ce splitter retiré du `ThreesideContentPanel`, plus rien ne les dessine, sans toucher aux painters.
- **Scroll synchronisé : neutralisé proprement** pour ce viewer seulement, par redéfinition de `getSyncScrollable(Side)` dans la sous-classe du viewer (actif seulement quand le layout empilé est en place ; le réglage global de l'utilisateur n'est pas modifié).
- **Reste à faire en S2 :** synchronisation Left↔Right (écouteur de zone visible), et comportement de la navigation « conflit suivant » (`makeVisible` repose sur le support de scroll synchronisé, à vérifier visuellement).
- **Non vérifié par un agent :** le rendu réel (tailles, hauteurs de titres, redimensionnement, thèmes). À contrôler par l'utilisateur avec `./gradlew runIde` sur le dépôt de test.

## Rapport de viabilité (S1-8) — porte de décision

**Le hack est viable.** Aucune des difficultés listées en spec §4 ne nécessite le plan B. Écart majeur avec la spec : l'accroche est un `MergeTool`, pas une `DiffExtension`. Risque restant : classes `@ApiStatus.Internal` (`TextMergeViewer`, `MergeThreesideViewer`, champ protégé `myContentPanel`), avec `until-build` ouvert (choix Q1). Tout est isolé dans l'adaptateur ; un changement d'API interne se voit en général à la compilation, et à l'exécution deux replis protègent l'utilisateur : layout annulé (vue native conservée) et, si le viewer ne peut pas être créé, outil de merge natif.
