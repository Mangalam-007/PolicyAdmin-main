# Assignment 3: Authentication + RBAC

**Time box:** 30 minutes

## Story

As a product owner, I want the applicat∏ion to require sign-in and restrict sensitive actions to authorized roles, so policy data is no longer wide open to anyone who can reach the API.

## What "done" looks like

- Unauthenticated requests to protected endpoints are rejected.
- Authenticated requests without the right role are rejected differently than unauthenticated ones.
- Passwords or credentials are never stored or exposed in plain text.
- There is a minimal way to sign in and sign out.

## Constraints

- Existing create/read/update/delete behavior keeps working for authorized operators.
- Don't commit secrets, keys, or real credentials to the repository.

## Deliverable

A working vertical slice you'd be comfortable defending in code review, with tests you trust. Be ready to explain what you chose not to build and why.
