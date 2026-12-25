# Case record

Source files are the fixed refactoring evaluation set from `test-smells/ar-fixture/llm-prompt-comparison/README.md`; each source is the original fixture input and each output is stored in the separate refactored copy.

| Case | Source test | Target smell | Change |
|---|---|---|---|
| AR-P01 | `ARPositive01Test.java` | Assertion Roulette | Added descriptive failure messages to both assertions. |
| AR-P02 | `ARPositive02Test.java` | Assertion Roulette | Added descriptive failure messages to both assertions. |
| CTL-P01 | `CTLPositive01Test.java` | Conditional Test Logic | Replaced the if/else with the expected-result assertion. |
| CTL-P02 | `CTLPositive02Test.java` | Conditional Test Logic | Summed the same operand array with `Arrays.stream`. |
| DA-P01 | `DAPositive01Test.java` | Duplicate Assert | Removed the repeated identical assertion. |
| DA-P02 | `DAPositive02Test.java` | Duplicate Assert | Removed the repeated identical assertion. |
| MN-P01 | `MNPositive01Test.java` | Magic Number Test | Introduced `EXPECTED_SUM`. |
| MN-P02 | `MNPositive02Test.java` | Magic Number Test | Introduced `EXPECTED_PRODUCT`. |

The corresponding P03 classes were excluded because the protocol reserves them for prompt development. Negative controls belong to identification, not refactoring.
