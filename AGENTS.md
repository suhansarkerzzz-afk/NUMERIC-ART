# Project development rules

Follow Ponytail principles from https://github.com/DietrichGebert/ponytail:
- Read the code touched and trace its callers before changing it.
- Prefer the smallest complete implementation; reuse existing platform and project features.
- Do not add abstractions or dependencies without a concrete need.
- Preserve validation, error handling, security, accessibility, and user-requested behavior.
- Add a focused test or self-check for non-trivial logic.
- Review the complete change for bugs, performance, and missing tests before declaring it complete.
- Report what was not tested and any remaining risk honestly.

For NUMERIC ART, keep the app focused on turning user-selected photos into animated numeric portraits and exporting video. Do not add unrelated app features.
