---
name: clean-code
description: Apply Robert C. Martin's "Clean Code" rules when writing, refactoring, or reviewing code. Covers naming, functions, comments, structure, objects, tests, and code smells. Use when the user asks for clean code, a readability review, or a refactor for maintainability.
disable-model-invocation: true
---

# Clean Code

Source: [Summary of "Clean Code" by Robert C. Martin](https://gist.github.com/wojteklu/73c6914cc446146b8b533c0988cf8d29).

Code is clean if everyone on the team can understand it, and a developer other than the original author can read and extend it.

## How to use

- Writing: follow the rules below while producing code.
- Refactoring or reviewing: check code against each section, then report violations with location and fix.
- Keep behavior unchanged when refactoring. Run tests before and after.
- Do not rewrite unrelated code. Apply the Boy Scout rule only to code you touch.

## General rules

1. Follow standard conventions.
2. Keep it simple. Reduce complexity as much as possible.
3. Boy Scout rule: leave the code cleaner than you found it.
4. Always find the root cause of a problem.

## Design rules

1. Keep configurable data at high levels.
2. Prefer polymorphism to if/else or switch/case.
3. Separate multi-threading code.
4. Prevent over-configurability.
5. Use dependency injection.
6. Follow the Law of Demeter: a class knows only its direct dependencies.

## Understandability

1. Be consistent. Do similar things in the same way.
2. Use explanatory variables.
3. Encapsulate boundary conditions in one place.
4. Prefer dedicated value objects to primitive types.
5. Avoid logical dependency: no method that works correctly only depending on something else in the same class.
6. Avoid negative conditionals.

## Names

1. Choose descriptive and unambiguous names.
2. Make meaningful distinctions.
3. Use pronounceable names.
4. Use searchable names.
5. Replace magic numbers with named constants.
6. Avoid encodings: no prefixes or type information.

## Functions

1. Small.
2. Do one thing.
3. Use descriptive names.
4. Prefer fewer arguments.
5. Have no side effects.
6. No flag arguments. Split into several independent methods.

## Comments

1. Explain yourself in code first.
2. Do not be redundant.
3. Do not add obvious noise.
4. No closing brace comments.
5. Do not comment out code. Remove it.
6. Use comments to explain intent.
7. Use comments to clarify code that cannot be made clearer.
8. Use comments to warn of consequences.

## Source code structure

1. Separate concepts vertically.
2. Keep related code vertically dense.
3. Declare variables close to their usage.
4. Keep dependent functions close.
5. Keep similar functions close.
6. Place functions in the downward direction (callers above callees).
7. Keep lines short.
8. No horizontal alignment.
9. Use white space to group related things and separate weakly related ones.
10. Do not break indentation.

## Objects and data structures

1. Hide internal structure.
2. Prefer data structures where behavior is not needed.
3. Avoid hybrids (half object, half data).
4. Keep them small and doing one thing.
5. Keep few instance variables.
6. Base classes know nothing about their derivatives.
7. Prefer many functions over passing code into a function to select behavior.
8. Prefer non-static methods to static methods.

## Tests

1. One assert per test.
2. Readable.
3. Fast.
4. Independent.
5. Repeatable.

## Code smells

- **Rigidity**: a small change causes a cascade of changes.
- **Fragility**: one change breaks many places.
- **Immobility**: parts cannot be reused elsewhere without high effort or risk.
- **Needless complexity**.
- **Needless repetition**.
- **Opacity**: code is hard to understand.

## Review output format

One line per finding:

```
path:line - rule violated - problem - fix
```
