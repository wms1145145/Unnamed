Bundled scripts folder
======================

Put .java script files in this folder BEFORE building the jar
(src/main/resources/assets/clickgui/scripts/).

On startup / "Load scripts", every bundled .java file is extracted to
.minecraft/unnamed/scripts/ if it does not already exist there, then loaded
like a normal script.

- Existing files in the scripts folder are NEVER overwritten, so user edits
  survive updates. Delete the file in the scripts folder to re-extract.
- Files starting with "_" are skipped (same rule as the scripts folder).
- This README is not a .java file and is ignored by the loader.
