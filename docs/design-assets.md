# Design assets

Mail has no icons of its own. Every icon comes from the shared design system (`com.otusfoss.core:designsystem`), which
draws its symbols itself; see Core's
[symbols guide](https://github.com/otus-foss/core/blob/main/docs/symbols.md). No Material Symbols are in the app.

Text uses the system font by default; Appearance › Font switches it to Google Sans or Figtree, each
regular or rounded. Figma uses Figtree. The fonts are in the shared design system with their SIL Open Font Licenses.
Theme colors are the supplied Otus palette.

Website-domain avatar lookup uses the Public Suffix List that `com.otusfoss.core:avatar` bundles with its
MPL 2.0 license. This is protocol data, not artwork; see Core's
[avatar guide](https://github.com/otus-foss/core/blob/main/docs/avatar.md) for its source and updates.

Settings › License › Other software shows the licenses of the fonts, data, and libraries in the app; see
[settings](settings.md#license).
