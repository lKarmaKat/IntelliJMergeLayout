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
