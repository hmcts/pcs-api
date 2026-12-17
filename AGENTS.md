# pcs-api

## CCD definition changes are deployed before the code

Never rename or remove a CCD field, or change its type, in a single PR. That includes fields nested
in complex types such as `FeatureFlags`, and the CCD fields of retired feature flags. The master
pipeline imports the new definition into AAT and prod before the new pods serve traffic. While the
old pods are still serving, CCD rejects their responses with 422 `CaseValidationException`. That
breaks master and fails user events in prod. Preview and local runs don't catch it.

Adding fields is safe. Renames and removals are expand then contract across two releases. See
[Changing CCD fields safely](README.md#changing-ccd-fields-safely).
