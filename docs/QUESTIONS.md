# Questions et décisions

Statut : phase 0 (cadrage), 2026-12-02. À revoir avec l'utilisateur en phase 4.

## Réponses de l'utilisateur (bloquantes)

| Q | Réponse | Conséquence |
|---|---|---|
| Q1 | IntelliJ « au moins 2025 », OS Ubuntu. Édition et numéro exact non précisés. | Cible : IntelliJ IDEA 2025.2 (build 252), précisé ensuite. `since-build` = 252, `until-build` ouvert. Édition : on compile contre Community (plateforme commune), ce qui couvre Ultimate. À confirmer par l'utilisateur (voir ci-dessous). |
| Q2 | Java | Écart avec l'hypothèse par défaut (Kotlin) : le plugin est écrit en Java, JDK 21. SPEC §11/§12 et CLAUDE.md §2 mis à jour. |
| Q3 | Valeurs par défaut | Nom « Merge Layout », pluginId `com.karmakat.mergelayout`, vendeur KarmaKat, package `com.karmakat.mergelayout`. |
| Q4 | Pas de remote | Commits locaux seulement, aucun push, pas de PR distante. Les « PR draft » de la phase 3 deviennent un récapitulatif local. |

## Points ouverts issus des réponses

- Q1 : l'utilisateur pense avoir IntelliJ IDEA 2025.2 (« je crois »), édition inconnue. Cible retenue : 2025.2 (build 252), à vérifier dans Help | About. Compilation contre Community.
- Dev sur Windows, usage sur Ubuntu : `scripts/make-test-repo.sh` et la validation visuelle se font côté Ubuntu. Les chemins et scripts doivent rester portables.

## Hypothèses par défaut (non bloquantes)

| Q | Hypothèse retenue |
|---|---|
| Q5 | Layout par défaut : **empilé** (révisé en P2, voir plus bas) ; « Columns » = merge natif. |
| Q6 | Mode par défaut une fois empilé : fichier complet (F). |
| Q7 | Une PR par slice (draft), mais sans remote : branche locale + récapitulatif. |
| Q8 | Distribution : usage personnel, licence à décider plus tard. |
| Q9 | Interface en anglais, bundle prévu pour ajouter le français. |
| Q10 | Maquettes A–D laissées en l'état (obsolètes, non livrables). |

## Revue S1 : mineurs reportés (tour 3, à reprendre en S2 ou à justifier)

- `AdapterIsolationTest` ne repère que les `import` (pas un nom pleinement qualifié dans le code).
- Drapeau `stackedActive` dupliqué (adaptateur et viewer interne).
- Dump de debug non écrit dans le chemin de repli ; une notification par fenêtre de merge.
- Option utilisateur « Synchronize scrolling » : pas de note de comportement.
- Assertions à ajouter : absence de `ThreeDiffSplitter` en mode empilé, `canShow` négatif.
- Test qui écrit `build/spike-S1-hierarchy.txt` par chemin relatif.
- Fuite possible des éditeurs si le constructeur de `TextMergeViewer` échoue en cours de route (le repli natif reste fonctionnel).

## Décision d'architecture (2026-12-03) : plan B

L'utilisateur choisit le plan B (outil de merge propre) malgré le coût supérieur. Décisions associées, prises sur recommandation de l'agent et acceptées :
1. Repli permanent sur le merge natif en cas d'échec de notre outil.
2. Priorité de la v1 : layout empilé, numérotation, barre de conflits. Les actions du bandeau natif viennent après (P8).
3. Réglage « Columns » : délégation au merge natif, sans recréer l'affichage.
L'utilisateur a laissé l'agent travailler en autonomie, séquentiellement, sans lancer trop d'agents en parallèle.


## Process en autonomie (2026-12-03)

Pour limiter le coût sous autonomie complète, la revue par l'agent reviewer est faite **par slice** (et par tâche seulement si elle touche le threading ou un risque élevé), au lieu de chaque tâche. La slice P0 (spike documentaire + tests de preuve) est auto-vérifiée sans reviewer. Un seul agent à la fois.

## Revue P1 : points consignés

- Une édition manuelle de l'utilisateur dans une zone déjà résolue (APPLIED_*) la laisse « résolue » alors que son contenu n'est plus la version choisie. Choix : on ne re-ouvre pas automatiquement (comportement proche du natif) ; la provenance (P7) devra le signaler.
- `ThreeWayDiffer` reste dans le package `model` : c'est le seul pont vers l'API publique de la plateforme, vérifié par `ModelPurityTest`.
- Le contrat `ResultText` pour les bornes de fin de document est documenté ; l'implémentation sur `Document` (P2) devra être comparée à `InMemoryResultText` par un test de propriété.

## Décision P2 : layout par défaut

La spec (Q5) prévoyait « colonnes » par défaut. Installer le plugin pour obtenir le layout empilé et devoir encore l'activer dans les réglages serait surprenant : **le défaut est « Stacked »** (réglage Settings | Tools | Merge Layout, « Columns » = merge natif). À revoir avec l'utilisateur en phase 4.

## Décision P2 : échec du calcul des conflits

Si le calcul à trois voies échoue (fichier trop gros, erreur), on ne bascule **pas** sur le merge natif (sa fenêtre est déjà ouverte avec notre viewer) : le Result devient une copie éditable de la base, une notification l'explique, Accept Left / Accept Right restent disponibles, et Apply demande confirmation. Le natif reste le repli pour tout échec à la création ou à l'ouverture. Libellé de fin de résolution repris du natif 252 : « All conflicts resolved ».

## P3 — décisions de revue
- « Resolve using… » du menu contextuel : couvert par Accept Left / Accept Right / Ignore / Reset ; l'entrée « Resolve using… » (choix des deux côtés) est reportée à P8 avec les actions du ruban natif.
- Redessin complet à chaque modification du Result (risque perf, mineur) : à mesurer en P9 (fichier de 10 000 lignes). Suivi du changement de thème : P9.

- `ContextMenuPopupHandler` : vérifié par javap sur 252.23892.409, non marqué `@ApiStatus.Internal`.

## P4 — décisions
- Ratios des séparateurs : `JBSplitter.setAndLoadSplitterProportionKey` (persistance IDE via PropertiesComponent, API publique) au lieu d'un `PersistentStateComponent` dédié ; même effet, moins de code.
- Navigation sans bouclage : « suivant » est désactivé après le dernier changement, « précédent » avant le premier.
- Le scroll synchronisé n'est pas testable en headless (pas de fenêtre) : vérification visuelle à faire par l'utilisateur (checklist phase 4). Le mapping de lignes est testé en unitaire.
- P4 revue : saut de navigation sans animation (corrigé). `ScrollSynchronizer` réactive l'animation après son propre scroll : il est seul appelant, risque théorique, laissé tel quel. Mineurs reportés à P9 : mapper figé si le modèle est recréé, `conflictsOnly` testé en P5.

## P5 — décisions de revue
- Écouteurs du modèle désormais désinscrits (`addChangeListener` renvoie un « remover », appelé au dispose du décorateur et de la barre).
- Puces reconstruites seulement si leur contenu change ; nom de symbole mis en cache tant que le document n'est pas committé (pas de clignotement).
- Contraste de la pastille (`Component.borderColor`) et nom PSI sur un vrai dépôt : à vérifier au `runIde` (checklist phase 4).
- P5 : extraction d'une fonction pure de formatage des puces et assertions plus strictes reportées à P9.

## P6 — décisions de revue
- Bloquant corrigé : la bande ne suit que les conflits (jamais un changement bleu/vert/gris) ; bande masquée sans conflit.
- Plis « jamais dépliés » (`FoldingModelEx.createFoldRegion(..., neverExpands=true)`), grisé = `TextDiffType.CONFLICT.getIgnoredColor`, libellé « (resolved) » en plus de la couleur.
- Reportés (vérification visuelle / P9) : conflit réellement collé en bas des volets du haut quand la fenêtre est plus courte que le volet (inlay de bloc ou marge) ; séparateurs de changements cachés dessinés sur les lignes de bord ; position de scroll perdue en quittant le mode ; ordre barre/titre/bande ; icône de pastille sur la bande ; test de la page de réglages.
- P6 : le libellé de bande résolue garde le numéro (FR-13 voudrait le retirer) ; mineurs 9, 10, 12, 14 de docs/reviews/P6.md à traiter en P9 / checklist phase 4.
- P7 : marqueur d'un bloc résolu vide placé sur la ligne suivante, police fixe 13 px, pas de test d'édition manuelle après résolution : à valider visuellement / P9.

## P8 — décisions de revue
- Undo/redo : chaque opération du modèle est une commande unique ; deux `UndoableAction` publiques (avant/après) restaurent plages, états et drapeau « édité » après l'annulation/le rétablissement du document. Testé avec le vrai `UndoManager`.
- Compteur : rafraîchi par l'écouteur du modèle (après le changement d'état). Notification unique par opération groupée.
- Zones éditées à la main : ignorées par « Apply non-conflicting » et « Resolve automatically » (comme le natif) ; Accept explicite les écrase.
- « Resolve automatically » : cas triviaux + conflits fusionnables par `MergeResolveUtil.tryResolve` (API publique, vérifiée par javap) ; état `AUTO_RESOLVED`, sans provenance.
- Reportés (visuel/P9) : barre native « Apply non-conflicting changes: Left/All/Right » en boutons visibles au lieu d'un menu déroulant ; entrée « Resolve using… » du menu contextuel (abandonnée : Accept Left/Right/Ignore couvrent le besoin) ; libellé de la baguette ; `DO_NOT_REQUEST_CONFIRMATION` sur l'undo groupé ; le changement de layout via l'engrenage ne s'applique qu'au prochain merge.

## P9 — décisions de revue et mineurs restant ouverts (à revoir en phase 4)
- Corrigé : suivi du changement de thème/schéma (redessin via `EditorColorsManager.TOPIC`), README sans promesse non mesurée, résultat de `verifyPlugin` consigné dans `docs/verify-plugin.md`, garde d'apostrophe dans le test du bundle.
- Mineurs non traités, volontairement (valeur faible ou besoin d'un rendu réel) : mapper de scroll figé si le modèle est recréé (P4) ; fonction pure de formatage des puces et assertions plus strictes (P5) ; test de la page de réglages, ordre barre/titre/bande, icône sur la bande (P6) ; police 13 px fixe du marqueur de provenance, test d'édition manuelle après résolution (P7) ; boutons visibles « Apply non-conflicting », `DO_NOT_REQUEST_CONFIRMATION` (P8) ; noms accessibles des icônes de marge ; pluriel figé de `dialog.partial.message`.

## Q-layout-switch : changer de disposition sans fermer la fenêtre (2026-12-04)

- **Besoin** : un bouton identique dans notre vue et dans la vue native pour passer de l'une à l'autre sans fermer/rouvrir la fusion.
- **Solution** : `MergeContextEx.reopenWithTool(MergeTool)` de la plateforme (la fenêtre de fusion détruit le viewer et rouvre la même requête dans l'outil donné). La classe est `@ApiStatus.Internal` : son usage est isolé dans `platform/MergeReopener` (NFR-6), seul endroit autorisé par `PlatformInternalsTest`.
- **Repli** : si le contexte n'est pas un `MergeContextEx` (hôte inconnu), le bouton enregistre seulement le réglage, valable pour la prochaine fusion.
- **Effet de bord assumé** : le nouveau viewer repart de la version de base, donc un Résultat déjà modifié est perdu. Une confirmation le dit avant de rouvrir.
- **Conséquence** : `StackedMergeTool` prend désormais en charge toutes les requêtes texte. En disposition « Columns », il affiche le viewer natif enveloppé (`NativeColumnsViewer`), avec notre bouton ajouté à sa barre.
- **Risque** : si une version future de la plateforme retire ou renomme cette méthode, `verifyPlugin` le signalera ; le bouton retomberait alors sur le repli.

- **Décision (2026-12-04, utilisateur)** : le bouton de disposition est conservé pour l'instant, car il est pratique pour le développement. À reconsidérer avant toute publication (risque Marketplace) ; `verifyPlugin` échoue tant que l'usage interne n'est pas toléré dans `build.gradle`, ce qui n'a pas été fait (refusé sans accord explicite).
