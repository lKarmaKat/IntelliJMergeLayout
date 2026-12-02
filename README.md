# Merge Layout

Plugin IntelliJ qui affiche l'outil de merge Git façon VS Code : Left et Right côte à côte en haut, Result en bas. Voir `docs/SPEC.md` (source de vérité) et `CLAUDE.md`.

Cible : IntelliJ IDEA 2025.2 (build 252), Java 21.

## Commandes

```
./gradlew build        # compile et teste
./gradlew test         # tests seulement
./gradlew runIde       # IDE sandbox avec le plugin
./gradlew buildPlugin  # zip installable dans build/distributions
```

## Dépôt de test

```
scripts/make-test-repo.sh [dossier]   # défaut : build/test-repo
```

Crée un merge en conflit sur `AidCalculator.java` : trois conflits, plus un changement bleu (modifié), un vert (ajouté) et un gris (supprimé). Ouvrir le dossier dans l'IDE sandbox, puis Git | Resolve Conflicts.
