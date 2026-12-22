---
language: fr
page:
  $path: /sites/academy/home/documentation/jahia/8_2/developer/optional-features/creating-content-governance-checks
  "jcr:title": Créer des vérifications de gouvernance du contenu
  "j:templateName": documentation
  "j:workInProgressStatus": ALL_CONTENT
content:
  $subpath: document-area/content
---

Vous pouvez ajouter vos propres vérifications à la gouvernance du contenu avec un module Java. Pour changer les vérifications existantes, voir [Configurer la gouvernance du contenu](/cms/{mode}/{lang}/sites/academy/home/documentation/jahia/8_2/end-user/optional-features/configuring-content-governance.html).

L'exemple de cette page signale les mots que votre charte éditoriale interdit. L'administrateur saisit la liste de ces mots dans jContent.

![La nouvelle vérification dans le panneau de gouvernance du contenu](images/fr/new-check.png)

## Fonctionnement

Un nouveau groupe de vérifications a deux parties :

- Un **type de nœud** décrit le groupe : ses vérifications, leur niveau par défaut et ses paramètres. Jahia en déduit le formulaire.
- Un **inspecteur** est une classe Java qui lit le contenu et renvoie les problèmes.

La gouvernance du contenu fait le reste. Elle exécute votre inspecteur à chaque audit, enregistre les problèmes, et les affiche dans le panneau et dans la vue **Pages**.

## Préparer le module

Créez un module Java Jahia nommé `brand-vocabulary` et compilez-le pour Java 17. Ajoutez ces éléments à son `pom.xml` :

```xml
<properties>
    <jahia-depends>default,content-governance</jahia-depends>
    <jahia-deploy-on-site>system</jahia-deploy-on-site>
</properties>

<dependency>
    <groupId>org.jahia.community</groupId>
    <artifactId>content-governance</artifactId>
    <version>2.0.0</version>
    <scope>provided</scope>
</dependency>
```

`jahia-deploy-on-site` active le module sur le site système, où se trouvent les groupes. Sans cet élément, jContent ne propose pas votre nouveau groupe. Ajoutez aussi `<_dsannotations>*</_dsannotations>` aux instructions du `maven-bundle-plugin`, pour qu'OSGi trouve votre classe.

## Déclarer le groupe

Dans `src/main/resources/META-INF/definitions.cnd` :

```cnd
<contentgovernance = 'http://www.jahia.org/contentgovernance/nt/2.0'>
<example = 'http://www.example.org/nt/1.0'>

[example:brandVocabulary] > contentgovernance:pageCheckGroup
 - terms (string) multiple
 - forbiddenTerm (string, choicelist[contentGovernanceSeverity])
   = 'major' autocreated
```

`forbiddenTerm` est une vérification, car il utilise la liste `contentGovernanceSeverity`. `terms` est un paramètre. Pour un groupe qui s'exécute dans l'audit du site, étendez plutôt `contentgovernance:siteCheckGroup`.

## Écrire l'inspecteur

Dans `src/main/java/org/example/brand/BrandVocabularyInspector.java` :

```java
package org.example.brand;

import java.util.*;
import org.jahia.community.contentgovernance.api.*;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class BrandVocabularyInspector implements ServerInspector {

    private static final IssueMessages MESSAGES =
            BundleMessages.of(BrandVocabularyInspector.class, "messages.brand-vocabulary");

    @Override
    public Set<String> groupNodeTypes() {
        return Set.of("example:brandVocabulary");
    }

    @Override
    public List<String> checkIds() {
        return List.of("forbiddenTerm");
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
        List<Issue> issues = new ArrayList<>();
        for (Subject subject : subjects) {
            String text = subject.property("text");
            if (text == null) {
                continue;
            }
            Target target = Target.property(subject.nodeUuid(), "text", subject.language());
            for (CheckGroup group : groups) {
                for (String term : group.values("terms")) {
                    if (text.toLowerCase().contains(term.toLowerCase())) {
                        Map<String, String> data = Map.of("term", term);
                        issues.add(new Issue(group.uuid(), "forbiddenTerm", target, data));
                    }
                }
            }
        }
        return issues;
    }
}
```

Les noms doivent être identiques dans le type de nœud et dans la classe. Si les deux noms d'une vérification diffèrent, elle reste désactivée et Jahia n'écrit aucune erreur dans les logs.

Les sujets (`subjects`) sont la page et les contenus qu'elle contient. La cible (`target`) indique au panneau quel contenu montrer. Vous n'avez pas besoin de tester si la vérification est désactivée, car la gouvernance du contenu retire alors ses problèmes.

## Écrire les textes

Le message de chaque problème est dans `src/main/resources/messages/brand-vocabulary.properties`. La clé est le nom de la vérification, et `{term}` vient des données du problème :

```properties
forbiddenTerm=The text contains "{term}", which the brand guidelines forbid.
```

Les libellés du formulaire sont dans `src/main/resources/resources/brand-vocabulary.properties` :

```properties
example_brandVocabulary=Brand vocabulary
example_brandVocabulary.terms=Forbidden terms
example_brandVocabulary.forbiddenTerm=Forbidden term
```

Pour le français, ajoutez les deux mêmes fichiers avec le suffixe `_fr`. Le fichier des messages est en UTF-8 :

```properties
forbiddenTerm=Le texte contient « {term} », un terme interdit par la charte éditoriale.
```

Dans le fichier des libellés, remplacez chaque accent par son code Unicode, sinon il s'affiche mal :

```properties
example_brandVocabulary=Vocabulaire de la marque
example_brandVocabulary.terms=Termes interdits
example_brandVocabulary.forbiddenTerm=Terme \u00e0 \u00e9viter
```

## Essayer la vérification

1. Compilez et déployez le module.
2. Dans le site système, ouvrez **Gouvernance du contenu** > **Vérifications des pages** > **Rédaction**.
3. Cliquez sur **Nouveau contenu**, sélectionnez **Vocabulaire de la marque**, et ajoutez les termes interdits.
4. Auditez une page qui contient l'un de ces termes.

## Aller plus loin

| Besoin | Solution |
| --- | --- |
| Lire le HTML de la page, et non les propriétés | Renvoyez `true` dans `readsRenderedPage()`, puis appelez `subject.renderedPage().html()`. Seule la page elle-même a ce HTML. Il est donc nul pour les autres sujets. |
| Utiliser un seuil chiffré | Déclarez deux propriétés `long`, `<check>Minor` et `<check>Major`. Renvoyez la vérification dans `numericChecks()`, avec `MAX` ou `MIN`. Mettez le nombre dans les données du problème, avec la clé `value`. |
| Mettre plusieurs vérifications dans un groupe | Déclarez une propriété par vérification, et renvoyez tous les noms dans `checkIds()`. |
| Exécuter une vérification dans le navigateur | Le panneau n'exécute que les vérifications de navigateur de la gouvernance du contenu. Écrivez plutôt une vérification côté serveur. |
