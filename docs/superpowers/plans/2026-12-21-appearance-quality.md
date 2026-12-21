# Character Appearance Quality Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Improve readability and finish across all 63 existing characters while retaining the user's source designs.

**Architecture:** Preserve the authored rigs and combat timelines. Apply source-supported geometry corrections through small idempotent patchers, then a bounded surface finish on existing UV islands. Compare the same poses before and after with a sequential headless preview tool.

**Tech Stack:** Forge 1.20.1, Java 17, Blockbench JSON, Python/Pillow.

**Spec:** The user asks for overall appearance quality; prior instructions prioritize original photos, correct expressions, no invented masks, connected weapons and limbs, and teacher/student scale.

## Global Constraints

- Preserve every existing animation record and bone transform, character height, faction and combat behavior.
- Preserve sharp facial features, signs, weapon markings, emissive pixels, alpha and UV borders.
- Do not rebuild an entire base rig and lose established scaling or supplementary attacks.
- Use existing confirmed references; retain established designs where evidence does not support a redesign.
- Headless images are not live client verification.

## Tasks

- [x] Save all 63 HEAD assets for a controlled before comparison.
- [x] Audit normal characters, all 21 Zombie AU characters and all 9 Paperblight/host characters in independent scoped tasks.
- [x] Correct Bloomie's wrist/cuff connection and Paperblight III's membrane contour. Recheck Alice's exposed smile and retain the existing source-supported detail.
- [x] Reduce low-contrast surface noise across all atlases, protecting authored details and glow; verify bounds and repeat-run stability.
- [x] Generate all 63 before/after portrait sheets; inspect grouped contact sheets and close comparisons.
- [x] Preserve geometry/timeline invariants, run idle checks and build; obtain independent review.
- [ ] Publish the verified build and confirm GitHub CI, release and latest tag.
