---
page:
  $path: /sites/academy/home/documentation/jahia/8_2/developer/optional-features/creating-content-governance-checks
  "jcr:title": Creating content governance checks
  "j:templateName": documentation
  "j:workInProgressStatus": ALL_CONTENT
content:
  $subpath: document-area/content
---

You can add your own checks to content governance with a Java module. To change the existing checks, see [Configuring content governance](/cms/{mode}/{lang}/sites/academy/home/documentation/jahia/8_2/end-user/optional-features/configuring-content-governance.html).

The example of this page reports the words that your brand guidelines forbid, and the administrator writes the list of words in jContent.

![The new check in the content governance panel](images/en/new-check.png)

## How it works

A new group of checks has two parts:

- A **node type** describes the group: its checks, their default level and its settings. Jahia creates the form from it.
- An **inspector** is a Java class that reads the content and returns the issues.

Content governance does the rest. It runs your inspector in each audit, stores the issues, and shows them in the panel and in the **Pages** view.

## Set up the module

Create a Jahia Java module named `brand-vocabulary` and compile it for Java 17. Add these elements to its `pom.xml`:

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

`jahia-deploy-on-site` enables the module on the system site, where the groups are. Without it, jContent does not offer your new group. Also add `<_dsannotations>*</_dsannotations>` to the instructions of the `maven-bundle-plugin`, so that OSGi finds your class.

## Declare the group

In `src/main/resources/META-INF/definitions.cnd`:

```cnd
<contentgovernance = 'http://www.jahia.org/contentgovernance/nt/2.0'>
<example = 'http://www.example.org/nt/1.0'>

[example:brandVocabulary] > contentgovernance:pageCheckGroup
 - terms (string) multiple
 - forbiddenTerm (string, choicelist[contentGovernanceSeverity])
   = 'major' autocreated
```

`forbiddenTerm` is a check, because it uses the list `contentGovernanceSeverity`. `terms` is a setting. For a group that runs in the site audit, extend `contentgovernance:siteCheckGroup` instead.

## Write the inspector

In `src/main/java/org/example/brand/BrandVocabularyInspector.java`:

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

The names must be the same in the node type and in the class. If a check has a different name in each place, it stays disabled and Jahia logs no error.

The subjects are the page and the content items in it. The target tells the panel which content item to show. You do not need to test if the check is disabled, because content governance removes its issues.

## Write the texts

The message of each issue is in `src/main/resources/messages/brand-vocabulary.properties`. The key is the name of the check, and `{term}` comes from the data of the issue:

```properties
forbiddenTerm=The text contains "{term}", which the brand guidelines forbid.
```

The labels of the form are in `src/main/resources/resources/brand-vocabulary.properties`:

```properties
example_brandVocabulary=Brand vocabulary
example_brandVocabulary.terms=Forbidden terms
example_brandVocabulary.forbiddenTerm=Forbidden term
```

For French, add the same two files with the suffix `_fr`. In the file of the labels, replace each accent with its Unicode code, such as `\u00e9` for é.

## Try the check

1. Build and deploy the module.
2. In the system site, open **Content governance** > **Page-level checks** > **Writing**.
3. Click **New content**, select **Brand vocabulary**, and add the forbidden terms.
4. Audit a page that contains one of the terms.

## Go further

| Need | Solution |
| --- | --- |
| Read the HTML of the page, not the properties | Return `true` in `readsRenderedPage()`, then call `subject.renderedPage().html()`. Only the page itself has this HTML, so it is null for the other subjects. |
| Use a limit with a number | Declare two `long` properties, `<check>Minor` and `<check>Major`. Return the check in `numericChecks()`, with `MAX` or `MIN`. Put the number in the data of the issue, with the key `value`. |
| Put several checks in one group | Declare one property for each check, and return all the names in `checkIds()`. |
| Run a check in the browser | The panel runs only the browser checks of content governance. Write a server check instead. |
