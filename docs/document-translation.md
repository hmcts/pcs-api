# Document translation

How PCS records documents that need translating between English and Welsh, sends them to the Welsh Language Unit
(WLU), and adds the translations to the case.

## Data model

Each translation on a case is one `document_translation` row (V077, widened in V078):

| column | meaning |
| --- | --- |
| `case_id` | the case |
| `document_id` | the source `document`. It is null only for a translation of something not on the case |
| `source_description` | what that something is (up to 75 characters, the "Other" answer) when there is no source document |
| `from_language`, `to_language` | the source's language and the translation's |
| `withholds_source` | whether parties see the source only once it is translated, as for an order |
| `translated_document_id` | the translated `document`, once uploaded |
| `requested_at`, `translated_at`, `cancelled_at` | pending is `translated_document_id` and `cancelled_at` both null |

A source document is translated at most once into each language (`UNIQUE (document_id, to_language)`), so asking
again does nothing.

A translation is identified only by this link. There are no `*_TRANSLATED` document types, and nothing is read from
`document.description`. The translated document takes its source's type, folder and issue date, so it sits beside
its source in Case File View. `DocumentsView` shows it to whoever can see its source. A translation of something not
on the case is an `OTHER` document in Uncategorised and follows the normal rules.

## Tasks

There is one WA task, `TranslateDocument`, per pending row. The task carries the row's id (as
`additional_properties.messageId`, the field message tasks use), and its description is rendered from the row: a
link to the source and the language wanted. Uploading the translation completes the row and closes its task. XUI
completes the task when the upload started from it. Otherwise `DocumentTranslationService.complete` cancels it.

Why one task per document rather than one per submission: a task then maps to exactly one row, so the upload that
completes the row completes the task, and XUI's own task completion works with no "partly done" state. A
submission with several documents gives the WLU several tasks; that is open for the team to confirm.

## Requests

- **Orders** (HDPI-8478): an order on a case needing Welsh is withheld (`withhold`) until translated, and is then
  sent out with its translation.
- **Parties' submissions** (master's `TranslateClaimantSubmittedDocument` / `TranslateDefendantSubmittedDocument`):
  behind `translation-requests-enabled`, each of a submission's own documents gets a row (`request`) into English.
  The submission is not withheld.
- **Generated forms** (claim, defence, counterclaim, application): each gets its row when its PDF is attached, since
  the `document` row exists only from then. That is into English if its party wrote in Welsh, and into Welsh if
  another party has asked for Welsh. This replaces the placeholder `DocumentEntity` built with only the name the
  form would be generated with.
- **A party asking for Welsh** (Welsh communications flag): each other party's documents and generated forms get a
  row into Welsh. A form not yet generated gets its row when it is attached (above).
- **Uploads nobody asked for** (the ticket's "Next steps" event): a row created already translated, against the
  chosen case document, or with a description for "Other".

## Upload by link

ExUI passes only `?tid=` from an event's URL into the client context it sends CCD. pcs-api cannot see any other
parameter, and does not know WA task ids. So:

- **From the task**: `.../trigger/uploadTranslation?tid=${[id]}`. ExUI puts the task, with its row id, in the client
  context. The upload is for that row, with no choice to make.
- **From anywhere else** (a list of pending translations, a document): see the PR description for the option chosen.

## Replacing the `*_TRANSLATED` types and radios

The ticket's "What does the translation relate to?" radios (main claim, applications, counterclaims, responses,
Other) and "What have you translated?" radios (form or supporting document) record a submission and a
`*_TRANSLATED` type, but not which document. Here the user chooses the document itself. The choices are the case's
documents, named as Case File View names them, orders with their order date, plus "Other". Started from a task or
link, the document is already known. Language, PDF only, up to 25 files, the roles and the feature flag stay as the
ticket has them.

## Migrating master's translate tasks

1. With `translation-requests-enabled` off, nothing changes.
2. With it on, new submissions get one `TranslateDocument` task per document, completed by the upload. Tasks already
   open under the old types stay open and are completed by hand, as now.
3. Once it is on everywhere: remove `TranslateClaimantSubmittedDocument`, `TranslateDefendantSubmittedDocument`, the
   placeholder forms in their callers, and the `translate-*-submitted-document` templates. Then remove their DMN rows
   once no task of those types is open. `TranslateCaseworkerUploadedDocument` has DMN rows but no code creating it,
   and goes with them.
