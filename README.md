<img src="docs/icone.png" width="96" alt="Icône de Panier à liens">

# Panier à liens

**Trop d'onglets ouverts sur ton téléphone ?** Partage-les d'un coup vers Panier à liens : tu obtiens une liste claire, avec titre, description et miniature, que tu peux ranger et exporter.

Appli Android gratuite, sans compte, sans publicité et sans serveur.

<p>
<img src="docs/1-liste.png" width="200" alt="Liste des liens avec titres et miniatures">
<img src="docs/2-ajout.png" width="200" alt="Confirmation avant l'ajout des liens">
<img src="docs/3-selection.png" width="200" alt="Plusieurs liens sélectionnés">
<img src="docs/4-export.png" width="200" alt="Choix du format d'export">
</p>

*Écrans redessinés d'après l'appli, avec des sites et des liens inventés. L'aspect peut varier un peu selon le téléphone.*

## Ce qu'elle fait

- Reçoit tous les onglets sélectionnés dans le navigateur, en un seul partage
- Affiche le titre, la description et l'image de chaque page
- Reconnaît les recherches (Google, Brave, YouTube…) et affiche les mots cherchés
- Ignore les doublons et retire les codes de suivi connus (`utm_source`, `fbclid`…)
- Range les liens dans des dossiers et permet d'y faire une recherche
- Exporte en texte court (pour Google Keep, par exemple), en document avec miniatures (.html) ou en tableur (.csv)

## L'installer

Il faut Android 8 ou plus récent.

1. Télécharge le fichier `.apk` dans la partie **Releases** de cette page.
2. Ouvre-le sur ton téléphone et accepte l'installation depuis cette source.
3. Android peut signaler un développeur inconnu, car l'appli n'est pas sur le Play Store.

Empreinte SHA-256 de `PanierLiens-1.2.apk`, pour vérifier que ton fichier est bien l'original :

```
4c45fd6c64a81722876c86df8963d33418ceebfecc459c792e758e100deabe07
```

## L'utiliser

1. Dans ton navigateur, ouvre la vue des onglets, sélectionne-les, puis touche **Partager**.
2. Choisis **Panier à liens**, puis **Ajouter**.
3. Touche une carte pour l'ouvrir. Reste appuyé pour en sélectionner plusieurs.

L'appli a été essayée sur un Pixel 8 Pro avec Brave. Le partage de plusieurs onglets dépend du navigateur.

## Sécurité et vie privée

- **Une seule permission : internet**, pour lire les titres et les images. Les sites concernés voient donc une visite. Cette lecture peut être refusée au moment de l'ajout.
- Les liens restent sur le téléphone. Rien n'est envoyé au créateur de l'appli.
- HTTPS seulement, adresses du réseau local refusées, taille et durée des téléchargements limitées.
- Aucun script des pages n'est exécuté.
- Les liens qui semblent personnels ou à usage unique ne sont pas visités automatiquement.
- Aucune bibliothèque externe.

## À savoir

- **Désinstaller l'appli efface la liste** : exporte-la avant.
- Certains sites bloquent la lecture automatique : le lien est gardé, mais sans aperçu.

## Fabriquer l'appli soi-même

Sur Ubuntu 24.04, `build.sh` compile, lance les tests et signe l'APK avec ta propre clé. Les paquets nécessaires sont indiqués au début du fichier. `test-base.sh` vérifie la mise à jour d'une liste existante.

## Transparence

Appli imaginée et testée par [rico09ariege](https://github.com/rico09ariege), code écrit avec l'aide de Claude (Anthropic).

## Licence

[GPL v3](LICENSE) : tu peux utiliser, modifier et partager cette appli. Si tu distribues une version modifiée, tu dois aussi partager son code sous la même licence.
