# S03 JNose integration-test verification

The original JNose export contained 7 of the 11 files selected for TestSmellDetector.
The local JNose integration adapter adds `*IT.java` files declaring JUnit test
methods. Support-only files such as `BaseIT.java` are excluded. The adapter
uses the same jnose-core smell analysis for the additional classes.

The verified run used the S03 clone at commit
`9437cd251a80701952e3e460d5528c2d0573e16b`, with the three compatibility
copies of `AuthIT.java`, `BlogIT.java` and `SessionIT.java` used for
TestSmellDetector. All 11 source files matched the TestSmellDetector copies
byte-for-byte. See `S03-JNose-IT-source-verification.csv`.

The verified CSV contains 11 unique classes. Two runs produced identical
rows after sorting by path. The original 7-class export remains available.
Integration tests have an empty production-file mapping because they can
exercise several production classes. Counts are tool reports and have not
been adjudicated against ground truth. JUnit was not run.

The targeted adapter test `JNoseIntegrationSupportTest` passed. The full
JNose test suite was not run.
