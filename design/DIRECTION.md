# Direction contract: The Stamped Pass

Origin: Island-Hop Boarding Pass (Impeccable direction round, seed 7b4babd4, Impeccable's pick), restructured 2026-11-14 after a grilling session. Build path: code-led.
Preview canvas: https://claude.ai/artifact/J8qK62HQqy425LWVZQJ5ax

## Beach update (2026-12-13)

Replaces the navy and white system below, including decision 16. The pass, the stamps, the island inks and the Tilted Pass stay.

- Color comes from a Philippine beach: hibiscus actions, lagoon and ocean water, sun yellow, sea-foam ground. Tokens are in `CONVENTIONS.md` section 7.
- The title is the sail-color "TripTala" lettering.
- Opening: logo pop with lagoon ripples, then Sign In with a sunrise sail-in.
- Sign In, Create Account and Home Feed are final. Create, Stamped, Details and Profile are mocked on the canvas, awaiting approval.
- Navigation is now Feed · Inbox · You with create in the top bar; replaces decision 14 and the Post tab below.
- `figma-export/` still shows the earlier navy look.

- **THESIS:** The pass is the traveler. One pass per person, stamped as they travel; the ticket shape appears only where it means identity. Refuses the ticket-as-card-costume of v1 and the generic social photo feed.
- **OWN-WORLD:** Neutral system of sea navy #0F2A44, white, cool grey ground #E8ECEF. The only chroma is three island inks, each always meaning a place: Luzon rice-terrace green #2B6A3C, Visayas reef blue #2A73C2, Mindanao vinta-sail magenta #8A1F63 (distinct lightness, white-text safe). Crisp ink passport stamps: double rule, condensed caps, province and date, a few degrees of rotation. Barlow Condensed for places and stamps, Roboto for reading. Logo: the Tilted Pass.
- **STORY:** Browse where peers went (filter by island group), open a story, follow its author to their pass, post your own trip and watch the new stamp land.
- **FIRST VIEWPORT (Feed):** TripTala wordmark top-left; island filter chips; flat photo-led list, place set large over each photo (text-only posts get an ink cover); navigation bar Feed · Post (the pass mark) · Profile.
- **Signature:** the stamping moment after posting to a new place; the Profile pass whose stamps filter the traveler's stories.
- **FINISH:** unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance.

## Decisions (grilling, 2026-11-14)
1. The pass is the traveler (not every post).
2. Posting stamps the place onto `travel_history`, once per place.
3. Feed items are photo-led; 4. text-only posts get a type-only cover in their island ink.
5. Stamps are crisp ink passport stamps; 6. ink color = island group; 7. arranged as a passport page (grid cells, varied rotation, no overlap).
8. Profile lists all the traveler's posts; tapping a stamp filters them.
9. Profile is one tall stamped pass in the logo's shape: identity above the tear line, stamps below.
10. Destination picked from a fixed searchable table; 11. Create is a live preview of the feed item; 12. new place triggers a skippable stamping moment, repeat place a snackbar.
13. Post Details opens on a full-bleed hero that collapses into a top bar.
14. Navigation: Feed · Post · Profile, Post being the Tilted Pass mark; no FAB (revised after review).
15. Island filter chips on the Feed.
16. Port orange dropped; navy carries brand and actions.
17. Inks drawn from each island group's landscape, tuned for contrast and color blindness.
18. Light theme designed; dark tokens specified, Profile drawn in dark as proof.
