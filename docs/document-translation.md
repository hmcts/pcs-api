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

## Two ways to upload, for the team to compare

Both upload against the same rows, and each has its own event and flag, so both can be on together.

### 1. XUI: `uploadTranslations` (`translation-upload-event-enabled`)

An ordinary CCD event in pcs-api. Its start lists every waiting row in a collection that cannot be added to or
removed from (`#COLLECTION(allowUpdate)`). Each item shows the document's Case File View name, its date (the date
made, for an order), who it is for and the languages, read-only. It also has the source `Document`, read-only, which
XUI shows as a link to open or download, and an optional upload for the translated PDF. The item's id is the row's
id. "Something not listed" is a second, normal collection: a description, a language and a PDF.

Submitting completes every item filled in, and its task, and leaves the rest waiting. A task's link (`?tid=`) puts
its row first. As XUI then completes that task on submit, the event refuses a submission that does not upload the
task's row. Validation covers PDF only, at most 25 uploads per event and the "Other" description, both on the page
and again on submit.

### 2. pcs-frontend: `ext:uploadTranslation` (`translation-workspace-enabled`)

pcs-frontend's translation workspace, an external event built like make order and confirm order review. Each
waiting row is a pair. On the left: the document, its date, who it is for, the languages, its status, and a Download
link. The frontend streams the file from the case document store with the user's token, in whatever format it is,
showing its type and size. On the right: the translated PDF's upload, submitted on its own as one event, which
completes that row and its task. A large batch can be done in sittings. "Something not listed" takes a description
(up to 75 characters), a language and a PDF.

The task, the Translations tab and Next steps all open the workspace. A link naming a translation, or a document,
highlights its row and scrolls to it.

```
WA task / Translations tab link
  {frontendUrl}/cases/{ref}/event/ext:uploadTranslation?expected_sub=..&translationId=..[&taskId=${[id]}]
    -> pcs-frontend checks expected_sub is the signed-in user and hands translationId and taskId on
    -> /case/{ref}/translations?translationId=..&taskId=..
         starts ext:uploadTranslation with Client-Context {"translationId": ..}
         pcs-api's start returns the case's rows, and the one the link names
    -> /case/{ref}/translations?highlight=..#translation-..
Next steps -> XUI redirects ext: events to pcs-frontend with expected_sub -> the same page, nothing highlighted
```

Why the external event for links: ExUI passes only `?tid=` into the client context it sends CCD, so a link outside a
task cannot tell an ExUI event which document it is for, and pcs-api does not know WA task ids. An `ext:` event's
start, made by pcs-frontend, carries its own client context. This is the existing make order pattern, and it keeps
no server-side state.

### Who may upload

The CCD grant on both events is the Welsh Language Unit and hearing centre roles (`wlu-admin`, `wlu-team-leader`,
`hearing-centre-admin`, `hearing-centre-team-leader`). The workspace's start and submit also refuse anyone else, from
their role assignments. The frontend has no role logic: it starts the event with the user's token and shows a "no
access" page when that is refused. An upload from the workspace is attached to the case with the document store's
hash token, as draft uploads are.

### Tasks and links

A task's link goes to the workspace if it is on, else to the XUI event if that is on, else to #3411's single upload.
An upload completes its own task: XUI completes the task it started from, the workspace completes as the user the
task its link named, and any other row's task is cancelled by the row's id.

## Replacing the `*_TRANSLATED` types and radios

The ticket's radios record a submission and a `*_TRANSLATED` type, but not which document. "What does the
translation relate to?" offers the main claim, applications, counterclaims, responses and Other. "What have you
translated?" offers a form or a supporting document. Here every document needing translation is a row, so staff
choose the document itself, from either upload's list, or arrive with it chosen from a task or the tab.
A translation is identified by its row, never by its type. The ticket's other rules are kept: language, PDF only, one
file per translation, the roles, the 75-character "Other" description and the feature flag. The 25-file limit applies
to the XUI event. In the workspace each upload is an event of its own.

## Migrating master's translate tasks

1. With `translation-requests-enabled` off, nothing changes.
2. With it on, new submissions get one `TranslateDocument` task per document, completed by the upload. Tasks already
   open under the old types stay open and are completed by hand, as now.
3. Once it is on everywhere: remove `TranslateClaimantSubmittedDocument`, `TranslateDefendantSubmittedDocument`, the
   placeholder forms in their callers, and the `translate-*-submitted-document` templates. Then remove their DMN rows
   once no task of those types is open. `TranslateCaseworkerUploadedDocument` has DMN rows but no code creating it,
   and goes with them.
