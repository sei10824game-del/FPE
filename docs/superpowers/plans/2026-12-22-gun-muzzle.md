# Gun Muzzle Alignment Implementation Plan

**Goal:** Align Grace and Lizzy's bullet origins and firing effects with their existing animated pistols.

**Architecture:** Export compact contact-time muzzle coordinates from the native model animator and bone hierarchy. Server code reads the small pose table, rotates it with the character's facing, and rejects a shot when cover blocks the path from the torso to the muzzle. Preserve existing damage, speed, shot count, aim policy and pose records.

**Constraints:** No model redesign, no firing through cover, no client model classes loaded on a dedicated server, no live-client claims without an actual running game window.

- Confirm the original chest-origin discrepancy with a failing projectile placement test.
- Export ten native contact poses with source CRCs, and verify the exporter matches the committed table.
- Integrate server-side muzzle origins, a brief flash, and a pistol-appropriate sound.
- Verify both roles, volley/signature counts, facing rotation, cover, and source/model synchronization.
- Build, run server regression tests, review independently, then publish and verify the release commit.
