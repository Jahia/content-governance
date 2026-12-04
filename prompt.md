The goal of this session is to build a "clean room" implementation of content-versioning: it grew its feature set organically. Now that we have a good idea of what it should contain, we can plan accordingly and make the relevant design decisions.

You will find the original code in ../content-governance.

Keep a complete log of design decisions in ./logs, and how they compare with the original implementation.

---

The goal of content governance is to help contributors produce high-quality content. This done by scanning the content for potential issues and providing actionable feedback to improve it.

See all rules in https://claude.ai/artifact/Eq4ec9tULdEkZPYPjsTZA5?sk=TlZ53I5pG9kOEE7W5bB6sg (and in the original implementation).

Here are some key constraints for this new implementation:

1. Audit results are persisted and stored for future reference.

2. Some rules, because of their underlying technology, have to run in the contributor's browser. This is challenging to implement securely with server-side storage.

3. Contributing new simple content rules must be easy.

4. Jahia provides a lot of initial rules that contributors can update to fit their specific needs. Updates to content-governance should add new rules without changing existing ones.

5. There are 3 different audit types: content-level (e.g. in a richtext, images must have an alt attribute between 50 and 100 characters), page-level (e.g. a page must have a meta description / at least one vanity URL) and site-level (e.g. the site must have a valid sitemap). The non-obvious part is how make actionable audits: can an HTML-based audit track back to a field?

6. To be editable, rules live as JCR nodes. They inherit a specific mixin or abstract type and live in a designated location within the JCR repository: system site content folders.

7. The node type of the rule defines its runner. By default, content governance ships RegExp rules with its runner. It also defines a node type for classifier-AI-powered rules, but the runner for these rules live in the AI assistant module (a different module)

8. Runners have a clear OSGi contract and even built-in runners are implemented as OSGi components, ensuring that extensions have the same capabilities as native ones.

9. The rule super-type defines common properties, including but not limited to the sites it applies to.

10. Results are actionable: in the UI we highlight the specific content (node or HTML fragment depending on the audit type). Content rules must be side-effect free to run reliably on content that has not be saved yet, directly in Content Editor. With AI assistant enabled, it should even be possible to fix some of the issues automatically.

11. AI assistant can depend on content governance, but the opposite is false. Content governance should not have any direct dependency on AI assistant, and instead use extension points or other decoupled mechanisms to integrate with it.

12. The interface must be thought for contributors, and not a simple representation of the underlying data structure. For instance, a RegExp content rule and an AI-powered content rule targeting the meta description should be displayed next to each other in the UI. A switch in the interface allows splitting issues per rule/domain type instead of per problematical content. Splitting per rule/domain is much close to what I expect the underlying data model to be.

13. Design with batches in mind. A rule can create several results at once. Several rules can be implemented by the same runner and can be batched for efficiency (e.g. when integrating with a third-party).

14. Not all issues are of the same severity. E.g. some are blocking, some are nice to have.

15. Content governance also holds the "editorial frame" (glossary of domain-specific terms, target audience, tone of voice, etc.). Because these are "fluid" guidelines (cannot be enforced with deterministic rules), the actual implementation will be in ai assistant. That being said, violations to the frame are rules like the others and should be tracked and displayed in the same way.

16. The structure of the JCR tree holding the rules reflects the domains they belong to. This allows contributors to create rules in the right context and reorganize Jahia-provided rules if they see fit.
