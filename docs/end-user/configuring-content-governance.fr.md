---
language: fr
page:
  $path: /sites/academy/home/documentation/jahia/8_2/end-user/optional-features/configuring-content-governance
  "jcr:title": Configurer la gouvernance du contenu
  "j:templateName": documentation
  "j:workInProgressStatus": ALL_CONTENT
content:
  $subpath: document-area/content
---

La gouvernance du contenu comprend 131 vérifications qui fonctionnent sans aucune configuration. Cette page montre comment les changer, par exemple pour accepter des titres plus longs.

## Comment les vérifications sont organisées

![Le domaine SEO et GEO dans les dossiers de contenu du site système](images/fr/checks-folder.png)

Une **vérification** trouve un type de problème, comme « Titre trop long ». Celles d'un même sujet forment un **groupe de vérifications**, rangé dans un **domaine** (un onglet du panneau).

Les groupes sont des contenus du site système. Pour les trouver, ouvrez **jContent**, sélectionnez **System Site**, puis ouvrez **Dossiers de contenu** > **contents** > **Gouvernance du contenu**. Vous devez avoir le droit de modifier ces contenus.

## Changer une vérification

![Les deux seuils de la vérification Titre trop long](images/fr/check-limits.png)

Dans cet exemple, vous acceptez les titres jusqu'à 70 caractères.

1. Dans **Vérifications des pages** > **SEO et GEO**, faites un clic droit sur **Métadonnées et balises SEO** et cliquez sur **Editer**.
2. Sous **Titre trop long**, remplacez 60 par 70 dans **Majeur au-delà, en caractères**.
3. Cliquez sur **Enregistrer**. Vous n'avez pas besoin de publier le groupe.

Une vérification chiffrée a un seuil mineur et un seuil majeur, et un champ vide désactive ce niveau. Les autres vérifications ont une liste de trois valeurs : **Majeure**, **Mineure** et **Désactivée**.

## Ce qui se passe après un changement

Les nouvelles valeurs s'appliquent tout de suite aux problèmes déjà enregistrés. Par exemple, si vous désactivez une vérification, ses problèmes disparaissent du panneau.

Les audits des sites qui utilisent le groupe passent à l'état **Obsolète**. Un seuil plus strict, ou une vérification que vous activez, ne trouve de nouveaux problèmes que dans un nouvel audit. Pour mettre à jour tout un site, utilisez [**Auditer toutes les pages**](/cms/{mode}/{lang}/sites/academy/home/documentation/jahia/8_2/end-user/optional-features/using-content-governance.html).

## Choisir les sites

![Le champ Sites exclus avec Digitall sélectionné](images/fr/excluded-sites.png)

Un groupe s'applique à tous les sites, y compris à ceux que vous créerez plus tard. Pour retirer un site, sélectionnez-le dans le champ **Sites exclus** du groupe.

Pour donner ses propres valeurs à un site :

1. Copiez le groupe et collez-le dans le même domaine.
2. Modifiez la copie : changez son titre et ses valeurs, et excluez tous les autres sites.
3. Modifiez le groupe d'origine, et excluez le site qui utilise la copie.

Quand vous créez un nouveau site, excluez-le aussi de la copie. Si deux groupes avec les mêmes vérifications s'appliquent à un site, le panneau affiche chaque problème deux fois.

## Ajouter, déplacer ou supprimer un groupe

- **Ajouter** : ouvrez un domaine et cliquez sur **Nouveau contenu**. Le formulaire contient les valeurs par défaut, même pour un groupe supprimé.
- **Déplacer** : coupez le groupe et collez-le dans un autre domaine. Ses problèmes changent d'onglet.
- **Supprimer** : ses vérifications s'arrêtent sur tous les sites. Pour une seule, désactivez-la plutôt.

Une mise à jour du module garde vos groupes. Pour une nouvelle vérification, voir [Créer des vérifications](/cms/{mode}/{lang}/sites/academy/home/documentation/jahia/8_2/developer/optional-features/creating-content-governance-checks.html).

:::warning
Quand vous désactivez le module sur un site, Jahia peut aussi supprimer le contenu du module. Sur le site système, cela supprime tous les groupes, sans retour des groupes par défaut.
:::

## Vérifications par défaut

### Rédaction

| Groupe | Vérification | Défaut |
| --- | --- | --- |
| Lisibilité | Lecture difficile | Majeur < 50 sur 100 |
| Lisibilité | Paragraphes longs, en moyenne | Mineur > 80 mots |
| Lisibilité | Phrase longue | Mineur > 40 mots |
| Lisibilité | Trop peu de mots | Mineur < 300 mots |
| Lisibilité | Longues sections sans titre | Mineur > 300 mots |
| Traductions | Traduction manquante | Mineur |
| Bonnes pratiques de rédaction | En-tête de tableau sans texte | Majeur |
| Bonnes pratiques de rédaction | Formulaire sans label visible | Majeur |
| Bonnes pratiques de rédaction | Alternative répétée dans le texte | Mineur |
| Bonnes pratiques de rédaction | Résumé et légende identiques | Mineur |
| Bonnes pratiques de rédaction | Attribut scope incorrect | Mineur |

### SEO et GEO

| Groupe | Vérification | Défaut |
| --- | --- | --- |
| Métadonnées et balises SEO | Titre trop court | Mineur < 30 caractères |
| Métadonnées et balises SEO | Titre trop long | Majeur > 60 caractères |
| Métadonnées et balises SEO | Méta-description trop courte | Majeur < 50 caractères |
| Métadonnées et balises SEO | Méta-description trop longue | Mineur > 160 caractères |
| Métadonnées et balises SEO | Page non indexable (noindex) | Majeur |
| Métadonnées et balises SEO | Pas d'URL canonique | Majeur |
| Métadonnées et balises SEO | Données structurées invalides | Majeur |
| Métadonnées et balises SEO | Liens non suivis (nofollow) | Mineur |
| Métadonnées et balises SEO | Balises Open Graph absentes | Mineur |
| Métadonnées et balises SEO | Pas de données structurées | Mineur |
| Métadonnées et balises SEO | Pas de date de modification | Mineur |
| Bonnes pratiques SEO | Titre vide | Majeur |
| Bonnes pratiques SEO | Pas de titre de niveau 1 | Majeur |
| Bonnes pratiques SEO | Niveau de titre sauté | Mineur |

### Performance

| Groupe | Vérification | Défaut |
| --- | --- | --- |
| Liens | Lien cassé | Majeur |
| Liens | Adresse saisie d'une page du site | Mineur |
| Liens | Lien ou fichier en http:// | Mineur |
| Écoconception | Page trop lourde | Mineur > 1 500 Ko, majeur > 5 000 Ko |
| Écoconception | Trop de requêtes | Mineur > 100, majeur > 200 |
| Écoconception | Trop d'hôtes tiers | Mineur > 10, majeur > 20 |
| Écoconception | Trop d'éléments HTML | Mineur > 1 500, majeur > 2 500 |
| Écoconception | Script ou feuille de style lourd | Mineur > 300 Ko, majeur > 500 Ko |
| Écoconception | Trop de fichiers de police | Mineur > 5, majeur > 10 |
| Écoconception | Image plus grande qu'affichée | Mineur |
| Écoconception | Image sans largeur ou hauteur | Mineur |
| Écoconception | Image basse sans chargement différé | Mineur |
| Écoconception | Vidéo ou son en lecture automatique | Mineur |
| Écoconception | Image ni en WebP ni en AVIF | Désactivé |

Le groupe **Liens** teste aussi les autres sites. Pour accélérer, décochez **Vérifier les liens externes**.

### Accessibilité

Ces 88 vérifications viennent de la bibliothèque [axe-core](https://github.com/dequelabs/axe-core/blob/develop/doc/rule-descriptions.md). Par défaut, 42 sont majeures, 42 mineures et 4 désactivées. Le tableau les compte par sujet, dans les groupes WCAG A, WCAG AA et Bonnes pratiques.

| Sujet | A | AA | Bonnes pratiques | Exemple de vérification |
| --- | --- | --- | --- | --- |
| Alternatives textuelles | 11 | | | L'image a une alternative. |
| ARIA | 19 | | 5 | Les attributs ARIA sont valides. |
| Noms et rôles | 5 | | | Un bouton a un texte. |
| Formulaires | 3 | 1 | | Le champ a un label. |
| Clavier | 4 | | 5 | Un lien évite les blocs répétés. |
| Sémantique | 2 | | 8 | La région principale est unique. |
| Structure | 4 | 2 | 2 | La liste a des éléments valides. |
| Tableaux | 4 | | | L'en-tête vise des cellules. |
| Langue | 3 | 1 | | La page déclare sa langue. |
| Couleur | 1 | 1 | | Le texte est assez contrasté. |
| Médias temporels | 3 | | | La page ne se recharge pas. |
| Analyse du code | 2 | | | Les ID des labels sont uniques. |
| Indications sensorielles | | 1 | 1 | Le zoom est possible. |

### Audit du site

Le groupe **Plan du site et recherche IA** est dans **Vérifications du site**, et ne sert qu'à l'audit du site.

| Vérification | Défaut |
| --- | --- |
| Plan du site absent ou invalide | Majeur |
| Pas de robots.txt | Majeur |
| Aucun robot d'IA dans robots.txt | Majeur |
| Pas de llms.txt | Mineur |
