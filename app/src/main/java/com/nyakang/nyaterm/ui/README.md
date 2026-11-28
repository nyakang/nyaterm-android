# UI package layout

`NyaTermApp.kt` is the application UI entry point. Keep feature screens, their
ViewModels, UI state, and feature-specific components together:

| Package | Responsibility |
| --- | --- |
| `agent` | Agent conversations, history, command presentation, and settings |
| `commands` | Quick command library, editing, preview, and import |
| `files` | Remote file browsing and transfer presentation |
| `files.editor` | Remote editor screen and Android editor view |
| `hosts` | Host lists, categories, connection dialogs, and editing |
| `security` | Accounts, keys, OTP, and known-host management UI |
| `sessions` | Session list, status labels, and reconnect dialogs |
| `terminal` | Terminal rendering, input, selection, session ViewModel, and preferences |
| `settings` | Settings entry screen, appearance settings screen, and backup dialogs |
| `workspace` | Shared workspace ViewModel |
| `navigation` | Routes, navigation composition, and page motion |
| `components` | Shared adaptive controls, page layouts, and blur support |
| `theme` | Appearance state, dynamic colors, and theme previews |
| `floating`, `liquid` | Floating bar rendering and visual effects |

Keep domain logic in `core`. Feature-specific settings stay with their feature;
shared settings page layouts belong in `components`.

Unit and device tests mirror these packages under their respective source sets.
When moving a device test, update class selectors in `scripts/test-file-transfers.py`.
Preserve explicit serialization names on routes and persisted UI models when
moving or renaming their classes.
