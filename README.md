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

## Ce que fait le plugin

Un outil de merge propre au plugin (`MergeTool`, API publique) remplace la vue native pour les fichiers texte :

- Left et Right côte à côte en haut, Result en bas ; surlignage aux couleurs du schéma de diff (bleu modifié, vert ajouté, gris supprimé, rouge conflit) ;
- icônes de marge Accept / Ignore, menu contextuel, pastilles numérotées stables, barre de conflits (une puce par conflit ouvert), marqueurs de provenance `»` / `«` ;
- navigation précédent / suivant, scroll Left↔Right synchronisé, mode « conflit ciblé » avec bande de liaison ;
- « Apply non-conflicting changes » (Left / All / Right), « Resolve automatically », undo/redo cohérent ;
- repli permanent sur le merge natif si le plugin échoue, ou si le réglage « Colonnes » est choisi (Settings | Tools | Merge Layout, ou menu engrenage de la barre d'outils pour la fusion suivante) ;
- textes en anglais et en français (selon la langue de l'IDE).

Aucune classe interne de la plateforme n'est utilisée (`verifyPlugin` : compatible, aucune API interne ou expérimentale).

## Vérification et empaquetage

```
./gradlew test            # 78 tests ; fichier de 10 000 lignes : ouverture ~0,2 s, calcul ~0,1 s, un Accept ~10 ms (mesuré en test, bornes larges)
./gradlew buildPlugin     # build/distributions/merge-layout-0.1.0.zip
./gradlew verifyPlugin    # compatibilité avec IntelliJ IDEA 2025.2
```

La validation visuelle (rendu réel) se fait à la main : voir `docs/CHECKLIST-VISUELLE.md`.

