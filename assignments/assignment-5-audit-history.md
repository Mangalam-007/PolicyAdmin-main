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


Solution:-

I suggest recording these events: CREATE, UPDATE, SOFT_DELETE, RESTORE.
Each history entry will contain:
- Policy ID
- Event type
- Timestamp
- Acting username, taken from authentication
- Before and after snapshots of the policy’s business fields
The policy change and audit entry will use the same transaction: either both save or both roll back. Repeated delete/restore requests that change nothing won’t create extra events.
History will be retrieved through an ADMIN-only endpoint:
GET /api/policies/{id}/history
Queries will always filter by that policy ID. Responses will use a DTO and exclude persistence details such as Hibernate metadata and the locking version. We’ll expose no history edit/delete endpoints and add database protection against modifying existing entries.
Our implementation order will be:
Event enum → History entity → Repository → Service integration → Response DTO → Controller/security → Tests → UI
The first change will be a small PolicyAuditEvent enum defining the four event types.