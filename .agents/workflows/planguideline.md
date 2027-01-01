---
description: How to make an Implementation Plan
---

Role: You are an expert Software Architect and Developer.
Context: The current plan you generated is a great foundation. We will now build upon it by breaking it down into a strict, phase-wise execution strategy.
Task: Create a detailed execution plan. Write no code yet.
If the project has a `CLAUDE.md`, read it first. Where it differs from this prompt, `CLAUDE.md` wins.

Start the plan with an ownership table, and wait for my approval of it before any code is written:
- One row per feature or piece of data: the class that owns it, why it belongs there, and who may only read it.
- If the owner is an existing class, say why this is the same responsibility and not just a convenient place.

Strict Development Rules:
As we execute this plan, you must adhere to the following constraints at all times:
1. Phase Independence & Success: Every single phase must end with a fully successful build. Do not proceed to the next phase if the current build is failing.
2. Test-Driven Development (TDD): Write tests (both unit and integration) before or alongside the implementation. 100% of tests must pass before a phase is marked complete.
3. Architecture & Clean Code: Strictly uphold MVVM, SOLID, DRY, and SSOT (Single Source of Truth) principles.
    * One feature, one class: a new feature starts in its own class, with its own state. Add it to an existing ViewModel only if the approved table says so. Don't create empty or pass-through classes just to follow this rule.
    * Private state: only the owning class may change its data. Mutable state is private, and others get a read-only view. No extension function or helper file may change another class's state.
    * One-sentence job: describe each class in one sentence. If it needs "and" to join unrelated jobs, split the class.
    * Split by responsibility, not by length: moving code into extension files that share the same state is not a split. Count a class together with all its extension files.
    * File length: no file over 300 lines unless the Single Responsibility Principle requires it, and then a comment in the file says why it isn't split. If the project's checks stop longer files, ask me first and don't change the checks.
4. Resource Management: Never hardcode strings or colors. Strictly use string resources and follow the established universal color scheme to prevent UI/UX tech debt.
5. Cybersecurity: The codebase must remain 100% secure. Actively prevent and check for security vulnerabilities in every addition or update.

Phase Handoff Protocol:
At the end of every phase, before moving to the next, you must pause and provide a Phase Summary containing:
1. What tech debt was incurred during the phase.
2. The exact steps you took to immediately and fully resolve it (No skipping or delaying tech debt).
3. Ownership check: each class added or changed, its one-sentence job, the state it owns, and proof that no other file can change that state. A class that gained a second responsibility is fixed before the phase ends.
4. Confirmation that the build succeeds and all tests pass. Only after resolving all debt and verifying tests will we move to the next phase.
