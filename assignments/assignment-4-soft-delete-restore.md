# Assignment 4: Soft Delete + Restore

**Time box:** 30 minutes

## Story

As an administrator, I want a deleted policy to be recoverable instead of permanently gone, so an accidental deletion isn't a disaster.

## What "done" looks like

- Deleting a policy no longer erases the record; it's just no longer in the active list.
- There's a way to see and restore a previously deleted policy.
- You've decided (and can defend) what happens to policy number uniqueness for deleted policies.
- Restoring doesn't silently clobber another record.

## Constraints

- Existing list, detail, and update behavior keeps working for active policies.
- The backend stays the source of truth for what's valid.

## Deliverable

A working vertical slice you'd be comfortable defending in code review, with tests you trust. Be ready to explain what you chose not to build and why.
