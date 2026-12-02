# S8 — Finitions

## Objectif
Qualité de livraison : accessibilité, i18n, docs, empaquetage.

## Exigences couvertes
NFR-1, NFR-5, NFR-7, NFR-8, NFR-9.

## Critères d'acceptation
- Audit accessibilité : libellés, focus, contraste clair/sombre.
- Toutes les chaînes dans le bundle ; traduction française optionnelle ajoutée (Q9).
- Test de performance : ouverture sur fichier de 10 000 lignes sans ralentissement perceptible.
- `./gradlew buildPlugin` produit un zip installable ; `verifyPlugin` sans erreur sur 2025.2.
- README et documentation utilisateur à jour ; aucune télémétrie.
- Checklist de validation visuelle (phase 4) rédigée.

## Hors périmètre
Publication Marketplace (Q8).

## Risques
Compatibilité au-delà de 2025.2.
