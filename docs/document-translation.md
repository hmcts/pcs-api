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

## The translation workspace and its links

Uploads happen in pcs-frontend's translation workspace, an external event (`ext:uploadTranslation`) built like make
order and confirm order review.

- **Left**: one entry per `document_translation` row. Each shows its Case File View name, its date (the date made, for
  an order), who it is for, the languages and its status (waiting, uploaded or cancelled). Selecting one previews
  its source PDF, which the frontend fetches from the case document store as the user, and only for rows pcs-api sent.
- **Right**: the selected document's upload: one PDF, submitted on its own as one event, which completes its row and
  task. A large batch can be done in sittings. "Something not listed" takes a description (up to 75 characters) and
  a language, and has no source document.
- **Links**: the task, the Translations tab and Next steps all open the workspace. A link naming a translation
  selects it.

```
WA task / Translations tab link
  {frontendUrl}/cases/{ref}/event/ext:uploadTranslation?expected_sub=..&translationId=..[&taskId=${[id]}]
    -> pcs-frontend checks expected_sub is the signed-in user and hands translationId and taskId on
    -> /case/{ref}/translations?translationId=..&taskId=..
         starts ext:uploadTranslation with Client-Context {"translationId": ..}
         pcs-api's start returns the case's rows, the selected one and whether this user may upload
Next steps -> XUI redirects ext: events to pcs-frontend with expected_sub -> the same page, nothing selected
```

Why this flow: ExUI passes only `?tid=` into the client context it sends CCD, so a link outside a task cannot tell an
ExUI event which document it is for, and pcs-api does not know WA task ids. An `ext:` event's start, made by
pcs-frontend, carries its own client context. This is the existing make order pattern, and it keeps no server-side
state.

Authority stays in pcs-api. The CCD grant limits the event to the Welsh Language Unit and hearing centre roles
(`wlu-admin`, `wlu-team-leader`, `hearing-centre-admin`, `hearing-centre-team-leader`). The start says whether this
user may upload, from their role assignments, and the submit checks again. The frontend shows only what it is told.
The upload is attached to the case with the document store's hash token, as draft uploads are. A task is completed
as the user when the upload came from its link; otherwise it is cancelled by its row id.

Before the flag, a task links to the ExUI `uploadTranslation` event with `?tid=`, as on #3411.

## Replacing the `*_TRANSLATED` types and radios

The ticket's radios record a submission and a `*_TRANSLATED` type, but not which document. "What does the
translation relate to?" offers the main claim, applications, counterclaims, responses and Other. "What have you
translated?" offers a form or a supporting document. Here every document needing translation is a row, so staff
choose the document itself. They pick it from the workspace's list, or arrive with it chosen from a task or the tab.
A translation is identified by its row, never by its type. The ticket's other rules are kept: language, PDF only, one
file per translation, the roles, the 75-character "Other" description and the feature flag. The 25-file limit does
not apply, as each upload is an event of its own.

## Migrating master's translate tasks

1. With `translation-requests-enabled` off, nothing changes.
2. With it on, new submissions get one `TranslateDocument` task per document, completed by the upload. Tasks already
   open under the old types stay open and are completed by hand, as now.
3. Once it is on everywhere: remove `TranslateClaimantSubmittedDocument`, `TranslateDefendantSubmittedDocument`, the
   placeholder forms in their callers, and the `translate-*-submitted-document` templates. Then remove their DMN rows
   once no task of those types is open. `TranslateCaseworkerUploadedDocument` has DMN rows but no code creating it,
   and goes with them.
