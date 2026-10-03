# Assignment 2: CSV Import + Preview

**Time box:** 30 minutes

## Story

As an administrator, I want to import policies from a CSV file and see what will happen before it's committed, so I can add many records without corrupting existing data.

## What "done" looks like

- A CSV of policies can be uploaded and validated.
- The administrator can tell what's valid and what isn't before anything is saved.
- A bad file or bad rows cannot leave the database partially changed.
- The result clearly distinguishes what succeeded from what didn't.

## Constraints

- Existing create/read/update/delete behavior keeps working.
- The backend stays the source of truth for what's valid.

## Deliverable

A working vertical slice you'd be comfortable defending in code review, with tests you trust. Be ready to explain what you chose not to build and why.
