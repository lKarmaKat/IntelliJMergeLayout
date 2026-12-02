# S0 — Échafaudage

## Objectif
Un projet Gradle Java qui compile, se teste, se lance dans une IDE sandbox (`runIde`) et fournit un dépôt de test à trois conflits.

## Exigences couvertes
Aucune directement (socle). Prépare NFR-1, NFR-8, NFR-9.

## Critères d'acceptation
- `./gradlew build` et `./gradlew test` passent sur Ubuntu et Windows (JDK 21).
- `./gradlew runIde` ouvre IntelliJ IDEA 2025.2 avec le plugin chargé, sans erreur dans les logs.
- `plugin.xml` : id `com.karmakat.mergelayout`, vendeur KarmaKat, `since-build` 252, aucune dépendance autre que `com.intellij.modules.platform` et `Git4Idea`.
- Resource bundle `MergeLayoutBundle` en place (anglais), aucun texte d'UI en dur.
- `scripts/make-test-repo.sh` génère un dépôt avec trois conflits sur `AidCalculator.java` plus un changement bleu, un vert et un gris ; le script est idempotent et portable (bash).
- README court (build, runIde, dépôt de test).

## Hors périmètre
Toute logique de layout. Publication Marketplace.

## Risques
- Version exacte de l'IDE de l'utilisateur non confirmée (2025.2 supposée).
- Le téléchargement de la plateforme par Gradle peut être long ; JDK 21 requis sur la machine.
