# Assignment 5: Audit History

**Time box:** 30 minutes

## Story

As an administrator, I want to see what happened to a policy record over time, so I can understand and trust the data I'm looking at.

## What "done" looks like

- Key events on a policy's lifecycle are recorded (you decide which ones fit in the time box).
- History for a policy can be retrieved separately from the policy record itself.
- History entries can't be edited or deleted after the fact.
- One policy's history isn't visible from another policy's request.

## Constraints

- Existing create/read/update/delete behavior keeps working.
- Don't expose internal persistence details through the API.

## Deliverable

A working vertical slice you'd be comfortable defending in code review, with tests you trust. Be ready to explain what you chose not to build and why.
