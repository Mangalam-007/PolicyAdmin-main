# Assignment 6: Health Endpoint + Structured Logging

**Time box:** 30 minutes

## Story

As an operator, I want to know whether the application is alive and able to do its job, and I want logs I can actually use to investigate a problem across a request.

## What "done" looks like

- There's a way to check whether the app is running and whether it can reach its data store.
- Logs are structured and consistent rather than ad-hoc print statements.
- A single request can be traced through the logs it produced.
- Nothing sensitive ends up in a log line or a health response.

## Constraints

- Existing create/read/update/delete behavior keeps working.
- Don't expose secrets or internal topology through the health endpoint.

## Deliverable

A working vertical slice you'd be comfortable defending in code review, with tests you trust. Be ready to explain what you chose not to build and why.
