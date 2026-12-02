# Questions et décisions

Statut : phase 0 (cadrage), 2026-12-02. À revoir avec l'utilisateur en phase 4.

## Réponses de l'utilisateur (bloquantes)

| Q | Réponse | Conséquence |
|---|---|---|
| Q1 | IntelliJ « au moins 2025 », OS Ubuntu. Édition et numéro exact non précisés. | Cible provisoire : IntelliJ IDEA 2025.1 minimum (build 251). `since-build` = 251, `until-build` ouvert. Édition : on compile contre Community (plateforme commune), ce qui couvre Ultimate. À confirmer par l'utilisateur (voir ci-dessous). |
| Q2 | Java | Écart avec l'hypothèse par défaut (Kotlin) : le plugin est écrit en Java, JDK 21. CLAUDE.md §2 et SPEC §12 à mettre à jour. |
| Q3 | Valeurs par défaut | Nom « Merge Layout », pluginId `com.karmakat.mergelayout`, vendeur KarmaKat, package `com.karmakat.mergelayout`. |
| Q4 | Pas de remote | Commits locaux seulement, aucun push, pas de PR distante. Les « PR draft » de la phase 3 deviennent un récapitulatif local. |

## Points ouverts issus des réponses

- Q1 : numéro exact de l'IDE de l'utilisateur (ex. 2025.2 ou 2025.3) et édition. À fournir avant S0 pour choisir la version de `runIde`; sans réponse, on prend la plus récente 2025.x stable.
- Dev sur Windows, usage sur Ubuntu : `scripts/make-test-repo.sh` et la validation visuelle se font côté Ubuntu. Les chemins et scripts doivent rester portables.

## Hypothèses par défaut (non bloquantes)

| Q | Hypothèse retenue |
|---|---|
| Q5 | Layout par défaut : colonnes (natif) tant que le réglage n'est pas activé. |
| Q6 | Mode par défaut une fois empilé : fichier complet (F). |
| Q7 | Une PR par slice (draft), mais sans remote : branche locale + récapitulatif. |
| Q8 | Distribution : usage personnel, licence à décider plus tard. |
| Q9 | Interface en anglais, bundle prévu pour ajouter le français. |
| Q10 | Maquettes A–D laissées en l'état (obsolètes, non livrables). |
