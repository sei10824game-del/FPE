> Newer, fuller handoff for any agent: see docs/HANDOFF_CHATGPT.md

# FPE handoff (for Blockbench-based continuation)

Minecraft 1.20.1 / Forge 47.3.0 mod, official mappings, Java 17 toolchain (JDK 21 runs it). No external libs.
Characters: Miss Circle/Thavel/Bloomie, Alice (2 phases), Red Circle / Thavel / Bloomie / Alice (DANGER AU), Infected Bloomie, Infected Zip, Fen, Aiden.

## Current state of visuals (the thing to improve)
Models are procedural Java: `client/spec/<Name>Spec.java` builds a `ModelSpec` (boxes + painted texture + animator lambda) -> no PNG/json assets.
Server logic (attacks, timings) is in `entity/characters/<Name>.java`; the animation `c.is("<abilityId>")` with `c.t` (ticks since start) is synced to ability ticks.
Docs: `docs/CHARACTER_GUIDE.md` (API), reference art `docs/ref/*.png`.

## Wanted
Re-author the character look + animations in Blockbench (Modded Entity / Java export or .bbmodel), keeping:
ability ids + tick timeline (hit ticks), hitboxes in `registry/ModEntities.java`, factions in `FpeEntity.FEUDS`, glow layer (eyes etc).
`./gradlew preview -Pspec=<name> [-Pvariant=1]` renders the CURRENT procedural model headlessly to build/preview/*.png for comparison.
Build: `./gradlew build` -> build/libs/fpe-1.0.0.jar (gradle plugin repo workaround in settings.gradle: googleapis maven mirror).

## CONFIRMED reference art (user-verified) -> docs/ref/confirmed/*.jpg  (older docs/ref/*.png are partly WRONG, do not trust them)
Red/orange-toned sheets = the DANGER AU versions; black-and-white sheets = the normal teachers.
- red_circle.jpg      = Red Circle (DANGER AU Circle): purple-black long hair, wolf-ear hat, orange poncho, bandaged arm, FLAMETHROWER   (the old "miss_circle" model actually depicts THIS one)
- danger_thavel.jpg   = Thavel (DANGER AU): long purple hair, orange jacket + skirt, grenade, ammo bandolier
- danger_bloomie.jpg  = Bloomie (DANGER AU): navy coat, black hat with warning triangle, striped ribbons, rifle
- miss_circle.jpg     = Miss Circle: huge black hair, giant COMPASS + pencil, white trousers, striped boots
- miss_bloomie.jpg    = Miss Bloomie: spiky hair, grey skirt, big blade/cleaver
- miss_thavel.jpg     = Miss Thavel: ABC-block hair ornament, white dress, black claws
- alice_phase1.jpg / alice_phase2.jpg               = Alice (normal) phase 1 / phase 2 (shadow monster)
- danger_alice_phase1.jpg / danger_alice_phase2.jpg = Alice (DANGER AU) phase 1 (patched, bandaged) / phase 2 (black, red eyes)
- infected_bloomie_window/3d/note.jpg = Infected Bloomie (tall spindly monster) -- three views of ONE character
- infected_zip.jpg    = Infected Zip (black ink-line sketch, spiky, winged)
- fen.jpg, aiden.jpg

## Rules from the user (apply to every character)
1. Research ALL canon + fan-work attacks of the character (FPE wiki / game / fan works) and implement them; inventing extra original attacks is welcome
   (e.g. Circle compass sweeps). Never drop a known attack.
2. Every attack needs its own fully authored animation (anticipation, strike, recovery, secondary motion) - no tacked-on poses. Look must match the confirmed art.
3. Alice phase 2: GIANT (scale up), whole body pitch black, monstrous, rougher/flashier attacks: tentacles, black attacks erupting from the ground, etc.
4. FPE characters are hostile to every non-FPE mob and vice versa (already in FpeHostility; keep it).
5. Previous author gave every character ~10-12 attacks; keep at least that many.

## Added later
- Melee rework: Miss Circle / Miss Thavel / Miss Bloomie (ranged attacks replaced by melee; Danger versions keep ranged).
- FPE Green: Mutant Claire/Engel/Bubble/Lana/Abbie, Green Thavel/Bloomie/Circle, Green Alice (2 forms). FPE Advanced Class: Juvenile Hansel, Lord Hansel (3 forms: Matured -> Premature -> True Form).
- Canon heights: Fen 305 cm, Miss Circle 292 cm (1 block = 1 m).
- Tools: tools/bbgen/chars/*.py (model+animation generators), tools/bbgen/connectivity.py (detached-cube check), tools/run_agent.sh (opus sub-agent per character),
  ./gradlew preview -Pspec=<name>, ./gradlew runClient -Pshots=a,b,c (dev screenshots, needs the local-only src/main/java/com/fpe/dev/DevShot.java).
- Known: Windows report of single-colour rendering with the GitHub jar could not be reproduced on macOS (dev + production Forge). Startup now logs "FPE texture <name> WxH glow=.. glError=..".


## FPE Zombie AU (2026-11-25)
- User confirmed the supplied two character sheets are FPE Zombie AU and the unlabeled medical figure is Survivor Bubble.
- Approved additions: twelve survivors + nine zombies; see FPE_ZOMBIE_AU.md for exact roster. Do not add Survivor Zip, Engel, Claire, Chip, Emily or Edward from those sheets.
- Existing Paperblight AU characters remain separate. The user corrected the winged Paperblight body reference to phase 3 (not phase 4).
- New survivor faction protects players, zombie faction fights other factions. Original mod-specific combat; no unsupported canonical-power claims.

- User flagged invented mouth masks on 2026-11-26. Do not add a respirator, generic jaw bandages, or stitched mouth based only on a medical role. Match exposed mouths, eye patches and neck scarves separately to the supplied image.

## 2026-12-07 video reference pass
See docs/VIDEO_REFERENCE_REVIEW_2026_12_07.md for timestamped observations and uncertain identities. Green Circle's unsupported jaw-side wrap was replaced with a thin under-chin scarf rim; keep the neck scarf and existing animation timelines. Preview: docs/preview/green-circle-face.png. Local build and headless preview passed; no live Minecraft client verification in this pass.

## 2026-12-08 Green Thavel clothing silhouette
Confirmed source: docs/ref/confirmed/green_thavel.jpg. Replaced the narrow tube skirt with a flared black shell on the existing skirt bones. Shortened white jacket panels and raised pockets so the skirt is exposed as in the reference. All 15 animation timelines remain unchanged; no server combat changes. Local build and headless preview passed. Comparison: docs/preview/green-thavel-silhouette.png. Live client appearance has not been verified in this pass.

## 2026-12-08 Green Bloomie hair and boots
Confirmed source: docs/ref/confirmed/green_bloomie.jpg. Replaced thin rectangular crown stalks with five broad tapered locks, retaining the grey tuft and animated hair_top bone. Boot shafts taper toward the ankle with continuous shading instead of repeated fold textures. Syringe, case, respirator and server combat settings remain unchanged. All 19 animation timelines match the prior asset at its four-decimal precision; regenerated grounded Y coordinates carry extra precision only. Comparison: docs/preview/green-bloomie-silhouette.png. Verification uses the headless renderer, not a live client.

## 2026-12-08 Normal Thavel hem proportions
Compared all three normal teachers with confirmed portraits. Normal Thavel's skirt hid most of the pale calves, unlike docs/ref/confirmed/miss_thavel.jpg. Raised the front, back and side hems by 2.5 rig units and added two small tears to the lower outline. Skeleton, face, claws and server combat settings remain unchanged. All 19 animation timelines match at existing asset precision. Local build and headless idle/walk/attack previews passed; no live client verification. Comparison: docs/preview/miss-thavel-hem.png.

## 2026-12-08 Normal teacher soft-knee idle loops
Added tools/bbgen/idle_pose.py for the three normal teachers. Alternating knee flexion is balanced by solved hip angles and ankle counter-rotation. Foot fore/aft motion stays below 0.002 rig units between keys, foot pitch stays level, vertical variation is below 0.1 rig units, and loop endpoints match. Existing head/arm/hair idle motion is retained; non-idle animations match the previous assets at existing precision. Unit checks run in CI. Local build and headless previews passed. Comparison: docs/preview/normal-teacher-idle.png. Minecraft bridge timed out during the preceding audit, so live client validation is still pending.

## 2026-12-08 Terrain wall-slam attacks
Added wall_slam to normal Circle, Thavel and Bloomie. See docs/TERRAIN_ATTACKS.md for timings and constraints. Shared server logic is TerrainCombat.java, model authoring is tools/bbgen/terrain_pose.py. Requires a solid wall, uses normal block-constrained Entity.move, and awards one finishing hit only on actual block contact. World blocks are preserved. Code review caught entity-collision false positives; block-only impact confirmation and a boat regression test cover that fix. Local build, all 66 server GameTests and the 2 idle geometry tests passed; existing animation tracks are preserved. Preview: docs/preview/wall-slam-poses.png (attacker only). Live client footage remains unverified.

## 2026-12-08 Bloomie wall rebound
Added wall_rebound to normal Bloomie: grounded rear-wall kick, physics impulse at tick12, short moving slash during14-24, one attempt per enemy, 38tick timeline. Requires achieved forward displacement and velocity before damage; rechecks wall, LOS and launch clearance. No teleport or terrain edits. See docs/TERRAIN_ATTACKS.md. Five new GameTests cover eligibility, vanished wall/blocked path, once-per-enemy hits, occlusion/allies and actual server movement. The movement fixture explicitly enables AI because vanilla NoAI disables travel integration. All 71 server tests, 2 idle geometry tests, build and headless preview passed locally; prior animations preserved. Read-only review found no important feature issues. Preview: docs/preview/wall-rebound-poses.png. Live client footage remains unverified.

## 2026-12-14 Terrain grip and reach polish
Completed the pending wall-slam polish. Selection and capture now validate wall reach from the planned release position as well as from the enemy. The grip checks the victim body against block shapes, using a centered fallback in narrow corridors; if neither grip fits, it cancels. Added regression tests for unreachable post-grab walls and a one-block-wide corridor, both reproduced before the fix. Existing code review found no important issues. Fresh local build and all 73 server GameTests passed on December 14. No model/animation or combat damage changes. Live client footage remains unverified.

## 2026-12-14 All eight approved tactics
Implemented all user-approved attacks; see docs/APPROVED_EIGHT_ATTACKS.md and docs/preview/approved-eight-attacks.png. Normal teachers gain compass_stitch/ceiling_ambush/passing_cut; survivor Circle chainsaw_press; Werewolf wall_run_pounce; Crazie feint_reversal; Paperblight multi-arm phases pincer_corridor; Host Lana puppet_crossbite. New callbacks and matching native animation timelines retain prior geometry and all previous animation tracks. Paperblight palm endpoints and Lana mouth endpoints were evaluated from exported transforms against their damage lanes. Lana uses cancelling static basis wrappers for axial forearm stretch so arm thickness/puppet size stay intact.

All 100 server GameTests (73 prior +27 new), local build, 2 idle geometry tests and 10 model preview sheets passed. Separate read-only review found no remaining important runtime issues after fixing player pin synchronization, stopped-pounce contacts, changed anchor collision shapes, and airborne height-proxy impacts. The old Bile test exposed a stray saved-world zombie intercepting its projectile; its bounded fixture lane is now cleared before setup and retains detailed failure diagnostics. Real-AI movement fixtures discard actors on success. No user-world operations or block destruction. User Minecraft client footage is still unverified.

## 2026-12-20 — Eight Alice tactics

Implemented all eight approved Alice moves; see docs/ALICE_EIGHT_ATTACKS.md for exact forms, timing, range and counterplay. Normal Alice gains bait_retreat, surface_encircle and whirl_throw; first-form Danger Alice gains wall_reflect_rush and escape_cutoff; GREEN spider boss gains limb_veil_thrust and low_orbit_pincer; survivor Alice gains intercept_rescue. GREEN uses its existing spider legs, not invented wings or flight. Ability.grabAt declares pre-contact grab windows; FpeEntity exposes the committed victim and a victim-matched interruption API. Rescue requires a real hostile windup, ally, line of sight and physical contact, with a long recovery and cooldown.

All 125 required server GameTests passed in a clean dedicated test world, including actual-AI ceiling travel, single wall reflection, straight fallback, spent-lane escape and reactive rescue. Two idle geometry unit tests passed. Review caught ceiling detachment during the windup; collision-constrained upward pressure now maintains contact without overriding gravity. Danger originally cancelled when AI changed aggro; it now continues against the original committed victim. Generated model assets retain every pre-existing geometry, texture and animation field exactly, adding only the new animation records. Existing height scaling and supplemental melee tracks must be retained when regenerating base rigs.

The headless preview tool initializes the new helper fields on its constructor-free inspection objects and loads these rigs one at a time to avoid loading all mod textures. These images and server tests do not constitute live Minecraft client footage.

## 2026-12-21 — Character appearance finish

Audited all 63 native character assets with controlled before/after portraits. See docs/APPEARANCE_QUALITY.md and docs/preview/appearance-quality-before-after.png. Applied bounded edge-preserving surface cleanup to 62 color atlases (one had no eligible changes), preserving whole head/face/detail UV regions, emissive pixels, alpha and UV borders. Per-channel changes are capped at8/255. The manifest records texture/layout hashes and prevents repeated smoothing or silently processing changed UV layouts. New polish_normal.py closes Bloomie's two wrist/cuff gaps; polish_paperblight.py refines phaseIII membrane contour rows4x while preserving its authored polygon. PhaseIII elements increase278→686; no performance gain is claimed.

All63 prior animation records, bone transforms, glow textures and heights were compared and retained. An initially proposed Alice mouth crease was removed after high-resolution inspection confirmed the existing source-supported visible_smile geometry. Zombie AU21 and Paperblight/host9 audits retained established designs where references did not justify a redesign. The preview tool now supports sequential native-model inspection, external baseline assets, portrait-only output and bounded1–4x resolution. Local125 GameTests,2 idle geometry tests, build,63 before/after portrait sheets and read-only review passed. The bridge returned unavailable429, so live client verification remains pending. Regeneration instructions and Pillow requirement are documented in APPEARANCE_QUALITY.md.

### Follow-up: attachment audit

Ran rest-transform connectivity checks across all63 models. Mutant Abbie thorns, Lana puddle/spikes and Bubble prison are intentional animated attack props and were retained. Petunia had real palm-to-claw gaps; extending only the two palms downward0.25 joins all265 cubes while keeping claw endpoints. Edward's reported detached hook cluster was actually the entire body separated from the head; a narrow chest-parent neck bridge reuses collar UVs, overlaps torso0.4/head0.525, and joins all319 cubes. All original elements except Petunia's two lower bounds, all timelines, textures, bones and heights are preserved. UV/protected pixel mask unions were verified unchanged before approving the new layout fingerprint in the surface manifest. New polish_zombie_attachments.py is idempotent. Local build, two idle tests, before/after attack pose sheets and independent review passed. Image: docs/preview/zombie-attachment-before-after.png. Static AABB connectivity is diagnostic evidence, not continuous collision proof or a live client test.

### Follow-up: seven survivor idle stances

Alice, Grace, Demi, Riley, Lizzy, Kevin and survivor Oliver had inward2-degree hip rolls causing boot soles to overlap0.27–0.41 model units in the body frame. Neutralizing only idle hip roll restores0.57–0.87 clearance while retaining knee bend, foot rotations and upper-body motion. Other characters are left alone. All non-idle animation records, geometry, textures and bones were compared exactly and preserved. Walking uses an additive idle baseline, so its stance width also improves even though walk tracks are unchanged; attacks/death replace idle and retain their full poses. Added survivor_stance.py for idempotent existing-asset patching and an idle-generation-only helper, avoiding changes to the shared attack/rest pose. The native hierarchical sole-clearance regression failed for all7 before the fix; all3 idle tests pass after it. Before/after idle and walk samples, build and independent review passed. Image: docs/preview/survivor-idle-stance.png. These are headless checks, not live client footage.

## 2026-12-22 — Native pistol muzzle origins

Grace and Lizzy previously fired from FpeUtil.ahead(.5,height*.7), visibly behind their pistols. GunPoseExport now samples the actual native animator and ModelPart hierarchy at volley18/24/30 and signature24/32, exporting ten right/up/forward offsets and model CRCs. GunMuzzles loads only the compact JSON on the server, rotates positions with body yaw, and rejects both intervening block shapes and embedded muzzle endpoints. Bullets retain2.2 speed,0.65 damage multiplier, contact counts and predictive aim. Small flame/crit sparks and a quiet high-pitched firework report replace the arrow sound for these two pistols only. Model geometry and all pose data remain unchanged. CI now checks the native exporter output. See docs/GUN_MUZZLES.md and docs/preview/pistol-muzzle-alignment.png (yellow=new native muzzle, red=old chest origin).

The baseline held-side test reproduced the chest-origin error. Five new gun tests cover model CRCs, both roles, all contacts, four facings, speed/counts, thin intervening glass with a clear endpoint, and unchanged non-gun throws. Full runs also reproduced two older mutable-aggro bugs: survivor rescue abandoned its committed attacker (targetMatches=false, sight=true), and teacher Passing stopped before movement (delta0,targetMatches=false). Removed those mutable current-target guards while retaining captured-victim checks, hostility, sight and terrain checks. Added one original-target/no-transfer regression for each. All132 required server tests passed in a fresh dedicated test world, as did native export verification, build and3 idle tests. Independent review found no blockers. Runtime Windows status was available, but no registered game window was running; no live visual/audio verification is claimed. Test worlds were only moved within development run/output locations.
