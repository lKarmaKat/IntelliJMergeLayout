# Récapitulatif de fin de projet (phase 4)

État au 2026-12-03, branche `slice/P9-finitions` (les branches `slice/P0` … `slice/P9` s'empilent : P9 contient tout). **Rien n'est fusionné sur `main`** et il n'y a pas de dépôt distant (Q4) : pas de PR, tout est local.

Qualité : 78 tests verts, `buildPlugin` OK (`merge-layout-0.1.0.zip`), `verifyPlugin` « Compatible » avec IntelliJ IDEA 2025.2 (`docs/verify-plugin.md`), aucune classe interne utilisée. Chaque slice a été relue par un reviewer (`docs/reviews/`).

## Exigences

| Exigence | État | Où / remarque |
|---|---|---|
| FR-1 Layout empilé | Couvert (code + tests), rendu à valider | P2 |
| FR-2 Bascule Columns/Stacked (réglage + engrenage) | Couvert ; l'engrenage ne vaut que pour la fusion suivante | P2, P8 |
| FR-3 Séparateurs mémorisés, navigation, scroll synchronisé | Couvert ; scroll à valider visuellement | P4 |
| FR-4 Icônes Ignore / Accept dans la marge, menu contextuel | Couvert ; « Resolve using… » abandonné | P3 |
| FR-5 Pastilles numérotées stables | Couvert ; contraste à valider | P5 |
| FR-6 Barre de conflits | Couvert ; nom de méthode à valider sur dépôt réel | P5 |
| FR-7 Mode conflit ciblé | Partiel : conflit pas garanti collé en bas des volets du haut | P6 |
| FR-8 Bande de liaison | Couvert (bande rouge, grisée + « (resolved) ») ; ordre des éléments à valider | P6 |
| FR-9 Provenance » / « | Couvert | P7 |
| FR-10 Couleurs du schéma, suivi du thème | Couvert | P3, P9 |
| FR-11 Libellés natifs, compteur, actions du bandeau | Partiel : Apply non-conflicting en menu (pas boutons visibles), baguette limitée aux cas simples + `MergeResolveUtil` | P8 |
| FR-12 Repli natif + notification | Couvert | P2 |
| FR-13 Conflit résolu perd sa pastille/sa puce | Couvert ; le libellé de bande garde le numéro | P5, P6 |
| NFR-1 Compat. 2025.2 | Couvert (verifyPlugin) | P9 |
| NFR-2/3/4 EDT, Disposable, robustesse | Couvert (revues) | tous |
| NFR-5 Performance 10 000 lignes | Couvert en test headless (~0,2 s) ; à confirmer à l'œil | P9 |
| NFR-6 Isolation des classes internes | Couvert : zéro classe interne | P0 |
| NFR-7 Accessibilité | Partiel : boutons et éditeurs nommés ; icônes de marge non | P9 |
| NFR-8 i18n | Couvert (EN + FR) | P9 |
| NFR-9 Pas de télémétrie | Couvert | — |
| FR-20 à FR-27 (« plus tard ») | Non couverts, hors périmètre v1 | SPEC §« Idées » |

## Suite

1. Déroulez `docs/CHECKLIST-VISUELLE.md` avec `./gradlew runIde` sur le dépôt de test (`bash scripts/make-test-repo.sh`), clair et sombre, et envoyez des captures des points douteux.
2. Revue ensemble de `docs/QUESTIONS.md` (décisions : disposition par défaut « Stacked », mode dégradé si le diff échoue, mineurs ouverts listés en fin de fichier).
3. Décider du merge : les branches s'empilent, `slice/P9-finitions` peut être fusionnée sur `main` en une fois (non fait, sur votre décision).
