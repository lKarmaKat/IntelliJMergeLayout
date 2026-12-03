# S1 — Spike et adaptateur

## Objectif
Prouver (ou réfuter) que l'on peut réarranger le viewer de merge natif. Poser la classe adaptateur unique et le repli.

## Exigences couvertes
FR-12, NFR-3, NFR-4, NFR-6.

## Critères d'acceptation
- Un `MergeTool` enregistré en premier prend en charge les `TextMergeRequest` (et rien d'autre) et reconnaît le viewer de merge à trois volets. (Remplace la `DiffExtension` de la spec, inopérante pour le merge.)
- `platform/MergeViewerAdapter` retrouve les trois éditeurs, leurs panneaux/titres, la liste des conflits ; l'API publique de l'adaptateur n'expose aucun type interne.
- La hiérarchie Swing du viewer est journalisée (niveau debug) ; résultat consigné dans `docs/spike-S1.md` (classes réelles, versions, ce qui est atteignable).
- Preuve de faisabilité : les trois éditeurs sont déplacés dans un splitter vertical (haut = Left | Right, bas = Result) sur le dépôt de test, ou la raison de l'échec est documentée.
- Le spike répond explicitement : les ribbons et le scroll synchronisé peuvent-ils être neutralisés proprement ? (oui/non + moyen).
- Repli : une exception injectée pendant le réarrangement laisse la vue native intacte, journalise et affiche une notification discrète. Test automatisé de ce chemin.
- Listeners et composants rattachés à un `Disposable` du viewer.
- **Porte de décision** : rapport de viabilité rendu à l'utilisateur ; sans son feu vert, pas de S2.

## Hors périmètre
Polish, réglages, numérotation.

## Risques
- Classes internes différentes de la spec (noms non vérifiés) : lire les sources de la 2025.2.
- Ribbons ou scroll câblés de façon non neutralisable : plan B (`MergeTool` complet).
