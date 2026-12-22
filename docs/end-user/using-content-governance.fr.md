---
language: fr
page:
  $path: /sites/academy/home/documentation/jahia/8_2/end-user/optional-features/using-content-governance
  "jcr:title": Utiliser la gouvernance du contenu
  "j:templateName": documentation
  "j:workInProgressStatus": ALL_CONTENT
content:
  $subpath: document-area/content
---

La gouvernance du contenu vérifie vos pages et liste ce qu'il faut améliorer : la rédaction, le SEO, l'accessibilité et la performance. Par exemple, elle signale un titre trop long pour les moteurs de recherche, et vous le corrigez depuis le même panneau.

Un audit donne seulement des conseils. Il ne bloque jamais une publication.

## Lancer un audit

1. Dans jContent, ouvrez une page, ou un contenu qui a sa propre page, comme une actualité.
2. Cliquez sur **Gouvernance du contenu** dans la barre d'outils. Le panneau s'ouvre à côté de la page.
3. Cliquez sur **Auditer**, et gardez la page ouverte jusqu'à la fin de l'audit. Vous devez avoir le droit de modifier la page.

L'audit vérifie l'aperçu de la page dans la langue affichée. Il tient donc compte de vos modifications non publiées. Jahia enregistre le résultat, et tous ceux qui peuvent ouvrir la page voient les mêmes problèmes. Pour vérifier une autre langue, changez la langue dans jContent et lancez un nouvel audit.

## Lire le panneau

![Le panneau de gouvernance du contenu à côté d'une page, avec les problèmes regroupés par contenu](images/fr/panel-by-content.png)

Le haut du panneau affiche le nombre de problèmes, ainsi que la date et l'auteur du dernier audit. Chaque problème a l'un de ces deux niveaux :

- **Majeur** (rouge) : vous devez corriger le problème.
- **Mineur** (jaune) : corrigez-le si possible.

Deux boutons changent le regroupement des problèmes :

- **Par contenu** liste chaque contenu de la page, en commençant par ceux qui ont le plus de problèmes majeurs. Cochez **Conserver l'ordre de la page** pour suivre plutôt l'ordre de la page.
- **Par vérification** liste les types de problèmes, comme « Titre trop long », avec un onglet par domaine.

## Les quatre domaines

![La vue Par vérification, avec un onglet par domaine](images/fr/panel-by-check.png)

| Domaine | Ce qu'il couvre | Exemple de problème |
| --- | --- | --- |
| Rédaction | La lisibilité et les traductions | Une phrase a plus de 40 mots. |
| SEO et GEO | Ce que lisent les moteurs de recherche et les assistants IA | Le titre a plus de 60 caractères. |
| Accessibilité | Les critères WCAG A et AA, et les bonnes pratiques | Une image n'a pas d'alternative textuelle. |
| Performance | Les liens, le poids de la page et les images | Un lien est cassé. |

Votre administrateur peut [changer les vérifications et leurs seuils](/cms/{mode}/{lang}/sites/academy/home/documentation/jahia/8_2/end-user/optional-features/configuring-content-governance.html). Votre site peut donc afficher d'autres domaines ou d'autres valeurs.

## Trouver un problème dans la page

![Un problème dans le panneau, et le texte correspondant encadré dans la page](images/fr/show-in-page.png)

Passez la souris sur un problème pour encadrer l'élément correspondant dans la page. Si l'élément n'est pas visible, cliquez sur **Montrer** pour faire défiler la page jusqu'à lui.

Certains problèmes n'ont pas de bouton **Montrer**, car ils concernent toute la page ou un élément absent. C'est le cas d'une traduction manquante.

## Corriger un problème

Dans cet exemple, le titre d'une actualité a 68 caractères et la limite est de 60.

1. Passez la souris sur le problème et cliquez sur **Modifier**. Dans la vue **Par contenu**, le bouton **Modifier** est en haut de chaque contenu.
2. Corrigez le contenu. Ici, raccourcissez le titre.
3. Cliquez sur **Enregistrer** et fermez l'éditeur.
4. Cliquez sur **Auditer à nouveau**. Le problème n'est plus dans la liste.

![L'éditeur de l'actualité, avec un titre plus court](images/fr/edit-title.png)

Certains problèmes viennent du modèle du site, et non de votre contenu : la couleur d'un menu, ou un logo sans dimensions, par exemple. Signalez-les à votre équipe web.

## Savoir si un audit est à jour

- **Audité** : rien n'a changé depuis le dernier audit.
- **Obsolète** : le contenu ou les vérifications ont changé après le dernier audit. Le panneau affiche encore les anciens problèmes. Cliquez sur **Auditer à nouveau** pour les mettre à jour.
- **Non audité** : cette page n'a pas encore d'audit dans cette langue.

Le panneau affiche une étiquette seulement quand l'audit est obsolète. La vue **Pages** affiche les trois.

## Suivre tout le site

![La vue Pages, avec l'état et les problèmes de chaque page](images/fr/site-pages.png)

Dans jContent, ouvrez **Extensions** > **Gouvernance du contenu** > **Pages**. Le tableau liste chaque page, avec son état et ses problèmes dans chaque domaine. Cliquez sur l'en-tête d'une colonne pour trier le tableau, par exemple pour commencer par l'accessibilité.

**Auditer toutes les pages** audite, une par une, les pages obsolètes ou non auditées. Gardez cette vue ouverte jusqu'à la fin, car l'audit s'arrête quand vous la quittez.

**Audit du site**, dans le même menu, vérifie les fichiers que lisent les moteurs de recherche et les assistants IA : le plan du site (sitemap), `robots.txt` et `llms.txt`.

## Résoudre les problèmes courants

| Ce que vous voyez | Ce qu'il faut faire |
| --- | --- |
| Le bouton **Gouvernance du contenu** est absent. | Ouvrez une page, et non un dossier. Si le bouton est toujours absent, demandez à votre administrateur d'activer le module sur le site. |
| « Audit incomplet » | Certaines vérifications ne se sont pas exécutées, et leurs anciens problèmes restent dans la liste. Cliquez sur **Auditer à nouveau**. |
| « Introuvable dans Page Builder » | Ouvrez la page dans Page Builder. Si le message reste affiché, lancez un nouvel audit. |
| « Un audit lancé par … est en cours » | Patientez. Le panneau se met à jour à la fin de l'audit de votre collègue. |
