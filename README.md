# Umer OS tests

Automatic tests for Umer OS on virtual Android phones (6 Android versions at once).
The app code is private and is never stored here; each run fetches it with a read-only token,
builds it, tests it, and deletes it.

- Start a run: change the first line of `.github/deep-run.txt` (for example `L T12`, or `full`).
- Results: Actions tab, and the `deep-results-*` branches (screenshots + results.csv).
