# S3 — Réglage Columns/Stacked et séparateur

## Objectif
Pouvoir choisir le layout et mémoriser ratios et choix.

## Exigences couvertes
FR-2, FR-3 ; hypothèse Q5 (colonnes par défaut).

## Critères d'acceptation
- Réglage persistant (`PersistentStateComponent`) dans Settings | Tools | Merge Layout : Columns (défaut) / Stacked.
- Entrée équivalente dans le menu engrenage de la barre d'outils du merge ; les deux restent synchronisés.
- En mode Columns, le viewer natif n'est pas touché.
- Séparateur vertical et séparateur Left|Right redimensionnables ; ratios mémorisés et restaurés.
- Tests unitaires de l'état persistant (sérialisation, valeurs par défaut).

## Hors périmètre
Changer de layout à chaud dans un dialogue déjà ouvert si c'est coûteux (alors : effet à la prochaine ouverture, à documenter).

## Risques
Ajout d'une entrée dans l'engrenage natif (action group non public ?).
