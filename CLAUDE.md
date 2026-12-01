# Flyntro – project rules

- **Keep the legal pages current.** Every time you change the app in a way that touches accounts, data, permissions, third-party services (CDNs, APIs, analytics, ads, databases), age rules, moderation or user-generated content, update `terms.html` and `privacy.html` in the same commit. Then update the "Last updated" date in both pages and `LEGAL_VERSION` in `index.html` to the same date.
- Account creation must always require both checkboxes: 18+ and agreement to the Terms of Service + Privacy Policy.
- The user speaks Albanian; reply in Albanian. The app itself is in US English.
- Publish by pushing to both `claude/new-session-9obd4f` and `main` (GitHub Pages serves `main`).
