# Frontend dependencies

These ES modules are served locally; the workbench does not load a runtime CDN.

- Marked 18.1.1: `https://registry.npmjs.org/marked/-/marked-18.1.1.tgz`
  - `package/lib/marked.esm.js`
  - MIT license included in `marked/LICENSE`.
- DOMPurify 3.4.17: `https://registry.npmjs.org/dompurify/-/dompurify-3.4.17.tgz`
  - `package/dist/purify.es.mjs`
  - License files included in `dompurify/LICENSE` and `dompurify/LICENSE-MPL`.

Package metadata is included beside each module. When updating, replace modules,
metadata and licenses together. Source maps are not needed at runtime.
