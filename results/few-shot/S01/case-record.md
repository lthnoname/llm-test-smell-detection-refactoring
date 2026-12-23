# Few-shot case record

The source files are the fixed REFACTOR set from `test-smells/ar-fixture/llm-prompt-comparison/README.md`. Results are saved under the separate `refactored/` copy; original fixture sources are unchanged.

| Case | Source test | Target smell | Refactoring |
|---|---|---|---|
| AR-P01 | `ARPositive01Test.java` | Assertion Roulette | Added descriptive messages to both assertions. |
| AR-P02 | `ARPositive02Test.java` | Assertion Roulette | Added descriptive messages to both assertions. |
| CTL-P01 | `CTLPositive01Test.java` | Conditional Test Logic | Removed the conditional and asserted the expected sum. |
| CTL-P02 | `CTLPositive02Test.java` | Conditional Test Logic | Removed the loop and asserted the same operand sum directly. |
| DA-P01 | `DAPositive01Test.java` | Duplicate Assert | Removed the repeated equality assertion. |
| DA-P02 | `DAPositive02Test.java` | Duplicate Assert | Removed the repeated boolean assertion. |
| MN-P01 | `MNPositive01Test.java` | Magic Number Test | Introduced `EXPECTED_SUM`. |
| MN-P02 | `MNPositive02Test.java` | Magic Number Test | Introduced `EXPECTED_PRODUCT`. |

The corresponding P03 cases are reserved for prompt development and were not included.
