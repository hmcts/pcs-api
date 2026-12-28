# Paper scan fixtures

Builds scanned paper possession claims (N5 claim form + N119 particulars of claim) for the paper-scan tests, and
gets their real Azure Document Intelligence results. Everything in the claims is made up.

It writes:

- `src/test/resources/paper-scans/<name>.pdf`: an image-only, greyscale, 200 dpi scan with no text layer. These are not committed; `npm run generate` rebuilds them byte for byte;
- `src/test/resources/paper-scans/<name>.expected.json`: what a correct read returns, keyed by the row numbers of
  the full-form inventory (1–59 N5, 60–97 N119; `W…` and `N119W-…` keys for what only the Welsh forms ask);
- `wiremock/__files/document-intelligence/<name>.json`: the untrimmed `prebuilt-layout` result for the scan.

The claims are in `scenarios.mjs`, and the forms' fields are mapped to questions in `lib/forms.mjs`.

## Regenerate the scans

Needs Node 22 or later. It's a standalone project, not part of the Gradle build.

```bash
cd scripts/paper-scan-fixtures
npm ci
npm run download          # the official forms and the handwriting font, into cache/, checked by sha256
npm run generate          # all scans; or: node generate.mjs handwritten --clean
```

`--clean` also writes the filled forms before scanning to `out/<name>.clean.pdf`. Generation is deterministic: the
same scenario gives the same bytes.

If `download` reports a changed hash, GOV.UK has published a new version of a form. Check its fields with the
catalogue in `lib/forms.mjs` before updating `lib/sources.mjs`.

## Get the Document Intelligence results

The sandbox account `pcs-paper-scan-di-sbox` has public access off and accepts Entra tokens only. Only the sandbox VM
`pcs-paper-scan` can reach it, through a private endpoint. `analyse.sh` copies each scan to the VM over SSH, and
`remote-analyse.sh` runs there: it gets a token from IMDS for the VM's user-assigned identity, posts the PDF to
`prebuilt-layout:analyze?api-version=2024-11-30&features=keyValuePairs`, polls until the analysis succeeds and prints
the full result.

```bash
export SANDBOX_VM=<workspace>/apps/pcs/.claude/scripts/sandbox-vm
./analyse.sh                                    # every scan
./analyse.sh wales-property                     # one scan
./analyse.sh --file other.pdf --name other      # any PDF, saved as other.json
```

## Sources

| Form | Version | URL |
|---|---|---|
| N5 ENGLAND | 05.26 | https://assets.publishing.service.gov.uk/media/69e878ba20a498c16734ada4/N5_ENGLAND_0526_save.pdf |
| N119 ENGLAND | 05.26 (v3) | https://assets.publishing.service.gov.uk/media/69fdf82acd2e0e8b5b20b326/N119_ENGLAND_0526v3_save.pdf |
| N5 WALES | 05.26 | https://assets.publishing.service.gov.uk/media/69e87a4ced93f72cf81631ff/N5_WALES_0526_save.pdf |
| N119 WALES | 12.22 | https://assets.publishing.service.gov.uk/media/63973728e90e077c2e1ce829/N119_WALES_1222_save.pdf |

The handwriting font is [Kalam](https://fonts.google.com/specimen/Kalam) by the Indian Type Foundry, from
google/fonts at `d50d12f`, under the SIL Open Font License 1.1. `npm run download` saves the licence as
`cache/Kalam-OFL.txt`.
