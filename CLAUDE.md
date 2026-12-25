# Rules for AI agents

This repository holds ACAL, the Architectural Calculator, and the code of ARLU, the older launcher. ARLU was dropped on 25 December 2026: keep its code, but do not develop it further. Both are plain Java without Gradle.

- **Design**: follow [docs/design-standard.md](docs/design-standard.md). Change it first when a decision changes, then the code.
- **Font**: Noto Sans is the one font of every app of the suite. Do not add another.
- **Theme**: light only. Do not add a dark theme or a choice of one.
- **Colours**: Carbon's colours from `Tokens.java`.
- **Check**: build ACAL with `Build-Calculator.ps1`, then run the checks in `tests`.
- **This repository is public**: commit no personal data, no `*.jks` key and no APK. The contact is office@hcworks.in.
- **Do not commit or push** unless the user asks for it.
