# Spike P0 — API publique de la plateforme 252 pour le plan B

Vérifié sur les sources (tag `idea/252.23892.409`) et sur `lib/app-client.jar` (`javap`, marque `@ApiStatus.Internal` au niveau classe) ; preuves exécutables dans `PlatformApiSpikeTest`.

## Décision

**Le calcul à trois voies est une API publique : pas d'algorithme maison.** `ComparisonManager.getInstance().mergeLines(left, base, right, ComparisonPolicy, ProgressIndicator)` renvoie des `MergeLineFragment` (`getStartLine/getEndLine(ThreeSide)`), ce qu'utilise le viewer natif. Le plan B est faisable sans classe interne. Porte de décision : **franchie, on continue.**

## Inventaire

| Besoin | Classe(s) | Statut | Preuve / remarque |
|---|---|---|---|
| Zones à trois voies | `ComparisonManager.mergeLines`, `MergeLineFragment`, `ThreeSide`, `ComparisonPolicy` | public | Sur le dépôt de test : 3 conflits, 1 changement gauche seul (ajout), 1 droite seul (modifié + supprimé, adjacents donc fusionnés par la plateforme). |
| Type de zone (conflit, gauche, droite, identique) | calcul maison, trivial | — | Comparer les textes Left/Base/Right de chaque fragment (`isEquals` selon la politique). `MergeConflictType` est interne : non utilisé. |
| Requête et contenus | `TextMergeRequest`, `MergeRequest`, `DiffContent`, `DocumentContent`, `MergeContext` | public | `getContents()` (Left, Base-Result, Right), `getOutputContent().getDocument()` modifiable, `applyResult(MergeResult)` appelle le callback. |
| Éditeurs | `EditorFactory.createEditor(document, project)` | public | Éditeur modifiable sur le document Result ; Left/Right en lecture seule (`createViewer`). |
| Undo | `UndoManager.undo(FileEditor)` avec `TextEditorProvider.getTextEditor(editor)` | public | Édition en `WriteCommandAction` puis undo : texte restauré. Avec `undo(null)` en test : « files already changed » (pas de FileEditor) : toujours passer un `FileEditor` ou documenter la référence de document. |
| Surlignage, marges | `MarkupModel`/`RangeHighlighter`, `GutterIconRenderer`, `DiffColors`, `TextDiffType` | public | `DiffDrawUtil` est interne : on peint nos propres highlighters avec les clés `DiffColors`. |
| Scroll | `VisibleAreaListener`, `ScrollingModel` | public | `SyncScrollSupport` (classe publique) existe mais son usage interne n'est pas nécessaire : on écrit notre mapping de lignes (P4). |
| Résolution | `MergeContext.finishMerge(MergeResult)` | public | Appelé par le viewer, pas par la requête. |

## Réserves

- Vérification au niveau classe uniquement ; une méthode peut être interne dans une classe publique. À contrôler à l'usage (le test d'isolation de NFR-6 sera étendu aux nouvelles classes autorisées).
- Les fragments adjacents sont fusionnés par la plateforme : notre numérotation (P1) suit les fragments de la plateforme, pas les méthodes.
- `ThreeSide.BASE` désigne l'éditeur du milieu (Result) dans les `MergeLineFragment` ; au démarrage, le Result vaut la base.

## Suite

P1 (modèle pur) peut démarrer sur `mergeLines` + les trois textes.
