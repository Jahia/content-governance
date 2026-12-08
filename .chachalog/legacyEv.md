---
# Allowed version bumps: patch, minor, major
content-governance: patch
---

On an instance that ran a 1.12.0 snapshot, pattern and AI rules now lose the check (`evaluator`) that the snapshot wrote on them when the module starts. Before, the removal failed in the edit and the live workspace with "no matching property definition found for {}evaluator", the warning came back at every start, and the values stayed in the repository. Code rules keep their check.
